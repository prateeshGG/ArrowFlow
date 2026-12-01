package com.arrowflow.server

import com.arrowflow.core.common.time.FakeTimeProvider
import com.arrowflow.core.levelgen.DifficultyBand
import com.arrowflow.core.levelgen.GeneratorConfig
import com.arrowflow.core.levelgen.LevelGenerator
import com.arrowflow.core.levelgen.SeedHasher
import com.arrowflow.server.config.ServerConfig
import com.arrowflow.server.domain.DailyChallengeService
import com.arrowflow.server.domain.DailySubmitRequest
import com.arrowflow.server.domain.DailySubmitResponse
import com.arrowflow.server.domain.DailyTapDto
import com.arrowflow.server.domain.DailyTodayResponse
import com.arrowflow.server.domain.ErrorResponse
import com.arrowflow.server.domain.HealthResponse
import com.arrowflow.server.domain.InventoryDeltaDto
import com.arrowflow.server.domain.ProgressSyncRequest
import com.arrowflow.server.domain.ReadyResponse
import com.google.common.truth.Truth.assertThat
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Test
import java.time.DayOfWeek
import java.time.Instant

class DailyAndAntiCheatTest {
    private val testJson =
        Json {
            encodeDefaults = true
            ignoreUnknownKeys = true
        }

    private fun testConfig(salt: String = "test-salt"): ServerConfig =
        ServerConfig(dailySeedSalt = salt, generatorVersion = 1)

    private fun ApplicationTestBuilder.jsonClient(): HttpClient =
        createClient {
            install(ContentNegotiation) { json(testJson) }
        }

    private fun buildValidTaps(
        dateUtc: String,
        salt: String = "test-salt",
        difficultyTag: String = "MEDIUM",
        intervalMs: Long = 200L,
        startMs: Long = 400L,
    ): List<DailyTapDto> {
        val seed = SeedHasher.dailySeed(dateUtc, salt, 1)
        val band = DailyChallengeService.bandFromDifficultyTag(difficultyTag)
        val gen = LevelGenerator.generateFromSeed(seed, band, "daily-$dateUtc", GeneratorConfig(generatorVersion = 1))
        return gen.solutionOrder.mapIndexed { idx, arrowId ->
            DailyTapDto(tMs = startMs + idx * intervalMs, arrowId = arrowId)
        }
    }

    private suspend fun HttpClient.submitDaily(
        uid: String,
        dateUtc: String,
        taps: List<DailyTapDto>,
        integrityHeader: String? = "integrity_meets_device",
        integrityBody: String? = null,
    ): HttpResponse =
        post("/v1/daily/submit") {
            header(HttpHeaders.Authorization, "Bearer bearer_valid_$uid")
            if (integrityHeader != null) {
                header("X-Play-Integrity-Token", integrityHeader)
            }
            contentType(ContentType.Application.Json)
            setBody(DailySubmitRequest(dateUtc, taps, integrityToken = integrityBody))
        }

    @Test
    fun `health and ready endpoints report status accurately`() =
        testApplication {
            val clock = FakeTimeProvider(initialEpochMs = 1_796_083_200_000L)
            val deps = ServerDependencies.createInMemory(config = testConfig(), timeProvider = clock)
            application { arrowflowModule(deps, enableCallLogging = false) }
            val client = jsonClient()

            val health = client.get("/health")
            assertThat(health.status).isEqualTo(HttpStatusCode.OK)
            val healthBody = health.body<HealthResponse>()
            assertThat(healthBody.status).isEqualTo("ok")
            assertThat(healthBody.serverTimeMs).isEqualTo(1_796_083_200_000L)

            val ready = client.get("/ready")
            assertThat(ready.status).isEqualTo(HttpStatusCode.OK)
            assertThat(ready.body<ReadyResponse>()).isEqualTo(ReadyResponse("ready", "up", "up"))
        }

