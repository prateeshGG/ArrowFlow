package com.arrowflow.e2e.server.contract

import com.arrowflow.core.common.time.FakeTimeProvider
import com.arrowflow.e2e.server.contract.ContractTestSupport.HEADER_INTEGRITY
import com.arrowflow.e2e.server.contract.ContractTestSupport.TAMPERED_INTEGRITY
import com.arrowflow.e2e.server.contract.ContractTestSupport.VALID_INTEGRITY
import com.arrowflow.e2e.server.contract.ContractTestSupport.bearer
import com.arrowflow.e2e.server.contract.ContractTestSupport.fetchDailyToday
import com.arrowflow.e2e.server.contract.ContractTestSupport.jsonBody
import com.arrowflow.e2e.server.contract.ContractTestSupport.loadJsonFixture
import com.arrowflow.e2e.server.contract.ContractTestSupport.runContractTest
import com.arrowflow.e2e.server.contract.ContractTestSupport.solveDailyTaps
import com.arrowflow.server.config.ServerConfig
import com.arrowflow.server.domain.DailySubmitRequest
import com.arrowflow.server.domain.DailySubmitResponse
import com.arrowflow.server.domain.DailyTapDto
import com.arrowflow.server.domain.DailyTodayResponse
import com.arrowflow.server.domain.ErrorResponse
import com.arrowflow.server.domain.InventoryDeltaDto
import com.arrowflow.server.domain.ProgressGetResponse
import com.arrowflow.server.domain.ProgressSyncRequest
import com.google.common.truth.Truth.assertThat
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.HttpStatusCode
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test

@Tag("ktor-embedded")
class DailyAndAntiCheatContractTest {
    @Test
    fun `T1-F16-01 daily today enforces auth and returns deterministic seed matching fixture`() {
        val fix = loadJsonFixture("configs/FIX-DAILY-AUTH-INTEGRITY.json")
        val dailyObj = fix["dailyToday"]!!.jsonObject
        val expectedDate = dailyObj["dateUtc"]!!.jsonPrimitive.content
        val salt = dailyObj["testSalt"]!!.jsonPrimitive.content
        val expectedSeed = dailyObj["expectedSeed"]!!.jsonPrimitive.content.toLong()
        val serverTimeMs = dailyObj["serverTimeMs"]!!.jsonPrimitive.content.toLong()
        val validToken =
            fix["authTokens"]!!
                .jsonObject["valid"]!!
                .jsonObject["token"]!!
                .jsonPrimitive.content
        val expiredToken =
            fix["authTokens"]!!
                .jsonObject["expired"]!!
                .jsonObject["token"]!!
                .jsonPrimitive.content

        runContractTest(
            config = ServerConfig(dailySeedSalt = salt),
            timeProvider = FakeTimeProvider(initialEpochMs = serverTimeMs),
        ) { client, _ ->
            val unauth = client.get("/v1/daily/today")
            assertThat(unauth.status).isEqualTo(HttpStatusCode.Unauthorized)

            val expired =
                client.get("/v1/daily/today") {
                    bearer(expiredToken)
                }
            assertThat(expired.status).isEqualTo(HttpStatusCode.Unauthorized)

            val ok =
                client.get("/v1/daily/today") {
                    bearer(validToken)
                }
            assertThat(ok.status).isEqualTo(HttpStatusCode.OK)
            val body = ok.body<DailyTodayResponse>()
            assertThat(body.dateUtc).isEqualTo(expectedDate)
            assertThat(body.seed).isEqualTo(expectedSeed)
            assertThat(body.serverTimeMs).isEqualTo(serverTimeMs)
            assertThat(body.parMoves).isGreaterThan(0)
            assertThat(body.parTimeMs).isGreaterThan(0L)
        }
    }

