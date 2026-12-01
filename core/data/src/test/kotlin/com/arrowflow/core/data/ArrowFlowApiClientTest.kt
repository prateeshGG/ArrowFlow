package com.arrowflow.core.data

import com.arrowflow.core.common.coroutines.TestDispatcherProvider
import com.arrowflow.core.common.result.AppError
import com.arrowflow.core.common.result.AppResult
import com.arrowflow.core.data.remote.AcceptedResponseDto
import com.arrowflow.core.data.remote.AddFriendRequestDto
import com.arrowflow.core.data.remote.AddFriendResponseDto
import com.arrowflow.core.data.remote.AllTimeLeaderboardResponseDto
import com.arrowflow.core.data.remote.ApiHttpException
import com.arrowflow.core.data.remote.ApiRequestExecutor
import com.arrowflow.core.data.remote.ArrowFlowApiClient
import com.arrowflow.core.data.remote.BillingVerifyRequestDto
import com.arrowflow.core.data.remote.BillingVerifyResponseDto
import com.arrowflow.core.data.remote.ConfigResponseDto
import com.arrowflow.core.data.remote.DailyLeaderboardResponseDto
import com.arrowflow.core.data.remote.DailySubmitRequestDto
import com.arrowflow.core.data.remote.DailySubmitResponseDto
import com.arrowflow.core.data.remote.DailyTapDto
import com.arrowflow.core.data.remote.DailyTodayResponseDto
import com.arrowflow.core.data.remote.DeleteProfileResponseDto
import com.arrowflow.core.data.remote.ErrorDetailDto
import com.arrowflow.core.data.remote.ErrorResponseDto
import com.arrowflow.core.data.remote.FeatureFlagsDto
import com.arrowflow.core.data.remote.FriendSummaryDto
import com.arrowflow.core.data.remote.FriendsListResponseDto
import com.arrowflow.core.data.remote.HealthResponseDto
import com.arrowflow.core.data.remote.InventoryDto
import com.arrowflow.core.data.remote.LeaderboardEntryDto
import com.arrowflow.core.data.remote.ProfileUpdateRequestDto
import com.arrowflow.core.data.remote.ProfileUpdateResponseDto
import com.arrowflow.core.data.remote.ProgressGetResponseDto
import com.arrowflow.core.data.remote.ProgressSyncRequestDto
import com.arrowflow.core.data.remote.ProgressSyncResponseDto
import com.arrowflow.core.data.remote.ReadyResponseDto
import com.arrowflow.core.data.remote.RemoveFriendResponseDto
import com.arrowflow.core.data.remote.ReportProfileRequestDto
import com.arrowflow.core.data.remote.StreakDto
import com.arrowflow.core.data.security.FakeAuthTokenProvider
import com.arrowflow.core.data.security.FakeIntegrityTokenProvider
import com.google.common.truth.Truth.assertThat
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.io.IOException

