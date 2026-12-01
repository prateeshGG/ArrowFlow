package com.arrowflow.core.common.result

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.CancellationException
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class AppResultTest {
    @Test
    fun `map and flatMap transform success values and preserve errors`() {
        val success: AppResult<Int> = AppResult.Success(10)
        val mapped =
            success
                .map { it * 2 }
                .flatMap { AppResult.Success("score=$it") }

        assertThat(mapped).isEqualTo(AppResult.Success("score=20"))
        assertThat(mapped.getOrNull()).isEqualTo("score=20")

        val failure: AppResult<Int> = AppResult.Error(AppError.Network("offline"))
        val mappedFailure =
            failure
                .map { it * 2 }
                .flatMap { AppResult.Success("unreachable") }

        assertThat(mappedFailure).isEqualTo(failure)
        assertThat(mappedFailure.getOrNull()).isNull()
    }

    @Test
    fun `onSuccess, onError, and fold dispatch only matching branch`() {
        var successSeen = 0
        var errorSeen: AppError? = null

        val ok =
            AppResult
                .Success(42)
                .onSuccess { successSeen = it }
                .onError { err, _ -> errorSeen = err }
                .fold(onSuccess = { "ok:$it" }, onError = { err, _ -> err.message })

        assertThat(successSeen).isEqualTo(42)
        assertThat(errorSeen).isNull()
        assertThat(ok).isEqualTo("ok:42")

        val expectedError = AppError.RateLimited(retryAfterSeconds = 30, message = "slow down")
        val fail =
            AppResult
                .Error(expectedError)
                .onSuccess { successSeen = -1 }
                .onError { err, _ -> errorSeen = err }
                .fold(onSuccess = { "unreachable" }, onError = { err, _ -> err.message })

        assertThat(successSeen).isEqualTo(42)
        assertThat(errorSeen).isEqualTo(expectedError)
        assertThat(fail).isEqualTo("slow down")
    }

    @Test
    fun `runCatchingApp wraps normal exceptions as Error`() {
        val outcome =
            runCatchingApp(
                errorMapper = { AppError.Validation(field = "seed", message = it.message ?: "bad") },
            ) {
                throw IllegalArgumentException("invalid seed")
            }

        assertThat(outcome).isInstanceOf(AppResult.Error::class.java)
        val err = outcome as AppResult.Error
        assertThat(err.error).isEqualTo(AppError.Validation(field = "seed", message = "invalid seed"))
        assertThat(err.cause).isInstanceOf(IllegalArgumentException::class.java)
    }

    @Test
    fun `runCatchingApp rethrows CancellationException`() {
        assertThrows<CancellationException> {
            runCatchingApp {
                throw CancellationException("coroutine cancelled")
            }
        }
    }
}
