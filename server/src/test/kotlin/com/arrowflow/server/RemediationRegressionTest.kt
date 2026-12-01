package com.arrowflow.server

import com.arrowflow.core.common.time.FakeTimeProvider
import com.arrowflow.core.levelgen.GeneratorConfig
import com.arrowflow.core.levelgen.LevelGenerator
import com.arrowflow.core.levelgen.SeedHasher
import com.arrowflow.server.config.ServerConfig
import com.arrowflow.server.config.VerificationMode
import com.arrowflow.server.domain.ApiException
import com.arrowflow.server.domain.BillingVerifyRequest
import com.arrowflow.server.domain.DailyChallengeService
import com.arrowflow.server.domain.DailySubmitRequest
import com.arrowflow.server.domain.DailySubmitResponse
import com.arrowflow.server.domain.DailyTapDto
import com.arrowflow.server.domain.ErrorResponse
import com.arrowflow.server.domain.InventoryDeltaDto
import com.arrowflow.server.domain.ProgressGetResponse
import com.arrowflow.server.domain.ProgressSyncRequest
import com.arrowflow.server.persistence.BillingState
import com.arrowflow.server.security.RateLimitConfig
import com.arrowflow.server.security.RateLimiter
import com.google.common.truth.Truth.assertThat
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.headers
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.time.Instant

class RemediationRegressionTest {
    private val testJson =
        Json {
            encodeDefaults = true
            ignoreUnknownKeys = true
        }

    private fun ApplicationTestBuilder.jsonClient(): HttpClient =
        createClient {
            install(ContentNegotiation) { json(testJson) }
        }

    private fun buildValidTaps(
        dateUtc: String,
        difficultyTag: String,
    ): List<DailyTapDto> {
        val seed = SeedHasher.dailySeed(dateUtc, "test-salt", 1)
        val band = DailyChallengeService.bandFromDifficultyTag(difficultyTag)
        val gen = LevelGenerator.generateFromSeed(seed, band, "daily-$dateUtc", GeneratorConfig(generatorVersion = 1))
        return gen.solutionOrder.mapIndexed { idx, arrowId ->
            DailyTapDto(tMs = 400L + idx * 200L, arrowId = arrowId)
        }
    }

    private suspend fun HttpClient.submitDaily(
        uid: String,
        dateUtc: String,
        taps: List<DailyTapDto>,
    ) = post("/v1/daily/submit") {
        header(HttpHeaders.Authorization, "Bearer bearer_valid_$uid")
        header("X-Play-Integrity-Token", "integrity_meets_device")
        contentType(ContentType.Application.Json)
        setBody(DailySubmitRequest(dateUtc, taps))
    }

    @Test
    fun `direct Netty mode ignores spoofed X-Forwarded-For headers for IP rate limiting`() =
        testApplication {
            val clock = FakeTimeProvider(initialEpochMs = 1_796_083_200_000L)
            val deps =
                ServerDependencies.createInMemory(
                    config = ServerConfig(dailySeedSalt = "test-salt", perIpPerMinuteLimit = 2),
                    timeProvider = clock,
                )
            application { arrowflowModule(deps, enableCallLogging = false) }
            val client = jsonClient()

            repeat(2) {
                assertThat(client.get("/v1/config").status).isEqualTo(HttpStatusCode.OK)
            }

            repeat(5) { idx ->
                val resp =
                    client.get("/v1/config") {
                        header("X-Forwarded-For", "203.0.113.$idx")
                    }
                assertThat(resp.status).isEqualTo(HttpStatusCode.TooManyRequests)
                assertThat(resp.body<ErrorResponse>().error.code).isEqualTo("RATE_LIMITED")
            }
        }

    @Test
    fun `trusted proxy mode resolves rightmost hop from X-Forwarded-For and blocks prepended spoofs`() =
        testApplication {
            val clock = FakeTimeProvider(initialEpochMs = 1_796_083_200_000L)
            val deps =
                ServerDependencies.createInMemory(
                    config =
                        ServerConfig(
                            dailySeedSalt = "test-salt",
                            perIpPerMinuteLimit = 2,
                            trustProxyHeaders = true,
                            trustedProxyHops = 1,
                        ),
                    timeProvider = clock,
                )
            application { arrowflowModule(deps, enableCallLogging = false) }
            val client = jsonClient()

            val r1 =
                client.get("/v1/config") {
                    header("X-Forwarded-For", "203.0.113.10, 198.51.100.42")
                }
            val r2 =
                client.get("/v1/config") {
                    header("X-Forwarded-For", "203.0.113.11, 198.51.100.42")
                }
            assertThat(r1.status).isEqualTo(HttpStatusCode.OK)
            assertThat(r2.status).isEqualTo(HttpStatusCode.OK)

            val spoofedSingleHeader =
                client.get("/v1/config") {
                    header("X-Forwarded-For", "203.0.113.99, 198.51.100.42")
                }
            assertThat(spoofedSingleHeader.status).isEqualTo(HttpStatusCode.TooManyRequests)

            val spoofedMultiHeader =
                client.get("/v1/config") {
                    headers {
                        append("X-Forwarded-For", "203.0.113.77")
                        append("X-Forwarded-For", "198.51.100.42")
                    }
                }
            assertThat(spoofedMultiHeader.status).isEqualTo(HttpStatusCode.TooManyRequests)

            val otherRealClient =
                client.get("/v1/config") {
                    header("X-Forwarded-For", "203.0.113.10, 198.51.100.99")
                }
            assertThat(otherRealClient.status).isEqualTo(HttpStatusCode.OK)
        }