    @Test
    fun `T1-F16-02 daily submit scores valid replay and marks second attempt alreadyRanked`() {
        val clock = FakeTimeProvider(initialEpochMs = DEC_01_EPOCH_MS)
        runContractTest(timeProvider = clock) { client, _ ->
            val today = fetchDailyToday(client, USER_1_TOKEN)
            val taps = solveDailyTaps(today, stepMs = VALID_STEP_MS)

            val first =
                client.post("/v1/daily/submit") {
                    bearer(USER_1_TOKEN)
                    header(HEADER_INTEGRITY, VALID_INTEGRITY)
                    jsonBody()
                    setBody(DailySubmitRequest(today.dateUtc, taps, VALID_INTEGRITY))
                }
            assertThat(first.status).isEqualTo(HttpStatusCode.OK)
            val firstResp = first.body<DailySubmitResponse>()
            assertThat(firstResp.accepted).isTrue()
            assertThat(firstResp.alreadyRanked).isFalse()
            assertThat(firstResp.rank).isEqualTo(1)
            assertThat(firstResp.score).isGreaterThan(0)
            assertThat(firstResp.mistakes).isEqualTo(0)
            assertThat(firstResp.streak).isEqualTo(1)
            assertThat(firstResp.replayHash).hasLength(SHA256_HEX_LEN)

            val second =
                client.post("/v1/daily/submit") {
                    bearer(USER_1_TOKEN)
                    header(HEADER_INTEGRITY, VALID_INTEGRITY)
                    jsonBody()
                    setBody(DailySubmitRequest(today.dateUtc, taps, VALID_INTEGRITY))
                }
            assertThat(second.status).isEqualTo(HttpStatusCode.OK)
            val secondResp = second.body<DailySubmitResponse>()
            assertThat(secondResp.accepted).isTrue()
            assertThat(secondResp.alreadyRanked).isTrue()
            assertThat(secondResp.score).isEqualTo(firstResp.score)
            assertThat(secondResp.replayHash).isEqualTo(firstResp.replayHash)
        }
    }

    @Test
    fun `T1-F16-03 anti-cheat rejects tampered integrity fast bot illegal arrow truncated and post-terminal taps`() {
        val clock = FakeTimeProvider(initialEpochMs = DEC_01_EPOCH_MS)
        runContractTest(timeProvider = clock) { client, _ ->
            val today = fetchDailyToday(client, USER_1_TOKEN)
            val validTaps = solveDailyTaps(today, stepMs = VALID_STEP_MS)

            val tampered =
                client.post("/v1/daily/submit") {
                    bearer(USER_1_TOKEN)
                    header(HEADER_INTEGRITY, TAMPERED_INTEGRITY)
                    jsonBody()
                    setBody(DailySubmitRequest(today.dateUtc, validTaps, TAMPERED_INTEGRITY))
                }
            assertThat(tampered.status).isEqualTo(HttpStatusCode.Forbidden)
            assertThat(tampered.body<ErrorResponse>().error.code).isEqualTo("INTEGRITY_FAILED")

            val fastTaps = solveDailyTaps(today, stepMs = BOT_STEP_MS)
            val botResp =
                client.post("/v1/daily/submit") {
                    bearer(USER_1_TOKEN)
                    header(HEADER_INTEGRITY, VALID_INTEGRITY)
                    jsonBody()
                    setBody(DailySubmitRequest(today.dateUtc, fastTaps, VALID_INTEGRITY))
                }
            assertThat(botResp.status).isEqualTo(HttpStatusCode.UnprocessableEntity)
            assertThat(botResp.body<ErrorResponse>().error.code).isEqualTo("REPLAY_IMPLAUSIBLE_TIMING")

            val illegalTaps = listOf(DailyTapDto(tMs = VALID_STEP_MS, arrowId = ILLEGAL_ARROW_ID))
            val illegalResp =
                client.post("/v1/daily/submit") {
                    bearer(USER_1_TOKEN)
                    header(HEADER_INTEGRITY, VALID_INTEGRITY)
                    jsonBody()
                    setBody(DailySubmitRequest(today.dateUtc, illegalTaps, VALID_INTEGRITY))
                }
            assertThat(illegalResp.status).isEqualTo(HttpStatusCode.UnprocessableEntity)
            assertThat(illegalResp.body<ErrorResponse>().error.code).isEqualTo("REPLAY_INVALID")

            val emptyResp =
                client.post("/v1/daily/submit") {
                    bearer(USER_1_TOKEN)
                    header(HEADER_INTEGRITY, VALID_INTEGRITY)
                    jsonBody()
                    setBody(DailySubmitRequest(today.dateUtc, emptyList(), VALID_INTEGRITY))
                }
            assertThat(emptyResp.status).isEqualTo(HttpStatusCode.UnprocessableEntity)

            val truncatedResp =
                client.post("/v1/daily/submit") {
                    bearer(USER_1_TOKEN)
                    header(HEADER_INTEGRITY, VALID_INTEGRITY)
                    jsonBody()
                    setBody(DailySubmitRequest(today.dateUtc, validTaps.dropLast(1), VALID_INTEGRITY))
                }
            assertThat(truncatedResp.status).isEqualTo(HttpStatusCode.UnprocessableEntity)
            assertThat(truncatedResp.body<ErrorResponse>().error.code).isEqualTo("REPLAY_INCOMPLETE")

            val extraTap = DailyTapDto(tMs = validTaps.last().tMs + VALID_STEP_MS, arrowId = validTaps.last().arrowId)
            val postTerminalResp =
                client.post("/v1/daily/submit") {
                    bearer(USER_1_TOKEN)
                    header(HEADER_INTEGRITY, VALID_INTEGRITY)
                    jsonBody()
                    setBody(DailySubmitRequest(today.dateUtc, validTaps + extraTap, VALID_INTEGRITY))
                }
            assertThat(postTerminalResp.status).isEqualTo(HttpStatusCode.UnprocessableEntity)
            assertThat(postTerminalResp.body<ErrorResponse>().error.code).isEqualTo("REPLAY_INVALID")
        }
    }

