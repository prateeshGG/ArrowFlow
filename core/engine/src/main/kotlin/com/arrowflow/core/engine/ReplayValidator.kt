package com.arrowflow.core.engine

import java.security.MessageDigest

/**
 * Deterministic replay verifier and tap-timing plausibility checker.
 */
public object ReplayValidator {
    /** Default minimum plausible interval in milliseconds between consecutive player taps. */
    public const val DEFAULT_MIN_TAP_INTERVAL_MS: Long = 120L

    private const val HASH_VERSION: String = "v1"
    private const val HEX_CHARS: String = "0123456789abcdef"
    private const val HIGH_NIBBLE_SHIFT: Int = 4
    private const val NIBBLE_MASK: Int = 0x0F
    private const val BYTE_MASK: Int = 0xFF

    /**
     * Replays [events] from the initial state of [level] and computes a deterministic [ReplayResult].
     *
     * Enforces valid [level] invariants, non-negative timestamps, and non-decreasing timestamp
     * order. Once a terminal state (`won` or `lost`) is reached, `elapsedMs` freezes at that
     * terminal tap's timestamp (or remains `0L` when [events] is empty).
     */
    public fun replay(
        level: Level,
        events: List<TapEvent>,
    ): ReplayResult {
        LevelValidator.requireValid(level)
        val state = GameState(level)
        var prevTMs = 0L
        var elapsedMs = 0L

        for (event in events) {
            require(event.tMs >= 0L) { "TapEvent timestamp must be >= 0, was ${event.tMs}" }
            require(event.tMs >= prevTMs) {
                "TapEvent timestamps must be non-decreasing: ${event.tMs} < $prevTMs"
            }
            prevTMs = event.tMs
            val wasTerminal = state.isWon() || state.isLost()
            state.tap(event.arrowId)
            if (!wasTerminal) {
                elapsedMs = event.tMs
            }
        }

        val won = state.isWon()
        val lost = state.isLost()
        val stars = state.stars()
        val hash =
            computeReplayHash(
                level = level,
                won = won,
                lost = lost,
                moves = state.moves,
                mistakes = state.mistakes,
                stars = stars,
                elapsedMs = elapsedMs,
                events = events,
            )

        return ReplayResult(
            won = won,
            lost = lost,
            moves = state.moves,
            mistakes = state.mistakes,
            stars = stars,
            elapsedMs = elapsedMs,
            replayHash = hash,
        )
    }

    /**
     * Checks whether [events] has non-negative timestamps and every consecutive pair of taps
     * is separated by at least [minIntervalMs] milliseconds.
     */
    public fun hasPlausibleTiming(
        events: List<TapEvent>,
        minIntervalMs: Long = DEFAULT_MIN_TAP_INTERVAL_MS,
    ): Boolean {
        require(minIntervalMs >= 0L) { "minIntervalMs must be >= 0, was $minIntervalMs" }
        if (events.isEmpty()) {
            return true
        }
        if (events.first().tMs < 0L) {
            return false
        }
        for (i in 1 until events.size) {
            if (events[i].tMs - events[i - 1].tMs < minIntervalMs) {
                return false
            }
        }
        return true
    }

    private fun computeReplayHash(
        level: Level,
        won: Boolean,
        lost: Boolean,
        moves: Int,
        mistakes: Int,
        stars: Int,
        elapsedMs: Long,
        events: List<TapEvent>,
    ): String {
        val tapsSummary = events.joinToString(separator = ",") { "${it.tMs}:${it.arrowId}" }
        val payload =
            "$HASH_VERSION|${level.id}|${level.seed}|${level.width}x${level.height}|" +
                "won=$won|lost=$lost|moves=$moves|mistakes=$mistakes|" +
                "stars=$stars|elapsed=$elapsedMs|taps=$tapsSummary"
        val digest = MessageDigest.getInstance("SHA-256").digest(payload.toByteArray(Charsets.UTF_8))
        return toLowerHex(digest)
    }

    private fun toLowerHex(bytes: ByteArray): String {
        val chars = CharArray(bytes.size * 2)
        bytes.forEachIndexed { idx, byte ->
            val value = byte.toInt() and BYTE_MASK
            chars[idx * 2] = HEX_CHARS[value ushr HIGH_NIBBLE_SHIFT]
            chars[idx * 2 + 1] = HEX_CHARS[value and NIBBLE_MASK]
        }
        return String(chars)
    }
}