    @Test
    fun `billing verify rejects mismatched productId on existing purchaseToken with 409`() =
        testApplication {
            val clock = FakeTimeProvider(initialEpochMs = 1_796_083_200_000L)
            val deps =
                ServerDependencies.createInMemory(
                    config = ServerConfig(dailySeedSalt = "test-salt"),
                    timeProvider = clock,
                )
            application { arrowflowModule(deps, enableCallLogging = false) }
            val client = jsonClient()

            val ok =
                client.post("/v1/billing/verify") {
                    header(HttpHeaders.Authorization, "Bearer bearer_valid_bill_mismatch")
                    header("X-Play-Integrity-Token", "integrity_meets_device")
                    contentType(ContentType.Application.Json)
                    setBody(BillingVerifyRequest("remove_ads", "tok_valid_mismatch1"))
                }
            assertThat(ok.status).isEqualTo(HttpStatusCode.OK)

            val mismatch =
                client.post("/v1/billing/verify") {
                    header(HttpHeaders.Authorization, "Bearer bearer_valid_bill_mismatch")
                    header("X-Play-Integrity-Token", "integrity_meets_device")
                    contentType(ContentType.Application.Json)
                    setBody(BillingVerifyRequest("starter_pack", "tok_valid_mismatch1"))
                }
            assertThat(mismatch.status).isEqualTo(HttpStatusCode.Conflict)
            assertThat(mismatch.body<ErrorResponse>().error.code).isEqualTo("PURCHASE_TOKEN_CONFLICT")

            val progress = deps.progressRepository.getProgress("bill_mismatch")
            assertThat(progress.removeAds).isTrue()
            assertThat(progress.starterPackOwned).isFalse()
            assertThat(progress.inventory.hints).isEqualTo(3)
            assertThat(progress.inventory.undos).isEqualTo(3)
            assertThat(progress.inventory.unlockedThemes).doesNotContain("midnight_neon")

            val repoConflict =
                assertThrows<ApiException> {
                    deps.billingRepository.applyVerification(
                        userId = "bill_mismatch",
                        productId = "starter_pack",
                        purchaseToken = "tok_valid_mismatch1",
                        newState = BillingState.PURCHASED,
                        nowMs = clock.nowEpochMs(),
                    )
                }
            assertThat(repoConflict.status).isEqualTo(HttpStatusCode.Conflict)
            assertThat(repoConflict.code).isEqualTo("PURCHASE_TOKEN_CONFLICT")
        }

    @Test
    fun `out-of-order grace-window daily sync Dec 4 then Dec 6 then Dec 5 yields streak 3`() =
        testApplication {
            val clock = FakeTimeProvider(initialEpochMs = Instant.parse("2026-12-04T12:00:00Z").toEpochMilli())
            val deps =
                ServerDependencies.createInMemory(
                    config = ServerConfig(dailySeedSalt = "test-salt"),
                    timeProvider = clock,
                )
            application { arrowflowModule(deps, enableCallLogging = false) }
            val client = jsonClient()

            val dec4 =
                client
                    .submitDaily("oo_user", "2026-12-04", buildValidTaps("2026-12-04", "HARD"))
                    .body<DailySubmitResponse>()
            assertThat(dec4.streak).isEqualTo(1)

            clock.setEpochMs(Instant.parse("2026-12-06T01:00:00Z").toEpochMilli())
            val dec6 =
                client
                    .submitDaily("oo_user", "2026-12-06", buildValidTaps("2026-12-06", "EXPERT_SHOWCASE"))
                    .body<DailySubmitResponse>()
            assertThat(dec6.streak).isEqualTo(1)

            clock.setEpochMs(Instant.parse("2026-12-06T01:05:00Z").toEpochMilli())
            val dec5Resp = client.submitDaily("oo_user", "2026-12-05", buildValidTaps("2026-12-05", "EXPERT"))
            assertThat(dec5Resp.status).isEqualTo(HttpStatusCode.OK)
            val dec5 = dec5Resp.body<DailySubmitResponse>()
            assertThat(dec5.streak).isEqualTo(3)

            val progress =
                client
                    .get("/v1/progress") {
                        header(HttpHeaders.Authorization, "Bearer bearer_valid_oo_user")
                    }.body<ProgressGetResponse>()
            assertThat(progress.streak.current).isEqualTo(3)
            assertThat(progress.streak.best).isEqualTo(3)
            assertThat(progress.streak.lastCompletedDateUtc).isEqualTo("2026-12-06")
        }