    @Test
    fun `ready returns 503 when postgres check fails`() =
        testApplication {
            val base = ServerDependencies.createInMemory(config = testConfig())
            val unhealthyDeps =
                ServerDependencies(
                    config = base.config,
                    timeProvider = base.timeProvider,
                    authVerifier = base.authVerifier,
                    playIntegrityVerifier = base.playIntegrityVerifier,
                    playBillingVerifier = base.playBillingVerifier,
                    appCheckVerifier = base.appCheckVerifier,
                    rateLimiter = base.rateLimiter,
                    userRepository = base.userRepository,
                    dailyRepository = base.dailyRepository,
                    progressRepository = base.progressRepository,
                    billingRepository = base.billingRepository,
                    friendsRepository = base.friendsRepository,
                    reportRepository = base.reportRepository,
                    leaderboardStore = base.leaderboardStore,
                    profanityFilter = base.profanityFilter,
                    postgresHealthCheck = { false },
                )
            application { arrowflowModule(unhealthyDeps, enableCallLogging = false) }
            val client = jsonClient()

            val ready = client.get("/ready")
            assertThat(ready.status).isEqualTo(HttpStatusCode.ServiceUnavailable)
            assertThat(ready.body<ReadyResponse>()).isEqualTo(ReadyResponse("not_ready", "down", "up"))
        }

    @Test
    fun `daily today matches fixture seed and rejects invalid or expired auth`() =
        testApplication {
            val clock = FakeTimeProvider(initialEpochMs = 1_796_083_200_000L)
            val deps = ServerDependencies.createInMemory(config = testConfig("test-salt"), timeProvider = clock)
            application { arrowflowModule(deps, enableCallLogging = false) }
            val client = jsonClient()

            assertThat(client.get("/v1/daily/today").status).isEqualTo(HttpStatusCode.Unauthorized)
            val expired =
                client.get("/v1/daily/today") {
                    header(HttpHeaders.Authorization, "Bearer bearer_expired")
                }
            assertThat(expired.status).isEqualTo(HttpStatusCode.Unauthorized)

            val ok =
                client.get("/v1/daily/today") {
                    header(HttpHeaders.Authorization, "Bearer bearer_valid_user_test_1")
                }
            assertThat(ok.status).isEqualTo(HttpStatusCode.OK)
            val body = ok.body<DailyTodayResponse>()
            assertThat(body.dateUtc).isEqualTo("2026-12-01")
            assertThat(body.seed).isEqualTo(-8722041454102285012L)
            assertThat(body.difficultyTag).isEqualTo("MEDIUM")
            assertThat(body.generatorVersion).isEqualTo(1)
            assertThat(body.parMoves).isGreaterThan(0)
            assertThat(body.parTimeMs).isAtLeast(5_000L)
            assertThat(body.serverTimeMs).isEqualTo(1_796_083_200_000L)
        }

    @Test
    fun `weekday difficulty schedule maps all 7 days accurately`() {
        assertThat(DailyChallengeService.scheduleForWeekday(DayOfWeek.MONDAY))
            .isEqualTo(DifficultyBand.EASY to "EASY")
        assertThat(DailyChallengeService.scheduleForWeekday(DayOfWeek.TUESDAY))
            .isEqualTo(DifficultyBand.MEDIUM to "MEDIUM")
        assertThat(DailyChallengeService.scheduleForWeekday(DayOfWeek.WEDNESDAY))
            .isEqualTo(DifficultyBand.MEDIUM to "MEDIUM")
        assertThat(DailyChallengeService.scheduleForWeekday(DayOfWeek.THURSDAY))
            .isEqualTo(DifficultyBand.HARD to "HARD")
        assertThat(DailyChallengeService.scheduleForWeekday(DayOfWeek.FRIDAY))
            .isEqualTo(DifficultyBand.HARD to "HARD")
        assertThat(DailyChallengeService.scheduleForWeekday(DayOfWeek.SATURDAY))
            .isEqualTo(DifficultyBand.EXPERT to "EXPERT")
        assertThat(DailyChallengeService.scheduleForWeekday(DayOfWeek.SUNDAY))
            .isEqualTo(DifficultyBand.EXPERT to "EXPERT_SHOWCASE")
    }

