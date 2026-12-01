package com.arrowflow.core.common.result

import kotlinx.coroutines.CancellationException

/**
 * Typed domain errors surfaced across repositories, networking, billing, and validation layers.
 */
public sealed interface AppError {
    public val message: String

    public data class Network(
        override val message: String,
    ) : AppError

    public data class Server(
        public val statusCode: Int,
        override val message: String,
    ) : AppError

    public data class Unauthorized(
        override val message: String,
    ) : AppError

    public data class IntegrityFailed(
        override val message: String,
    ) : AppError

    public data class RateLimited(
        public val retryAfterSeconds: Long? = null,
        override val message: String,
    ) : AppError

    public data class Validation(
        public val field: String? = null,
        override val message: String,
    ) : AppError

    public data class NotFound(
        override val message: String,
    ) : AppError

    public data class Billing(
        public val responseCode: Int? = null,
        override val message: String,
    ) : AppError

    public data class Unknown(
        override val message: String,
    ) : AppError
}

/**
 * Explicit outcome wrapper for fallible operations without relying on uncaught exceptions.
 */
public sealed interface AppResult<out T> {
    public data class Success<out T>(
        public val value: T,
    ) : AppResult<T>

    public data class Error(
        public val error: AppError,
        public val cause: Throwable? = null,
    ) : AppResult<Nothing>
}

public inline fun <T, R> AppResult<T>.map(transform: (T) -> R): AppResult<R> =
    when (this) {
        is AppResult.Success -> AppResult.Success(transform(value))
        is AppResult.Error -> this
    }

public inline fun <T, R> AppResult<T>.flatMap(transform: (T) -> AppResult<R>): AppResult<R> =
    when (this) {
        is AppResult.Success -> transform(value)
        is AppResult.Error -> this
    }

public inline fun <T> AppResult<T>.onSuccess(action: (T) -> Unit): AppResult<T> {
    if (this is AppResult.Success) {
        action(value)
    }
    return this
}

public inline fun <T> AppResult<T>.onError(action: (AppError, Throwable?) -> Unit): AppResult<T> {
    if (this is AppResult.Error) {
        action(error, cause)
    }
    return this
}

public fun <T> AppResult<T>.getOrNull(): T? =
    when (this) {
        is AppResult.Success -> value
        is AppResult.Error -> null
    }

public inline fun <T, R> AppResult<T>.fold(
    onSuccess: (T) -> R,
    onError: (AppError, Throwable?) -> R,
): R =
    when (this) {
        is AppResult.Success -> onSuccess(value)
        is AppResult.Error -> onError(error, cause)
    }

/**
 * Executes [block] and wraps thrown exceptions as [AppResult.Error], always rethrowing
 * [CancellationException] so structured coroutine cancellation is never swallowed.
 */
@Suppress("TooGenericExceptionCaught")
public inline fun <T> runCatchingApp(
    errorMapper: (Throwable) -> AppError = { AppError.Unknown(it.message ?: "Unexpected error") },
    block: () -> T,
): AppResult<T> =
    try {
        AppResult.Success(block())
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (throwable: Throwable) {
        AppResult.Error(errorMapper(throwable), throwable)
    }
