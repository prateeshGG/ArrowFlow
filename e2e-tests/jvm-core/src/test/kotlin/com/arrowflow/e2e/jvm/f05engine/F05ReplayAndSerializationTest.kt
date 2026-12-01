package com.arrowflow.e2e.jvm.f05engine

import com.arrowflow.core.engine.EngineJson
import com.arrowflow.core.engine.GameState
import com.arrowflow.core.engine.MoveResult
import com.arrowflow.core.engine.ReplayValidator
import com.arrowflow.core.engine.TapEvent
import com.arrowflow.e2e.jvm.E2ePaths
import com.google.common.truth.Truth.assertThat
import kotlinx.serialization.SerializationException
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class F05ReplayAndSerializationTest {
    @Test
    fun `T1-F05-01 replay 0-mistake fixture produces 3-star win`() {
        val level = E2ePaths.loadLevelFixture("FIX-LVL-TRAP-CHAIN.json")
        val fixture = E2ePaths.loadReplayFixture("FIX-TAP-VALID-0MISTAKE.json")
        val result = ReplayValidator.replay(level, fixture.taps)

        assertThat(result.won).isEqualTo(fixture.expected.won)
        assertThat(result.lost).isEqualTo(fixture.expected.lost)
        assertThat(result.mistakes).isEqualTo(fixture.expected.mistakes)
        assertThat(result.stars).isEqualTo(fixture.expected.stars)
        assertThat(result.moves).isEqualTo(3)
        assertThat(result.elapsedMs).isEqualTo(ELAPSED_0MISTAKE_MS)
    }

    @Test
    fun `T1-F05-02 identical replay inputs produce bit-for-bit identical ReplayResult and SHA-256 hash`() {
        val level = E2ePaths.loadLevelFixture("FIX-LVL-TRAP-CHAIN.json")
        val taps = E2ePaths.loadReplayFixture("FIX-TAP-VALID-0MISTAKE.json").taps
        val r1 = ReplayValidator.replay(level, taps)
        val r2 = ReplayValidator.replay(level, taps)

        assertThat(r1).isEqualTo(r2)
        assertThat(r1.replayHash).hasLength(SHA256_HEX_LEN)
        assertThat(r1.replayHash).matches("^[0-9a-f]{64}$")
    }

    @Test
    fun `T1-F05-03 replay with 1 blocked tap records 1 mistake and 2 stars`() {
        val level = E2ePaths.loadLevelFixture("FIX-LVL-TRAP-CHAIN.json")
        val fixture = E2ePaths.loadReplayFixture("FIX-TAP-1MISTAKE-UNDO.json")
        val result = ReplayValidator.replay(level, fixture.taps)

        assertThat(result.won).isTrue()
        assertThat(result.mistakes).isEqualTo(1)
        assertThat(result.stars).isEqualTo(2)
    }

    @Test
    fun `T1-F05-04 level JSON round-trip preserves all fields exactly`() {
        val original = E2ePaths.loadLevelFixture("FIX-LVL-BENT-L.json")
        val encoded = EngineJson.encodeLevel(original)
        val decoded = EngineJson.decodeLevel(encoded)
        assertThat(decoded).isEqualTo(original)
    }

    @Test
    fun `T1-F05-05 snapshot JSON round-trip preserves mid-level progress and final stars`() {
        val level = E2ePaths.loadLevelFixture("FIX-LVL-TRAP-CHAIN.json")
        val state = GameState(level)
        assertThat(state.tap(2)).isEqualTo(MoveResult.Escaped)
        assertThat(state.tap(1)).isEqualTo(MoveResult.Escaped)
        assertThat(state.tap(3)).isEqualTo(MoveResult.Escaped)

        val midState = GameState(level)
        assertThat(midState.tap(2)).isEqualTo(MoveResult.Escaped)
        assertThat(midState.tap(3)).isEqualTo(MoveResult.Blocked(by = 1))
        val jsonSnap = EngineJson.encodeSnapshot(midState.snapshot())
        val restored = GameState.fromSnapshot(level, EngineJson.decodeSnapshot(jsonSnap))

        assertThat(restored.lives).isEqualTo(2)
        assertThat(restored.mistakes).isEqualTo(1)
        assertThat(restored.tap(1)).isEqualTo(MoveResult.Escaped)
        assertThat(restored.tap(3)).isEqualTo(MoveResult.Escaped)
        assertThat(restored.isWon()).isTrue()
        assertThat(restored.stars()).isEqualTo(2)
        assertThat(state.isWon()).isTrue()
    }

    @Test
    fun `T2-F05-01 empty tap log yields non-won non-lost zero-move result`() {
        val level = E2ePaths.loadLevelFixture("FIX-LVL-MINI-CLEAR.json")
        val result = ReplayValidator.replay(level, emptyList())
        assertThat(result.won).isFalse()
        assertThat(result.lost).isFalse()
        assertThat(result.moves).isEqualTo(0)
        assertThat(result.mistakes).isEqualTo(0)
        assertThat(result.elapsedMs).isEqualTo(0L)
    }

    @Test
    fun `T2-F05-02 truncated tap log does not falsely win`() {
        val level = E2ePaths.loadLevelFixture("FIX-LVL-MINI-CLEAR.json")
        val truncated = E2ePaths.loadReplayFixture("FIX-TAP-TRUNCATED.json")
        val result = ReplayValidator.replay(level, truncated.taps)
        assertThat(result.won).isFalse()
        assertThat(result.lost).isFalse()
        assertThat(result.moves).isEqualTo(1)
    }

    @Test
    fun `T2-F05-03 replay with unknown arrowId fails to win and fast 50ms log fails plausibility`() {
        val level = E2ePaths.loadLevelFixture("FIX-LVL-TRAP-CHAIN.json")
        val illegal = E2ePaths.loadReplayFixture("FIX-TAP-TAMPERED-ILLEGAL-ARROW.json")
        val result = ReplayValidator.replay(level, illegal.taps)
        assertThat(result.won).isFalse()

        val fastLog = E2ePaths.loadReplayFixture("FIX-TAP-TAMPERED-FAST-50MS.json")
        assertThat(ReplayValidator.hasPlausibleTiming(fastLog.taps)).isFalse()
        assertThat(ReplayValidator.hasPlausibleTiming(E2ePaths.loadReplayFixture("FIX-TAP-VALID-0MISTAKE.json").taps))
            .isTrue()
    }

    @Test
    fun `T2-F05-04 non-monotonic or negative timestamps rejected`() {
        val level = E2ePaths.loadLevelFixture("FIX-LVL-MINI-CLEAR.json")
        assertThrows<IllegalArgumentException> {
            ReplayValidator.replay(
                level,
                listOf(
                    TapEvent(tMs = THOUSAND_MS, arrowId = 1),
                    TapEvent(tMs = FIVE_HUNDRED_MS, arrowId = 2),
                ),
            )
        }
        assertThrows<IllegalArgumentException> {
            ReplayValidator.replay(level, listOf(TapEvent(tMs = NEGATIVE_MS, arrowId = 1)))
        }
    }

    @Test
    fun `T2-F05-05 malformed JSON missing required fields or unknown enum throws SerializationException`() {
        assertThrows<SerializationException> { EngineJson.decodeLevel("{broken json") }
        assertThrows<SerializationException> {
            EngineJson.decodeLevel("""{"id":"x","seed":1,"width":4,"height":4}""")
        }
        val badEnumJson =
            """{"id":"x","seed":1,"width":4,"height":4,""" +
                """"arrows":[{"id":1,"cells":[{"x":0,"y":0}],"dir":"DIAGONAL"}],""" +
                """"meta":{"difficulty":1.0,"chainDepth":1,"minFreeMoves":1,"avgFreeMoves":1.0,"generatorVersion":1}}"""
        assertThrows<SerializationException> {
            EngineJson.decodeLevel(badEnumJson)
        }
    }

    private companion object {
        private const val ELAPSED_0MISTAKE_MS = 1_500L
        private const val SHA256_HEX_LEN = 64
        private const val THOUSAND_MS = 1_000L
        private const val FIVE_HUNDRED_MS = 500L
        private const val NEGATIVE_MS = -10L
    }
}