    @Test
    fun `daily submit rejects tampered integrity, fast bots, illegal arrows, empty, truncated, and post-terminal`() =
        testApplication {
            val clock = FakeTimeProvider(initialEpochMs = 1_796_083_200_000L)
            val deps = ServerDependencies.createInMemory(config = testConfig(), timeProvider = clock)
            application { arrowflowModule(deps, enableCallLogging = false) }
            val client = jsonClient()

            val today =
                client
                    .get("/v1/daily/today") {
                        header(HttpHeaders.Authorization, "Bearer bearer_valid_user_test_1")
                    }.body<DailyTodayResponse>()
            val validTaps = buildValidTaps(today.dateUtc, difficultyTag = today.difficultyTag)

            val badIntegrity = client.submitDaily("user_test_1", today.dateUtc, validTaps, "integrity_tampered")
            assertThat(badIntegrity.status).isEqualTo(HttpStatusCode.Forbidden)

            val fastTaps = buildValidTaps(today.dateUtc, difficultyTag = today.difficultyTag, intervalMs = 50L)
            val fastResp = client.submitDaily("user_test_1", today.dateUtc, fastTaps)
            assertThat(fastResp.status).isEqualTo(HttpStatusCode.UnprocessableEntity)
            assertThat(fastResp.body<ErrorResponse>().error.code).isEqualTo("REPLAY_IMPLAUSIBLE_TIMING")

            val illegalArrowResp = client.submitDaily("user_test_1", today.dateUtc, listOf(DailyTapDto(400L, 999)))
            assertThat(illegalArrowResp.status).isEqualTo(HttpStatusCode.UnprocessableEntity)
            assertThat(illegalArrowResp.body<ErrorResponse>().error.code).isEqualTo("REPLAY_INVALID")

            val emptyResp = client.submitDaily("user_test_1", today.dateUtc, emptyList())
            assertThat(emptyResp.status).isEqualTo(HttpStatusCode.UnprocessableEntity)

            val truncatedResp = client.submitDaily("user_test_1", today.dateUtc, validTaps.take(1))
            assertThat(truncatedResp.status).isEqualTo(HttpStatusCode.UnprocessableEntity)
            assertThat(truncatedResp.body<ErrorResponse>().error.code).isEqualTo("REPLAY_INCOMPLETE")

            val extraTap = validTaps + DailyTapDto(validTaps.last().tMs + 300L, validTaps.first().arrowId)
            val postTerminalResp = client.submitDaily("user_test_1", today.dateUtc, extraTap)
            assertThat(postTerminalResp.status).isEqualTo(HttpStatusCode.UnprocessableEntity)
        }

    @Test
    fun `daily submit scores valid replay and enforces 1 ranked attempt per day`() =
        testApplication {
            val clock = FakeTimeProvider(initialEpochMs = 1_796_083_200_000L)
            val deps = ServerDependencies.createInMemory(config = testConfig(), timeProvider = clock)
            application { arrowflowModule(deps, enableCallLogging = false) }
            val client = jsonClient()

            val today =
                client
                    .get("/v1/daily/today") {
                        header(HttpHeaders.Authorization, "Bearer bearer_valid_user_test_1")
                    }.body<DailyTodayResponse>()
            val validTaps = buildValidTaps(today.dateUtc, difficultyTag = today.difficultyTag)

            val firstOk =
                client.submitDaily(
                    uid = "user_test_1",
                    dateUtc = today.dateUtc,
                    taps = validTaps,
                    integrityHeader = null,
                    integrityBody = "integrity_meets_device",
                )
            assertThat(firstOk.status).isEqualTo(HttpStatusCode.OK)
            val firstBody = firstOk.body<DailySubmitResponse>()
            assertThat(firstBody.accepted).isTrue()
            assertThat(firstBody.mistakes).isEqualTo(0)
            assertThat(firstBody.score).isEqualTo(1150)
            assertThat(firstBody.rank).isEqualTo(1)
            assertThat(firstBody.streak).isEqualTo(1)
            assertThat(firstBody.alreadyRanked).isFalse()
            assertThat(firstBody.replayHash).hasLength(64)

            val slowerTaps = buildValidTaps(today.dateUtc, difficultyTag = today.difficultyTag, intervalMs = 5_000L)
            val secondOk = client.submitDaily("user_test_1", today.dateUtc, slowerTaps)
            assertThat(secondOk.status).isEqualTo(HttpStatusCode.OK)
            val secondBody = secondOk.body<DailySubmitResponse>()
            assertThat(secondBody.alreadyRanked).isTrue()
            assertThat(secondBody.score).isEqualTo(firstBody.score)
            assertThat(secondBody.streak).isEqualTo(1)
            assertThat(secondBody.replayHash).isEqualTo(firstBody.replayHash)
        }

