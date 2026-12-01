package com.arrowflow.core.common.time

/**
 * Deterministic fake [TimeProvider] shared across unit tests via `testFixtures(projects.core.common)`.
 */
public class FakeTimeProvider(
    initialEpochMs: Long = DEFAULT_INITIAL_EPOCH_MS,
    initialElapsedMs: Long = 0L,
) : TimeProvider {
    private var epochMs: Long = initialEpochMs
    private var elapsedMs: Long = initialElapsedMs

    override fun nowEpochMs(): Long = epochMs

    override fun elapsedRealtimeMs(): Long = elapsedMs

    public fun advanceBy(deltaMs: Long) {
        require(deltaMs >= 0L) { "deltaMs must be non-negative, was $deltaMs" }
        epochMs += deltaMs
        elapsedMs += deltaMs
    }

    public fun setEpochMs(newEpochMs: Long) {
        epochMs = newEpochMs
    }

    public fun setElapsedRealtimeMs(newElapsedMs: Long) {
        elapsedMs = newElapsedMs
    }

    public companion object {
        public const val DEFAULT_INITIAL_EPOCH_MS: Long = 1_767_225_600_000L // 2026-01-01T00:00:00Z
    }
}