    @Test
    fun `out-of-order grace-window sync refunds unnecessary freeze and preserves earlier freeze bridges`() =
        testApplication {
            val clock = FakeTimeProvider(initialEpochMs = Instant.parse("2026-12-04T12:00:00Z").toEpochMilli())
            val deps =
                ServerDependencies.createInMemory(
                    config = ServerConfig(dailySeedSalt = "test-salt"),
                    timeProvider = clock,
                )
            application { arrowflowModule(deps, enableCallLogging = false) }
            val client = jsonClient()

            client.post("/v1/progress/sync") {
                header(HttpHeaders.Authorization, "Bearer bearer_valid_oo_freeze")
                contentType(ContentType.Application.Json)
                setBody(
                    ProgressSyncRequest(
                        maxLevel = 1,
                        levelStars = emptyMap(),
                        inventoryDeltas = listOf(InventoryDeltaDto("f-oo-1", "STREAK_FREEZES", 1, "grant", 100L)),
                    ),
                )
            }

            client.submitDaily("oo_freeze", "2026-12-04", buildValidTaps("2026-12-04", "HARD"))
            clock.setEpochMs(Instant.parse("2026-12-06T01:00:00Z").toEpochMilli())
            val dec6 =
                client
                    .submitDaily("oo_freeze", "2026-12-06", buildValidTaps("2026-12-06", "EXPERT_SHOWCASE"))
                    .body<DailySubmitResponse>()
            assertThat(dec6.streak).isEqualTo(2)

            clock.setEpochMs(Instant.parse("2026-12-06T01:05:00Z").toEpochMilli())
            val dec5 =
                client
                    .submitDaily("oo_freeze", "2026-12-05", buildValidTaps("2026-12-05", "EXPERT"))
                    .body<DailySubmitResponse>()
            assertThat(dec5.streak).isEqualTo(3)

            val progRefund =
                client
                    .get("/v1/progress") {
                        header(HttpHeaders.Authorization, "Bearer bearer_valid_oo_freeze")
                    }.body<ProgressGetResponse>()
            assertThat(progRefund.streak.freezesAvailable).isEqualTo(1)

            // Bridge Dec 7 gap (Dec 8) with refunded freeze, skip Dec 9 (0 freezes), submit Dec 10 then Dec 9
            clock.setEpochMs(Instant.parse("2026-12-08T12:00:00Z").toEpochMilli())
            val dec8 =
                client
                    .submitDaily("oo_freeze", "2026-12-08", buildValidTaps("2026-12-08", "MEDIUM"))
                    .body<DailySubmitResponse>()
            assertThat(dec8.streak).isEqualTo(4)

            clock.setEpochMs(Instant.parse("2026-12-10T01:00:00Z").toEpochMilli())
            val dec10 =
                client
                    .submitDaily("oo_freeze", "2026-12-10", buildValidTaps("2026-12-10", "HARD"))
                    .body<DailySubmitResponse>()
            assertThat(dec10.streak).isEqualTo(1)

            clock.setEpochMs(Instant.parse("2026-12-10T01:05:00Z").toEpochMilli())
            val dec9 =
                client
                    .submitDaily("oo_freeze", "2026-12-09", buildValidTaps("2026-12-09", "MEDIUM"))
                    .body<DailySubmitResponse>()
            assertThat(dec9.streak).isEqualTo(6)
        }

    @Test
    fun `ServerConfig fails fast when any prod mode lacks daily salt and configures Cloud Run proxy defaults`() {
        assertThrows<IllegalStateException> {
            ServerConfig.fromEnv(mapOf("ARROWFLOW_AUTH_MODE" to "stub", "ARROWFLOW_INTEGRITY_MODE" to "prod"))
        }
        assertThrows<IllegalStateException> {
            ServerConfig.fromEnv(mapOf("ARROWFLOW_AUTH_MODE" to "stub", "ARROWFLOW_BILLING_MODE" to "prod"))
        }
        assertThrows<IllegalStateException> {
            ServerConfig.fromEnv(mapOf("K_SERVICE" to "arrowflow-api"))
        }

        val cloudRunCfg =
            ServerConfig.fromEnv(
                mapOf(
                    "K_SERVICE" to "arrowflow-api",
                    "ARROWFLOW_DAILY_SALT" to "cloud-run-secret-salt",
                ),
            )
        assertThat(cloudRunCfg.authMode).isEqualTo(VerificationMode.FIREBASE_PROD)
        assertThat(cloudRunCfg.trustProxyHeaders).isTrue()
        assertThat(cloudRunCfg.trustedProxyHops).isEqualTo(1)
    }

    @Test
    fun `RateLimiter opportunistically prunes expired buckets`() {
        val clock = FakeTimeProvider(initialEpochMs = 1_796_083_200_000L)
        val limiter = RateLimiter(clock, RateLimitConfig(perIpPerMinute = 5, windowMs = 60_000L))

        repeat(500) { idx ->
            assertThat(limiter.checkIp("10.0.0.$idx").allowed).isTrue()
        }
        assertThat(limiter.bucketCount()).isEqualTo(500)

        clock.advanceBy(61_000L)
        repeat(4_100) { idx ->
            assertThat(limiter.checkIp("10.1.0.$idx").allowed).isTrue()
        }
        assertThat(limiter.bucketCount()).isAtMost(4_100)
    }
}