    @Test
    fun `T1-F17-01 daily submit allows 24h offline grace window and rejects 25h expired or future date`() {
        val clock = FakeTimeProvider(initialEpochMs = DEC_01_EPOCH_MS)
        runContractTest(timeProvider = clock) { client, _ ->
            val dec1 = fetchDailyToday(client, USER_1_TOKEN)
            val dec1Taps = solveDailyTaps(dec1)

            val futureResp =
                client.post("/v1/daily/submit") {
                    bearer(USER_1_TOKEN)
                    header(HEADER_INTEGRITY, VALID_INTEGRITY)
                    jsonBody()
                    setBody(DailySubmitRequest("2026-12-02", dec1Taps, VALID_INTEGRITY))
                }
            assertThat(futureResp.status).isEqualTo(HttpStatusCode.BadRequest)
            assertThat(futureResp.body<ErrorResponse>().error.code).isEqualTo("SUBMISSION_WINDOW_EXPIRED")

            // Advance 36h -> 12h after Dec 1 UTC day end (inside 24h grace window)
            clock.advanceBy(HOURS_36_MS)
            val withinGrace =
                client.post("/v1/daily/submit") {
                    bearer(USER_1_TOKEN)
                    header(HEADER_INTEGRITY, VALID_INTEGRITY)
                    jsonBody()
                    setBody(DailySubmitRequest(dec1.dateUtc, dec1Taps, VALID_INTEGRITY))
                }
            assertThat(withinGrace.status).isEqualTo(HttpStatusCode.OK)
            assertThat(withinGrace.body<DailySubmitResponse>().accepted).isTrue()

            // Advance +13h (total 25h after Dec 1 UTC day end -> expired for user 2)
            clock.advanceBy(HOURS_13_MS)
            val expiredResp =
                client.post("/v1/daily/submit") {
                    bearer(USER_2_TOKEN)
                    header(HEADER_INTEGRITY, VALID_INTEGRITY)
                    jsonBody()
                    setBody(DailySubmitRequest(dec1.dateUtc, dec1Taps, VALID_INTEGRITY))
                }
            assertThat(expiredResp.status).isEqualTo(HttpStatusCode.BadRequest)
            assertThat(expiredResp.body<ErrorResponse>().error.code).isEqualTo("SUBMISSION_WINDOW_EXPIRED")
        }
    }

