package com.arrowflow.core.engine

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class ReplayAndJsonTest {
    @Test
    fun `replay produces identical deterministic hash and freezes elapsedMs at terminal win`() {
        val level = sampleLevel()
        val events =
            listOf(
                TapEvent(tMs = FIRST_TAP_MS, arrowId = 0),
                TapEvent(tMs = SECOND_TAP_MS, arrowId = 1),
                TapEvent(tMs = THIRD_TAP_MS, arrowId = 0),
                TapEvent(tMs = TRAILING_TAP_MS, arrowId = 99),
            )

        val r1 = ReplayValidator.replay(level, events)
        val r2 = ReplayValidator.replay(level, events)

        assertThat(r1).isEqualTo(r2)
        assertThat(r1.won).isTrue()
        assertThat(r1.lost).isFalse()
        assertThat(r1.moves).isEqualTo(2)
        assertThat(r1.mistakes).isEqualTo(1)
        assertThat(r1.stars).isEqualTo(GameState.STARS_ONE_MISTAKE)
        assertThat(r1.elapsedMs).isEqualTo(THIRD_TAP_MS)
        assertThat(r1.replayHash).hasLength(SHA256_HEX_LEN)

        val altEvents =
            listOf(
                TapEvent(tMs = FIRST_TAP_MS, arrowId = 1),
                TapEvent(tMs = SECOND_TAP_MS, arrowId = 0),
            )
        val r3 = ReplayValidator.replay(level, altEvents)
        assertThat(r3.stars).isEqualTo(GameState.STARS_PERFECT)
        assertThat(r3.replayHash).isNotEqualTo(r1.replayHash)
    }

    @Test
    fun `replay handles empty events, loss freezing, and invalid timestamps`() {
        val level = sampleLevel()
        val empty = ReplayValidator.replay(level, emptyList())
        assertThat(empty.won).isFalse()
        assertThat(empty.lost).isFalse()
        assertThat(empty.elapsedMs).isEqualTo(0L)
        assertThat(empty.stars).isEqualTo(0)

        val loseEvents =
            listOf(
                TapEvent(tMs = FIRST_TAP_MS, arrowId = 0),
                TapEvent(tMs = SECOND_TAP_MS, arrowId = 0),
                TapEvent(tMs = THIRD_TAP_MS, arrowId = 0),
                TapEvent(tMs = TRAILING_TAP_MS, arrowId = 1),
            )
        val lost = ReplayValidator.replay(level, loseEvents)
        assertThat(lost.lost).isTrue()
        assertThat(lost.won).isFalse()
        assertThat(lost.moves).isEqualTo(0)
        assertThat(lost.mistakes).isEqualTo(3)
        assertThat(lost.elapsedMs).isEqualTo(THIRD_TAP_MS)

        assertThrows(IllegalArgumentException::class.java) {
            ReplayValidator.replay(level, listOf(TapEvent(tMs = -1L, arrowId = 1)))
        }
        assertThrows(IllegalArgumentException::class.java) {
            ReplayValidator.replay(
                level,
                listOf(TapEvent(tMs = SECOND_TAP_MS, arrowId = 1), TapEvent(tMs = FIRST_TAP_MS, arrowId = 0)),
            )
        }
    }

    @Test
    fun `hasPlausibleTiming validates min intervals and negative values`() {
        assertThat(ReplayValidator.hasPlausibleTiming(emptyList())).isTrue()
        assertThat(ReplayValidator.hasPlausibleTiming(listOf(TapEvent(tMs = 0L, arrowId = 0)))).isTrue()
        assertThat(ReplayValidator.hasPlausibleTiming(listOf(TapEvent(tMs = -5L, arrowId = 0)))).isFalse()

        val fast =
            listOf(
                TapEvent(tMs = FIRST_TAP_MS, arrowId = 1),
                TapEvent(tMs = FIRST_TAP_MS + FAST_DELTA_MS, arrowId = 0),
            )
        assertThat(ReplayValidator.hasPlausibleTiming(fast)).isFalse()

        val plausible =
            listOf(
                TapEvent(tMs = FIRST_TAP_MS, arrowId = 1),
                TapEvent(tMs = FIRST_TAP_MS + ReplayValidator.DEFAULT_MIN_TAP_INTERVAL_MS, arrowId = 0),
            )
        assertThat(ReplayValidator.hasPlausibleTiming(plausible)).isTrue()

        assertThrows(IllegalArgumentException::class.java) {
            ReplayValidator.hasPlausibleTiming(emptyList(), minIntervalMs = -1L)
        }
    }

    @Test
    fun `EngineJson roundtrips Level, GameSnapshot, TapEvents, and ReplayResult`() {
        val level = sampleLevel()
        val encodedLevel = EngineJson.encodeLevel(level)
        assertThat(EngineJson.decodeLevel(encodedLevel)).isEqualTo(level)

        val state = GameState(level)
        state.tap(1)
        val snapshot = state.snapshot()
        assertThat(EngineJson.decodeSnapshot(EngineJson.encodeSnapshot(snapshot))).isEqualTo(snapshot)

        val events = listOf(TapEvent(tMs = FIRST_TAP_MS, arrowId = 1), TapEvent(tMs = SECOND_TAP_MS, arrowId = 0))
        assertThat(EngineJson.decodeTapEvents(EngineJson.encodeTapEvents(events))).isEqualTo(events)

        val result = ReplayValidator.replay(level, events)
        assertThat(EngineJson.decodeReplayResult(EngineJson.encodeReplayResult(result))).isEqualTo(result)

        val withUnknownKey = encodedLevel.dropLast(1) + ""","futureField":123}"""
        assertThat(EngineJson.decodeLevel(withUnknownKey)).isEqualTo(level)
    }

    private fun sampleLevel(): Level =
        Level(
            id = "replay-sample",
            seed = SAMPLE_SEED,
            width = 4,
            height = 4,
            arrows =
                listOf(
                    Arrow(id = 0, cells = listOf(Cell(0, 0), Cell(1, 0)), dir = Dir.RIGHT),
                    Arrow(id = 1, cells = listOf(Cell(2, 0), Cell(2, 1)), dir = Dir.DOWN),
                ),
            meta =
                LevelMeta(
                    difficulty = SAMPLE_DIFFICULTY,
                    chainDepth = 2,
                    minFreeMoves = 1,
                    avgFreeMoves = SAMPLE_AVG_FREE,
                    generatorVersion = 1,
                ),
        )

    private companion object {
        const val FIRST_TAP_MS: Long = 200L
        const val SECOND_TAP_MS: Long = 450L
        const val THIRD_TAP_MS: Long = 700L
        const val TRAILING_TAP_MS: Long = 950L
        const val FAST_DELTA_MS: Long = 50L
        const val SHA256_HEX_LEN: Int = 64
        const val SAMPLE_SEED: Long = 77L
        const val SAMPLE_DIFFICULTY: Float = 18.5f
        const val SAMPLE_AVG_FREE: Float = 1.5f
    }
}
