package com.arrowflow.core.common.time

import com.arrowflow.core.common.coroutines.TestDispatcherProvider
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

class SystemTimeProviderTest {
    @Test
    fun `system time provider returns positive epoch and non-decreasing monotonic elapsed ms`() {
        val provider = SystemTimeProvider()
        val epoch = provider.nowEpochMs()
        val t1 = provider.elapsedRealtimeMs()
        val t2 = provider.elapsedRealtimeMs()

        assertThat(epoch).isGreaterThan(1_700_000_000_000L)
        assertThat(t2).isAtLeast(t1)
    }

    @Test
    fun `fake time provider and test dispatcher provider work deterministically`() =
        runTest {
            val clock = FakeTimeProvider(initialEpochMs = 1_000L, initialElapsedMs = 500L)
            clock.advanceBy(90_000L)
            assertThat(clock.nowEpochMs()).isEqualTo(91_000L)
            assertThat(clock.elapsedRealtimeMs()).isEqualTo(90_500L)

            val dispatchers = TestDispatcherProvider(StandardTestDispatcherHolder.create(testScheduler))
            assertThat(dispatchers.main).isSameInstanceAs(dispatchers.io)
            assertThat(dispatchers.io).isSameInstanceAs(dispatchers.default)
        }

    private object StandardTestDispatcherHolder {
        fun create(scheduler: kotlinx.coroutines.test.TestCoroutineScheduler) =
            kotlinx.coroutines.test.StandardTestDispatcher(scheduler)
    }
}
