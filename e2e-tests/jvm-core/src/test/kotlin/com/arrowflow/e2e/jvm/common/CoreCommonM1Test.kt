package com.arrowflow.e2e.jvm.common

import com.arrowflow.core.common.coroutines.DefaultDispatcherProvider
import com.arrowflow.core.common.coroutines.TestDispatcherProvider
import com.arrowflow.core.common.deeplink.DeepLinkParser
import com.arrowflow.core.common.deeplink.DeepLinkRoute
import com.arrowflow.core.common.moderation.DefaultProfanityFilter
import com.arrowflow.core.common.moderation.DisplayNameError
import com.arrowflow.core.common.moderation.DisplayNameValidation
import com.arrowflow.core.common.result.AppError
import com.arrowflow.core.common.result.AppResult
import com.arrowflow.core.common.result.fold
import com.arrowflow.core.common.result.getOrNull
import com.arrowflow.core.common.result.map
import com.arrowflow.core.common.result.runCatchingApp
import com.arrowflow.core.common.time.FakeTimeProvider
import com.arrowflow.core.common.time.SystemTimeProvider
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class CoreCommonM1Test {
    @Test
    fun `TimeProvider and DispatcherProvider contracts behave deterministically`() {
        val systemTime = SystemTimeProvider()
        assertThat(systemTime.nowEpochMs()).isGreaterThan(0L)
        assertThat(systemTime.elapsedRealtimeMs()).isAtLeast(0L)

        val fakeTime = FakeTimeProvider(initialEpochMs = INITIAL_EPOCH_MS, initialElapsedMs = 0L)
        fakeTime.advanceBy(ADVANCE_MS)
        assertThat(fakeTime.nowEpochMs()).isEqualTo(INITIAL_EPOCH_MS + ADVANCE_MS)
        assertThat(fakeTime.elapsedRealtimeMs()).isEqualTo(ADVANCE_MS)
        assertThrows<IllegalArgumentException> { fakeTime.advanceBy(-1L) }

        val defaultDispatchers = DefaultDispatcherProvider()
        assertThat(defaultDispatchers.io).isEqualTo(Dispatchers.IO)
        assertThat(defaultDispatchers.default).isEqualTo(Dispatchers.Default)

        val testDispatcher = StandardTestDispatcher()
        val testDispatchers = TestDispatcherProvider(testDispatcher)
        assertThat(testDispatchers.main).isSameInstanceAs(testDispatcher)
        assertThat(testDispatchers.io).isSameInstanceAs(testDispatcher)
        assertThat(testDispatchers.default).isSameInstanceAs(testDispatcher)
    }

    @Test
    fun `AppResult transformations and CancellationException propagation`() {
        val success: AppResult<Int> = AppResult.Success(10)
        val mapped = success.map { it * 2 }
        assertThat(mapped.getOrNull()).isEqualTo(TWENTY)

        val err = runCatchingApp { throw IllegalStateException("boom") }
        assertThat(err).isInstanceOf(AppResult.Error::class.java)
        val folded =
            err.fold(
                onSuccess = { "ok" },
                onError = { e, _ -> (e as AppError.Unknown).message },
            )
        assertThat(folded).isEqualTo("boom")

        assertThrows<CancellationException> {
            runCatchingApp { throw CancellationException("cancelled") }
        }
    }

    @Test
    fun `ProfanityFilter blocks EN HI homoglyphs leetspeak and preserves valid Devanagari`() {
        val filter = DefaultProfanityFilter()
        assertThat(filter.validateDisplayName("ArrowAce"))
            .isEqualTo(DisplayNameValidation.Valid("ArrowAce"))
        assertThat(filter.validateDisplayName("आरव 12"))
            .isEqualTo(DisplayNameValidation.Valid("आरव 12"))

        assertThat(filter.validateDisplayName("  "))
            .isEqualTo(DisplayNameValidation.Invalid(DisplayNameError.EMPTY))
        assertThat(filter.validateDisplayName("A"))
            .isEqualTo(DisplayNameValidation.Invalid(DisplayNameError.TOO_SHORT))
        assertThat(filter.validateDisplayName("A".repeat(OVER_MAX_NAME_LEN)))
            .isEqualTo(DisplayNameValidation.Invalid(DisplayNameError.TOO_LONG))

        assertThat(filter.containsProfanity("f\u200Bu\u200Bc\u200Bk")).isTrue()
        assertThat(filter.containsProfanity("f\u0443ck")).isTrue()
        assertThat(filter.containsProfanity("5h!7")).isTrue()
        assertThat(filter.containsProfanity("chutiya")).isTrue()
        assertThat(filter.validateDisplayName("chutiya"))
            .isEqualTo(DisplayNameValidation.Invalid(DisplayNameError.PROFANE))
        assertThat(filter.sanitize("hello fuck world")).doesNotContain("fuck")
    }

    @Test
    fun `DeepLinkParser parses valid schemes and rejects malformed inputs`() {
        assertThat(DeepLinkParser.parse("arrowflow://daily?date=2026-12-01"))
            .isEqualTo(DeepLinkRoute.DailyChallenge(dateUtc = "2026-12-01"))
        assertThat(DeepLinkParser.parse("https://arrowflow.app/invite/ABC_123"))
            .isEqualTo(DeepLinkRoute.FriendInvite(inviteCode = "ABC_123"))
        assertThat(DeepLinkParser.parse("arrowflow://level?id=42"))
            .isEqualTo(DeepLinkRoute.CampaignLevel(levelIndex = FORTY_TWO))

        assertThat(DeepLinkParser.parse(null)).isNull()
        assertThat(DeepLinkParser.parse("")).isNull()
        assertThat(DeepLinkParser.parse("arrowflow://invite?code=")).isNull()
        assertThat(DeepLinkParser.parse("arrowflow://level?id=0")).isNull()
        assertThat(DeepLinkParser.parse("https://user:pass@arrowflow.app/daily")).isNull()
        assertThat(DeepLinkParser.parse("arrowflow://daily/2026-12-01?date=2026-12-02")).isNull()
    }

    private companion object {
        private const val INITIAL_EPOCH_MS = 1_700_000_000_000L
        private const val ADVANCE_MS = 5_000L
        private const val TWENTY = 20
        private const val OVER_MAX_NAME_LEN = 25
        private const val FORTY_TWO = 42
    }
}
