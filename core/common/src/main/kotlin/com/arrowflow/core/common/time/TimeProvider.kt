package com.arrowflow.core.common.time

import javax.inject.Inject

/**
 * Abstraction over system clocks so cooldown policies and game timers remain deterministic in tests.
 */
public interface TimeProvider {
    /** Current wall-clock epoch time in milliseconds. */
    public fun nowEpochMs(): Long

    /** Monotonic elapsed time in milliseconds for cooldown and duration checks. */
    public fun elapsedRealtimeMs(): Long
}

/**
 * Pure-JVM [TimeProvider] backed by [System.currentTimeMillis] and [System.nanoTime].
 */
public class SystemTimeProvider
    @Inject
    constructor() : TimeProvider {
        override fun nowEpochMs(): Long = System.currentTimeMillis()

        override fun elapsedRealtimeMs(): Long = System.nanoTime() / NANOS_PER_MILLI

        private companion object {
            private const val NANOS_PER_MILLI: Long = 1_000_000L
        }
    }
