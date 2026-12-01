package com.arrowflow.core.data.remote

import com.arrowflow.core.common.coroutines.DispatcherProvider
import com.arrowflow.core.common.result.AppError
import com.arrowflow.core.common.result.AppResult
import com.arrowflow.core.data.security.AuthTokenProvider
import com.arrowflow.core.data.security.IntegrityTokenProvider
import io.ktor.client.HttpClient
import io.ktor.client.request.parameter
import io.ktor.client.request.setBody
import io.ktor.http.HttpMethod
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

public class ArrowFlowApiClient(
    httpClient: HttpClient,
    baseUrl: String,
    private val authTokenProvider: AuthTokenProvider,
    private val integrityTokenProvider: IntegrityTokenProvider,
    private val dispatchers: DispatcherProvider,
    json: Json = DEFAULT_JSON,
) {
    private val executor = ApiRequestExecutor(httpClient = httpClient, baseUrl = baseUrl, json = json)

    public suspend fun health(): AppResult<HealthResponseDto> =
        withContext(dispatchers.io) {
            executor.execute(method = HttpMethod.Get, path = "/health")
        }

    public suspend fun ready(): AppResult<ReadyResponseDto> =
        withContext(dispatchers.io) {
            executor.execute(method = HttpMethod.Get, path = "/ready")
        }

    public suspend fun getDailyToday(): AppResult<DailyTodayResponseDto> =
        withAuth { token ->
            executor.execute(method = HttpMethod.Get, path = "/v1/daily/today", bearerToken = token)
        }

    public suspend fun submitDaily(request: DailySubmitRequestDto): AppResult<DailySubmitResponseDto> =
        withAuth { token ->
            val integrity =
                request.integrityToken ?: integrityTokenProvider.requestIntegrityToken("daily:${request.dateUtc}")
            val bodyWithIntegrity =
                if (request.integrityToken != null) request else request.copy(integrityToken = integrity)
            executor.execute(
                method = HttpMethod.Post,
                path = "/v1/daily/submit",
                bearerToken = token,
                integrityToken = integrity,
            ) {
                setBody(bodyWithIntegrity)
            }
        }

    public suspend fun getDailyLeaderboard(
        date: String? = null,
        scope: String = "global",
        limit: Int = DEFAULT_LEADERBOARD_LIMIT,
        around: String? = "me",
    ): AppResult<DailyLeaderboardResponseDto> =
        withAuth { token ->
            executor.execute(method = HttpMethod.Get, path = "/v1/leaderboard/daily", bearerToken = token) {
                if (!date.isNullOrBlank()) parameter("date", date)
                parameter("scope", scope)
                parameter("limit", limit)
                if (!around.isNullOrBlank()) parameter("around", around)
            }
        }

    public suspend fun getAllTimeLeaderboard(
        scope: String = "global",
        limit: Int = DEFAULT_LEADERBOARD_LIMIT,
        around: String? = "me",
    ): AppResult<AllTimeLeaderboardResponseDto> =
        withAuth { token ->
            executor.execute(method = HttpMethod.Get, path = "/v1/leaderboard/alltime", bearerToken = token) {
                parameter("scope", scope)
                parameter("limit", limit)
                if (!around.isNullOrBlank()) parameter("around", around)
            }
        }

    public suspend fun getProgress(): AppResult<ProgressGetResponseDto> =
        withAuth { token ->
            executor.execute(method = HttpMethod.Get, path = "/v1/progress", bearerToken = token)
        }

    public suspend fun syncProgress(request: ProgressSyncRequestDto): AppResult<ProgressSyncResponseDto> =
        withAuth { token ->
            executor.execute(method = HttpMethod.Post, path = "/v1/progress/sync", bearerToken = token) {
                setBody(request)
            }
        }

    public suspend fun updateProfile(request: ProfileUpdateRequestDto): AppResult<ProfileUpdateResponseDto> =
        withAuth { token ->
            executor.execute(method = HttpMethod.Post, path = "/v1/profile", bearerToken = token) {
                setBody(request)
            }
        }

    public suspend fun deleteProfile(): AppResult<DeleteProfileResponseDto> =
        withAuth { token ->
            executor.execute(method = HttpMethod.Delete, path = "/v1/profile", bearerToken = token)
        }

    public suspend fun reportProfile(request: ReportProfileRequestDto): AppResult<AcceptedResponseDto> =
        withAuth { token ->
            executor.execute(method = HttpMethod.Post, path = "/v1/profile/report", bearerToken = token) {
                setBody(request)
            }
        }

    public suspend fun getFriends(): AppResult<FriendsListResponseDto> =
        withAuth { token ->
            executor.execute(method = HttpMethod.Get, path = "/v1/friends", bearerToken = token)
        }

    public suspend fun addFriend(request: AddFriendRequestDto): AppResult<AddFriendResponseDto> =
        withAuth { token ->
            executor.execute(method = HttpMethod.Post, path = "/v1/friends", bearerToken = token) {
                setBody(request)
            }
        }

    public suspend fun removeFriend(friendId: String): AppResult<RemoveFriendResponseDto> =
        withAuth { token ->
            executor.execute(method = HttpMethod.Delete, path = "/v1/friends/$friendId", bearerToken = token)
        }

    public suspend fun verifyBilling(request: BillingVerifyRequestDto): AppResult<BillingVerifyResponseDto> =
        withAuth { token ->
            val integrity =
                request.integrityToken
                    ?: integrityTokenProvider.requestIntegrityToken(
                        "billing:${request.productId}:${request.purchaseToken}",
                    )
            val bodyWithIntegrity =
                if (request.integrityToken != null) request else request.copy(integrityToken = integrity)
            executor.execute(
                method = HttpMethod.Post,
                path = "/v1/billing/verify",
                bearerToken = token,
                integrityToken = integrity,
            ) {
                setBody(bodyWithIntegrity)
            }
        }

    public suspend fun getConfig(): AppResult<ConfigResponseDto> =
        withContext(dispatchers.io) {
            executor.execute(method = HttpMethod.Get, path = "/v1/config")
        }

    private suspend inline fun <T> withAuth(crossinline call: suspend (String) -> AppResult<T>): AppResult<T> =
        withContext(dispatchers.io) {
            val initialToken =
                authTokenProvider.getIdToken(forceRefresh = false)
                    ?: return@withContext AppResult.Error(AppError.Unauthorized("Missing authentication token"))
            val firstResult = call(initialToken)
            if (firstResult is AppResult.Error && firstResult.error is AppError.Unauthorized) {
                val refreshed = authTokenProvider.getIdToken(forceRefresh = true)
                if (!refreshed.isNullOrBlank()) {
                    call(refreshed)
                } else {
                    firstResult
                }
            } else {
                firstResult
            }
        }

    public companion object {
        public const val DEFAULT_BASE_URL: String = "https://api.arrowflow.example"
        public const val DEFAULT_LEADERBOARD_LIMIT: Int = 50
        public val DEFAULT_JSON: Json =
            Json {
                encodeDefaults = true
                ignoreUnknownKeys = true
                explicitNulls = false
            }
    }
}