class ArrowFlowApiClientTest {
    private val json = ArrowFlowApiClient.DEFAULT_JSON
    private val dispatchers = TestDispatcherProvider()
    private val jsonHeaders = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())

    private fun createClient(
        authProvider: FakeAuthTokenProvider = FakeAuthTokenProvider(),
        integrityProvider: FakeIntegrityTokenProvider = FakeIntegrityTokenProvider(),
        handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData,
    ): ArrowFlowApiClient {
        val engine = MockEngine { req -> handler(req) }
        val httpClient =
            HttpClient(engine) {
                install(ContentNegotiation) {
                    json(json)
                }
            }
        return ArrowFlowApiClient(
            httpClient = httpClient,
            baseUrl = "https://mock.arrowflow.test",
            authTokenProvider = authProvider,
            integrityTokenProvider = integrityProvider,
            dispatchers = dispatchers,
            json = json,
        )
    }

    @Test
    fun allRoutesDecodeAndSendExpectedHeaders() =
        runTest(dispatchers.testDispatcher) {
            val visitedPaths = mutableListOf<String>()
            val client =
                createClient { req ->
                    visitedPaths.add("${req.method.value} ${req.url.encodedPath}")
                    handleHappyRoute(req)
                }

            assertThat(client.health()).isInstanceOf(AppResult.Success::class.java)
            assertThat(client.ready()).isInstanceOf(AppResult.Success::class.java)
            assertThat(client.getDailyToday()).isInstanceOf(AppResult.Success::class.java)
            val submitReq = DailySubmitRequestDto("2026-12-01", listOf(DailyTapDto(200L, 1)))
            assertThat(client.submitDaily(submitReq)).isInstanceOf(AppResult.Success::class.java)
            assertThat(client.getDailyLeaderboard(date = "2026-12-01")).isInstanceOf(AppResult.Success::class.java)
            assertThat(client.getAllTimeLeaderboard()).isInstanceOf(AppResult.Success::class.java)
            assertThat(client.getProgress()).isInstanceOf(AppResult.Success::class.java)
            assertThat(client.syncProgress(ProgressSyncRequestDto(5, mapOf(1 to 3))))
                .isInstanceOf(AppResult.Success::class.java)
            assertThat(client.updateProfile(ProfileUpdateRequestDto("Ace", 2, "IN")))
                .isInstanceOf(AppResult.Success::class.java)
            assertThat(client.reportProfile(ReportProfileRequestDto("u2", "spam")))
                .isInstanceOf(AppResult.Success::class.java)
            assertThat(client.deleteProfile()).isInstanceOf(AppResult.Success::class.java)
            assertThat(client.getFriends()).isInstanceOf(AppResult.Success::class.java)
            assertThat(client.addFriend(AddFriendRequestDto(friendCode = "AF_99")))
                .isInstanceOf(AppResult.Success::class.java)
            assertThat(client.removeFriend("u2")).isInstanceOf(AppResult.Success::class.java)
            assertThat(client.verifyBilling(BillingVerifyRequestDto("remove_ads", "tok_1")))
                .isInstanceOf(AppResult.Success::class.java)
            assertThat(client.getConfig()).isInstanceOf(AppResult.Success::class.java)
            assertThat(visitedPaths).hasSize(16)
        }

    @Test
    fun errorEnvelopesAndOfflineIoMapToTypedAppErrorsAndRefreshAuth() =
        runTest(dispatchers.testDispatcher) {
            val authProvider = FakeAuthTokenProvider(token = "expired_tok")
            var attempt = 0
            val client =
                createClient(authProvider = authProvider) { req ->
                    handleErrorRoute(req, authProvider) { ++attempt }
                }

            assertThat(client.getDailyToday()).isInstanceOf(AppResult.Success::class.java)
            assertThat(authProvider.refreshCount).isEqualTo(1)

            val err422 = client.submitDaily(DailySubmitRequestDto("2026-12-01", emptyList())) as AppResult.Error
            assertThat(err422.error).isInstanceOf(AppError.Validation::class.java)
            assertThat((err422.cause as ApiHttpException).errorCode).isEqualTo("REPLAY_IMPLAUSIBLE_TIMING")

            val err409 = client.verifyBilling(BillingVerifyRequestDto("remove_ads", "tok")) as AppResult.Error
            assertThat(err409.error).isInstanceOf(AppError.Billing::class.java)

            val err429 = client.getDailyLeaderboard() as AppResult.Error
            assertThat(err429.error).isEqualTo(AppError.RateLimited(30L, "RATE_LIMITED: Slow down"))

            val err503 = client.getConfig() as AppResult.Error
            assertThat((err503.error as AppError.Server).statusCode).isEqualTo(503)

            val errIo = client.health() as AppResult.Error
            assertThat(errIo.error).isInstanceOf(AppError.Network::class.java)
        }

    private fun MockRequestHandleScope.handleHappyRoute(req: HttpRequestData): HttpResponseData =
        handleSystemAndDailyRoutes(req)
            ?: handleProgressAndSocialRoutes(req)
            ?: error("Unexpected path: ${req.url.encodedPath}")

    private fun MockRequestHandleScope.handleSystemAndDailyRoutes(req: HttpRequestData): HttpResponseData? =
        when (req.url.encodedPath) {
            "/health" -> jsonRespond(HealthResponseDto("ok", "arrowflow", 123L))
            "/ready" -> jsonRespond(ReadyResponseDto("ready", "up", "up"))
            "/v1/daily/today" -> {
                assertThat(req.headers[HttpHeaders.Authorization]).isEqualTo("Bearer bearer_valid_user_test_1")
                jsonRespond(DailyTodayResponseDto("2026-12-01", 42L, "MEDIUM", 1, 8, 14_400L, 1_796_083_200_000L))
            }
            "/v1/daily/submit" -> handleHappyDailySubmit(req)
            "/v1/leaderboard/daily" ->
                jsonRespond(
                    DailyLeaderboardResponseDto(
                        "2026-12-01",
                        "global",
                        listOf(LeaderboardEntryDto(1, "u1", "P1", 1, "IN", 1050, true)),
                        null,
                    ),
                )
            "/v1/leaderboard/alltime" -> jsonRespond(AllTimeLeaderboardResponseDto("global", emptyList(), null))
            "/v1/config" ->
                jsonRespond(ConfigResponseDto(1, false, FeatureFlagsDto(false, false, false, false)))
            else -> null
        }

    private fun MockRequestHandleScope.handleProgressAndSocialRoutes(req: HttpRequestData): HttpResponseData? =
        when (req.url.encodedPath) {
            "/v1/progress" ->
                jsonRespond(
                    ProgressGetResponseDto(
                        5,
                        mapOf(1 to 3),
                        InventoryDto(10, 3, 3, 3, 0, listOf("default")),
                        StreakDto(1, 1, "2026-12-01", 0),
                    ),
                )
            "/v1/progress/sync" ->
                jsonRespond(ProgressSyncResponseDto(6, mapOf(1 to 3), InventoryDto(10, 3, 3, 3, 0, listOf("default"))))
            "/v1/profile" ->
                if (req.method == HttpMethod.Delete) {
                    jsonRespond(DeleteProfileResponseDto(true))
                } else {
                    jsonRespond(ProfileUpdateResponseDto("u1", "Ace", 2, "IN", "AF_1234"))
                }
            "/v1/profile/report" -> jsonRespond(AcceptedResponseDto(true))
            "/v1/friends" ->
                if (req.method == HttpMethod.Get) {
                    jsonRespond(FriendsListResponseDto("AF_1234", "https://arrowflow.app/invite/AF_1234", emptyList()))
                } else {
                    jsonRespond(AddFriendResponseDto(true, FriendSummaryDto("u2", "Kai", 1, "IN", 900, 15)))
                }
            "/v1/friends/u2" -> jsonRespond(RemoveFriendResponseDto(true))
            "/v1/billing/verify" -> {
                assertThat(req.headers[ApiRequestExecutor.HEADER_PLAY_INTEGRITY]).isEqualTo("integrity_meets_device")
                jsonRespond(BillingVerifyResponseDto(true, "PURCHASED", listOf("remove_ads"), 0))
            }
            else -> null
        }

    private fun MockRequestHandleScope.handleHappyDailySubmit(req: HttpRequestData): HttpResponseData {
        assertThat(req.headers[ApiRequestExecutor.HEADER_PLAY_INTEGRITY]).isEqualTo("integrity_meets_device")
        val rawBody = (req.body as OutgoingContent.ByteArrayContent).bytes().decodeToString()
        val body = json.decodeFromString<DailySubmitRequestDto>(rawBody)
        assertThat(body.integrityToken).isEqualTo("integrity_meets_device")
        return jsonRespond(DailySubmitResponseDto(true, 1, 1050, 0, 8, 9_000L, 3, "abc", false))
    }

    private fun MockRequestHandleScope.handleErrorRoute(
        req: HttpRequestData,
        authProvider: FakeAuthTokenProvider,
        nextAttempt: () -> Int,
    ): HttpResponseData =
        when (req.url.encodedPath) {
            "/v1/daily/today" -> {
                if (nextAttempt() == 1) {
                    authProvider.token = "fresh_tok"
                    respond(
                        json.encodeToString(ErrorResponseDto(ErrorDetailDto("UNAUTHORIZED", "Expired"))),
                        HttpStatusCode.Unauthorized,
                        jsonHeaders,
                    )
                } else {
                    assertThat(req.headers[HttpHeaders.Authorization]).isEqualTo("Bearer fresh_tok")
                    jsonRespond(DailyTodayResponseDto("2026-12-01", 1L, "EASY", 1, 3, 5_000L, 100L))
                }
            }
            "/v1/daily/submit" ->
                respond(
                    json.encodeToString(
                        ErrorResponseDto(ErrorDetailDto("REPLAY_IMPLAUSIBLE_TIMING", "Too fast", "taps")),
                    ),
                    HttpStatusCode.UnprocessableEntity,
                    jsonHeaders,
                )
            "/v1/billing/verify" ->
                respond(
                    json.encodeToString(ErrorResponseDto(ErrorDetailDto("PURCHASE_TOKEN_CONFLICT", "Conflict"))),
                    HttpStatusCode.Conflict,
                    jsonHeaders,
                )
            "/v1/leaderboard/daily" ->
                respond(
                    json.encodeToString(
                        ErrorResponseDto(ErrorDetailDto("RATE_LIMITED", "Slow down", retryAfterSeconds = 30)),
                    ),
                    HttpStatusCode.TooManyRequests,
                    headersOf(
                        HttpHeaders.ContentType to listOf(ContentType.Application.Json.toString()),
                        HttpHeaders.RetryAfter to listOf("30"),
                    ),
                )
            "/v1/config" ->
                respond(
                    json.encodeToString(ErrorResponseDto(ErrorDetailDto("FEATURE_DISABLED", "Disabled"))),
                    HttpStatusCode.ServiceUnavailable,
                    jsonHeaders,
                )
            else -> throw IOException("offline")
        }

    private inline fun <reified T> MockRequestHandleScope.jsonRespond(payload: T): HttpResponseData =
        respond(json.encodeToString(payload), HttpStatusCode.OK, jsonHeaders)
}
