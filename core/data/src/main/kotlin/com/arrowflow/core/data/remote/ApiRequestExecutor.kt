package com.arrowflow.core.data.remote

import com.arrowflow.core.common.result.AppError
import com.arrowflow.core.common.result.AppResult
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.header
import io.ktor.client.request.request
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import java.io.IOException

public class ApiHttpException(
    public val statusCode: Int,
    public val errorCode: String,
    override val message: String,
    public val field: String? = null,
    public val retryAfterSeconds: Long? = null,
) : RuntimeException("$errorCode ($statusCode): $message")

internal class ApiRequestExecutor(
    private val httpClient: HttpClient,
    private val baseUrl: String,
    private val json: Json,
) {
    @Suppress("TooGenericExceptionCaught")
    suspend inline fun <reified T> execute(
        method: HttpMethod,
        path: String,
        bearerToken: String? = null,
        integrityToken: String? = null,
        crossinline builder: HttpRequestBuilder.() -> Unit = {},
    ): AppResult<T> =
        try {
            val normalizedBase = baseUrl.trimEnd('/')
            val response =
                httpClient.request("$normalizedBase$path") {
                    this.method = method
                    contentType(ContentType.Application.Json)
                    if (!bearerToken.isNullOrBlank()) {
                        header(HttpHeaders.Authorization, "Bearer $bearerToken")
                    }
                    if (!integrityToken.isNullOrBlank()) {
                        header(HEADER_PLAY_INTEGRITY, integrityToken)
                    }
                    builder()
                }
            if (response.status.isSuccess()) {
                AppResult.Success(response.body<T>())
            } else {
                mapErrorResponse(response)
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (timeout: HttpRequestTimeoutException) {
            AppResult.Error(AppError.Network(timeout.message ?: "Request timed out"), timeout)
        } catch (io: IOException) {
            AppResult.Error(AppError.Network(io.message ?: "Network I/O error"), io)
        } catch (throwable: Throwable) {
            AppResult.Error(AppError.Unknown(throwable.message ?: "Unexpected client error"), throwable)
        }

    private suspend fun mapErrorResponse(response: HttpResponse): AppResult.Error {
        val rawBody = runCatching { response.bodyAsText() }.getOrDefault("")
        val parsed =
            runCatching {
                json.decodeFromString<ErrorResponseDto>(rawBody).error
            }.getOrNull()
        val status = response.status
        val errorCode = parsed?.code ?: "HTTP_${status.value}"
        val detailMessage = parsed?.message ?: rawBody.ifBlank { status.description }
        val formattedMessage = "$errorCode: $detailMessage"
        val retryAfterHeader = response.headers[HttpHeaders.RetryAfter]?.toLongOrNull()
        val retryAfterSeconds = parsed?.retryAfterSeconds?.toLong() ?: retryAfterHeader
        val cause =
            ApiHttpException(
                statusCode = status.value,
                errorCode = errorCode,
                message = detailMessage,
                field = parsed?.field,
                retryAfterSeconds = retryAfterSeconds,
            )
        val appError = toAppError(status, errorCode, formattedMessage, parsed?.field, retryAfterSeconds)
        return AppResult.Error(appError, cause)
    }

    private fun toAppError(
        status: HttpStatusCode,
        errorCode: String,
        formattedMessage: String,
        field: String?,
        retryAfterSeconds: Long?,
    ): AppError =
        when (status.value) {
            HttpStatusCode.Unauthorized.value -> AppError.Unauthorized(formattedMessage)
            HttpStatusCode.Forbidden.value ->
                when (errorCode) {
                    CODE_INTEGRITY_FAILED -> AppError.IntegrityFailed(formattedMessage)
                    CODE_BILLING_FAILED ->
                        AppError.Billing(responseCode = status.value, message = formattedMessage)
                    else -> AppError.Server(statusCode = status.value, message = formattedMessage)
                }
            HttpStatusCode.NotFound.value -> AppError.NotFound(formattedMessage)
            HttpStatusCode.Conflict.value ->
                if (errorCode == CODE_PURCHASE_TOKEN_CONFLICT) {
                    AppError.Billing(responseCode = status.value, message = formattedMessage)
                } else {
                    AppError.Validation(field = field ?: errorCode, message = formattedMessage)
                }
            HttpStatusCode.BadRequest.value, HttpStatusCode.UnprocessableEntity.value ->
                AppError.Validation(field = field ?: errorCode, message = formattedMessage)
            HttpStatusCode.TooManyRequests.value ->
                AppError.RateLimited(retryAfterSeconds = retryAfterSeconds, message = formattedMessage)
            else -> AppError.Server(statusCode = status.value, message = formattedMessage)
        }

    companion object {
        const val HEADER_PLAY_INTEGRITY: String = "X-Play-Integrity-Token"
        const val CODE_INTEGRITY_FAILED: String = "INTEGRITY_FAILED"
        const val CODE_BILLING_FAILED: String = "BILLING_VERIFICATION_FAILED"
        const val CODE_PURCHASE_TOKEN_CONFLICT: String = "PURCHASE_TOKEN_CONFLICT"
        const val CODE_SUBMISSION_WINDOW_EXPIRED: String = "SUBMISSION_WINDOW_EXPIRED"
        const val CODE_FEATURE_DISABLED: String = "FEATURE_DISABLED"
        const val REPLAY_ERROR_PREFIX: String = "REPLAY_"
    }
}
