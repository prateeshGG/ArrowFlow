package com.arrowflow.server.security

import com.arrowflow.core.common.time.TimeProvider
import java.util.ArrayDeque
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.ceil

public data class RateLimitConfig(
    public val perUserPerMinute: Int = DEFAULT_PER_USER,
    public val submitPerUserPerMinute: Int = DEFAULT_SUBMIT_PER_USER,
    public val perIpPerMinute: Int = DEFAULT_PER_IP,
    public val windowMs: Long = DEFAULT_WINDOW_MS,
) {
    public companion object {
        public const val DEFAULT_PER_USER: Int = 60
        public const val DEFAULT_SUBMIT_PER_USER: Int = 10
        public const val DEFAULT_PER_IP: Int = 120
        public const val DEFAULT_WINDOW_MS: Long = 60_000L
    }
}

public data class RateLimitDecision(
    public val allowed: Boolean,
    public val retryAfterSeconds: Int,
)

/**
 * Thread-safe sliding-window rate limiter keyed by user ID and client IP using [TimeProvider].
 */
public class RateLimiter(
    private val timeProvider: TimeProvider,
    private val config: RateLimitConfig = RateLimitConfig(),
) {
    private val buckets = ConcurrentHashMap<String, ArrayDeque<Long>>()
    private val checkCounter = AtomicInteger(0)
    private val pruning = AtomicBoolean(false)

    internal fun bucketCount(): Int = buckets.size

    public fun checkIp(ip: String): RateLimitDecision = checkBucket("ip:$ip", config.perIpPerMinute)

    public fun checkUser(
        userId: String,
        isSubmitOrBilling: Boolean = false,
    ): RateLimitDecision {
        val generalDecision = checkBucket("user:$userId", config.perUserPerMinute)
        if (!generalDecision.allowed) {
            return generalDecision
        }
        return if (isSubmitOrBilling) {
            checkBucket("submit:$userId", config.submitPerUserPerMinute)
        } else {
            generalDecision
        }
    }

    private fun checkBucket(
        key: String,
        limit: Int,
    ): RateLimitDecision {
        if (limit <= 0) {
            return RateLimitDecision(allowed = true, retryAfterSeconds = 0)
        }
        val now = timeProvider.elapsedRealtimeMs()
        val cutoff = now - config.windowMs
        if (checkCounter.incrementAndGet() % PRUNE_EVERY_OPS == 0 && pruning.compareAndSet(false, true)) {
            try {
                pruneExpired(cutoff)
            } finally {
                pruning.set(false)
            }
        }
        val deque = buckets.computeIfAbsent(key) { ArrayDeque() }
        synchronized(deque) {
            while (deque.isNotEmpty() && deque.peekFirst() <= cutoff) {
                deque.removeFirst()
            }
            if (deque.size >= limit) {
                val oldest = deque.peekFirst() ?: now
                val waitMs = (oldest + config.windowMs - now).coerceAtLeast(MIN_WAIT_MS)
                val retrySec = ceil(waitMs / MILLIS_PER_SECOND).toInt().coerceAtLeast(1)
                return RateLimitDecision(allowed = false, retryAfterSeconds = retrySec)
            }
            deque.addLast(now)
            return RateLimitDecision(allowed = true, retryAfterSeconds = 0)
        }
    }

    private fun pruneExpired(cutoff: Long) {
        for (key in buckets.keys) {
            buckets.computeIfPresent(key) { _, deque ->
                synchronized(deque) {
                    while (deque.isNotEmpty() && deque.peekFirst() <= cutoff) {
                        deque.removeFirst()
                    }
                    if (deque.isEmpty()) null else deque
                }
            }
        }
    }

    private companion object {
        private const val MIN_WAIT_MS: Long = 1_000L
        private const val MILLIS_PER_SECOND: Double = 1_000.0
        private const val PRUNE_EVERY_OPS: Int = 4_096
    }
}