    @Test
    fun `offline 24h grace window accepts 12h late and rejects 25h late`() =
        testApplication {
            val dayEnd = Instant.parse("2026-12-02T00:00:00Z").toEpochMilli()
            val clock = FakeTimeProvider(initialEpochMs = dayEnd + 12L * 3_600_000L)
            val deps = ServerDependencies.createInMemory(config = testConfig(), timeProvider = clock)
            application { arrowflowModule(deps, enableCallLogging = false) }
            val client = jsonClient()

            val tapsDec1 = buildValidTaps("2026-12-01", difficultyTag = "MEDIUM")
            val acceptedLate = client.submitDaily("u1", "2026-12-01", tapsDec1)
            assertThat(acceptedLate.status).isEqualTo(HttpStatusCode.OK)

            clock.setEpochMs(dayEnd + 25L * 3_600_000L)
            val rejectedLate = client.submitDaily("u2", "2026-12-01", tapsDec1)
            assertThat(rejectedLate.status).isEqualTo(HttpStatusCode.BadRequest)
            assertThat(rejectedLate.body<ErrorResponse>().error.code).isEqualTo("SUBMISSION_WINDOW_EXPIRED")

            val futureDate = client.submitDaily("u2", "2026-12-10", tapsDec1)
            assertThat(futureDate.status).isEqualTo(HttpStatusCode.BadRequest)
        }

    @Test
    fun `streak increments daily, uses streak freeze across 1-day gap, and resets when no freeze`() =
        testApplication {
            val clock = FakeTimeProvider(initialEpochMs = Instant.parse("2026-11-30T10:00:00Z").toEpochMilli())
            val deps = ServerDependencies.createInMemory(config = testConfig(), timeProvider = clock)
            application { arrowflowModule(deps, enableCallLogging = false) }
            val client = jsonClient()

            val sync =
                client.post("/v1/progress/sync") {
                    header(HttpHeaders.Authorization, "Bearer bearer_valid_streaker")
                    contentType(ContentType.Application.Json)
                    setBody(
                        ProgressSyncRequest(
                            maxLevel = 1,
                            levelStars = emptyMap(),
                            inventoryDeltas = listOf(InventoryDeltaDto("f1", "STREAK_FREEZES", 1, "milestone", 1000L)),
                        ),
                    )
                }
            assertThat(sync.status).isEqualTo(HttpStatusCode.OK)

            assertThat(
                client
                    .submitDaily("streaker", "2026-11-30", buildValidTaps("2026-11-30", difficultyTag = "EASY"))
                    .body<DailySubmitResponse>()
                    .streak,
            ).isEqualTo(1)

            clock.setEpochMs(Instant.parse("2026-12-01T10:00:00Z").toEpochMilli())
            assertThat(
                client
                    .submitDaily("streaker", "2026-12-01", buildValidTaps("2026-12-01", difficultyTag = "MEDIUM"))
                    .body<DailySubmitResponse>()
                    .streak,
            ).isEqualTo(2)

            clock.setEpochMs(Instant.parse("2026-12-03T10:00:00Z").toEpochMilli())
            assertThat(
                client
                    .submitDaily("streaker", "2026-12-03", buildValidTaps("2026-12-03", difficultyTag = "HARD"))
                    .body<DailySubmitResponse>()
                    .streak,
            ).isEqualTo(3)

            clock.setEpochMs(Instant.parse("2026-12-05T10:00:00Z").toEpochMilli())
            assertThat(
                client
                    .submitDaily("streaker", "2026-12-05", buildValidTaps("2026-12-05", difficultyTag = "EXPERT"))
                    .body<DailySubmitResponse>()
                    .streak,
            ).isEqualTo(1)
        }
}