    @Test
    fun `T1-F17-02 streak freeze bridges single missed day and resets after unbridged multi-day gap`() {
        val clock = FakeTimeProvider(initialEpochMs = DEC_01_EPOCH_MS)
        runContractTest(timeProvider = clock) { client, _ ->
            // Grant 1 streak freeze
            val sync =
                client.post("/v1/progress/sync") {
                    bearer(USER_1_TOKEN)
                    jsonBody()
                    setBody(
                        ProgressSyncRequest(
                            maxLevel = 1,
                            levelStars = emptyMap(),
                            inventoryDeltas =
                                listOf(
                                    InventoryDeltaDto("freeze-1", "STREAK_FREEZES", 1, "reward", clock.nowEpochMs()),
                                ),
                        ),
                    )
                }
            assertThat(sync.status).isEqualTo(HttpStatusCode.OK)

            val day1 = fetchDailyToday(client, USER_1_TOKEN)
            val r1 =
                client
                    .post("/v1/daily/submit") {
                        bearer(USER_1_TOKEN)
                        header(HEADER_INTEGRITY, VALID_INTEGRITY)
                        jsonBody()
                        setBody(DailySubmitRequest(day1.dateUtc, solveDailyTaps(day1), VALID_INTEGRITY))
                    }.body<DailySubmitResponse>()
            assertThat(r1.streak).isEqualTo(1)

            // Skip Dec 2 -> submit Dec 3 using the available freeze
            clock.advanceBy(DAYS_2_MS)
            val day3 = fetchDailyToday(client, USER_1_TOKEN)
            val r3 =
                client
                    .post("/v1/daily/submit") {
                        bearer(USER_1_TOKEN)
                        header(HEADER_INTEGRITY, VALID_INTEGRITY)
                        jsonBody()
                        setBody(DailySubmitRequest(day3.dateUtc, solveDailyTaps(day3), VALID_INTEGRITY))
                    }.body<DailySubmitResponse>()
            assertThat(r3.streak).isEqualTo(2)

            val progressAfterFreeze =
                client.get("/v1/progress") { bearer(USER_1_TOKEN) }.body<ProgressGetResponse>()
            assertThat(progressAfterFreeze.streak.freezesAvailable).isEqualTo(0)

            // Skip 2 days (Dec 4 & Dec 5) -> submit Dec 6 resets streak to 1
            clock.advanceBy(DAYS_3_MS)
            val day6 = fetchDailyToday(client, USER_1_TOKEN)
            val r6 =
                client
                    .post("/v1/daily/submit") {
                        bearer(USER_1_TOKEN)
                        header(HEADER_INTEGRITY, VALID_INTEGRITY)
                        jsonBody()
                        setBody(DailySubmitRequest(day6.dateUtc, solveDailyTaps(day6), VALID_INTEGRITY))
                    }.body<DailySubmitResponse>()
            assertThat(r6.streak).isEqualTo(1)
        }
    }

    private companion object {
        private const val DEC_01_EPOCH_MS: Long = 1_796_083_200_000L
        private const val HOURS_36_MS: Long = 36L * 3_600_000L
        private const val HOURS_13_MS: Long = 13L * 3_600_000L
        private const val DAYS_2_MS: Long = 2L * 86_400_000L
        private const val DAYS_3_MS: Long = 3L * 86_400_000L
        private const val VALID_STEP_MS: Long = 250L
        private const val BOT_STEP_MS: Long = 50L
        private const val ILLEGAL_ARROW_ID: Int = 999_999
        private const val SHA256_HEX_LEN: Int = 64
        private const val USER_1_TOKEN: String = "bearer_valid_user_test_1"
        private const val USER_2_TOKEN: String = "bearer_valid_user_test_2"
    }
}
