package com.arrowflow.e2e.jvm.f04engine

import com.arrowflow.core.engine.GameState
import com.arrowflow.core.engine.MoveResult
import com.arrowflow.e2e.jvm.E2ePaths
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

class F04UndoHintWinLoseStarsTest {
    @Test
    fun `T1-F04-01 removable returns only unobstructed arrows`() {
        val state = GameState(E2ePaths.loadLevelFixture("FIX-LVL-TRAP-CHAIN.json"))
        assertThat(state.removable()).containsExactly(2)
        assertThat(state.removable()).doesNotContain(1)
        assertThat(state.removable()).doesNotContain(3)
    }

    @Test
    fun `T1-F04-02 undo restores last removed arrow and re-blocks dependent arrow`() {
        val state = GameState(E2ePaths.loadLevelFixture("FIX-LVL-TRAP-CHAIN.json"))
        assertThat(state.tap(2)).isEqualTo(MoveResult.Escaped)
        assertThat(state.removable()).containsExactly(1)

        assertThat(state.undo()).isTrue()
        assertThat(state.removable()).containsExactly(2)
        assertThat(state.tap(1)).isEqualTo(MoveResult.Blocked(by = 2))
    }

    @Test
    fun `T1-F04-03 win star rating awards 3 2 and 1 stars for 0 1 and 2 mistakes`() {
        val level = E2ePaths.loadLevelFixture("FIX-LVL-TRAP-CHAIN.json")

        val s0 = GameState(level)
        solveTrapChain(s0)
        assertThat(s0.isWon()).isTrue()
        assertThat(s0.stars()).isEqualTo(3)

        val s1 = GameState(level)
        assertThat(s1.tap(1)).isEqualTo(MoveResult.Blocked(by = 2))
        solveTrapChain(s1)
        assertThat(s1.isWon()).isTrue()
        assertThat(s1.stars()).isEqualTo(2)

        val s2 = GameState(level)
        assertThat(s2.tap(1)).isEqualTo(MoveResult.Blocked(by = 2))
        assertThat(s2.tap(1)).isEqualTo(MoveResult.Blocked(by = 2))
        solveTrapChain(s2)
        assertThat(s2.isWon()).isTrue()
        assertThat(s2.stars()).isEqualTo(1)
    }

    @Test
    fun `T1-F04-04 three blocked taps drop lives to 0 and mark level lost`() {
        val state = GameState(E2ePaths.loadLevelFixture("FIX-LVL-TRAP-CHAIN.json"))
        repeat(3) {
            assertThat(state.tap(1)).isEqualTo(MoveResult.Blocked(by = 2))
        }
        assertThat(state.lives).isEqualTo(0)
        assertThat(state.isLost()).isTrue()
        assertThat(state.isWon()).isFalse()
        assertThat(state.stars()).isEqualTo(0)
    }

    @Test
    fun `T1-F04-05 grantExtraLife recovers from 0 lives and allows completing the board`() {
        val state = GameState(E2ePaths.loadLevelFixture("FIX-LVL-TRAP-CHAIN.json"))
        repeat(3) { state.tap(1) }
        assertThat(state.isLost()).isTrue()

        assertThat(state.grantExtraLife()).isTrue()
        assertThat(state.lives).isEqualTo(1)
        assertThat(state.isLost()).isFalse()

        solveTrapChain(state)
        assertThat(state.isWon()).isTrue()
        assertThat(state.stars()).isEqualTo(1)
    }

    @Test
    fun `T2-F04-01 undo on empty stack returns false without mutating state`() {
        val state = GameState(E2ePaths.loadLevelFixture("FIX-LVL-MINI-CLEAR.json"))
        assertThat(state.undo()).isFalse()
        assertThat(state.lives).isEqualTo(GameState.DEFAULT_LIVES)
        assertThat(state.moves).isEqualTo(0)
    }

    @Test
    fun `T2-F04-02 undo reverts successful move only and never refunds lost lives`() {
        val state = GameState(E2ePaths.loadLevelFixture("FIX-LVL-TRAP-CHAIN.json"))
        assertThat(state.tap(2)).isEqualTo(MoveResult.Escaped)
        assertThat(state.tap(3)).isEqualTo(MoveResult.Blocked(by = 1))
        assertThat(state.lives).isEqualTo(2)
        assertThat(state.mistakes).isEqualTo(1)

        assertThat(state.undo()).isTrue()
        assertThat(state.lives).isEqualTo(2)
        assertThat(state.mistakes).isEqualTo(1)
        assertThat(state.moves).isEqualTo(0)
        assertThat(state.removable()).containsExactly(2)
        assertThat(state.tap(1)).isEqualTo(MoveResult.Blocked(by = 2))
    }

    @Test
    fun `T2-F04-03 taps and undo after win or loss return Invalid or false`() {
        val level = E2ePaths.loadLevelFixture("FIX-LVL-TRAP-CHAIN.json")
        val wonState = GameState(level)
        solveTrapChain(wonState)
        assertThat(wonState.tap(2)).isEqualTo(MoveResult.Invalid)
        assertThat(wonState.undo()).isFalse()

        val lostState = GameState(level)
        assertThat(lostState.tap(2)).isEqualTo(MoveResult.Escaped)
        repeat(3) { lostState.tap(3) }
        assertThat(lostState.isLost()).isTrue()
        assertThat(lostState.tap(1)).isEqualTo(MoveResult.Invalid)
        assertThat(lostState.undo()).isFalse()
    }

    @Test
    fun `T2-F04-04 grantExtraLife returns false when alive or already won`() {
        val level = E2ePaths.loadLevelFixture("FIX-LVL-TRAP-CHAIN.json")
        val alive = GameState(level)
        assertThat(alive.grantExtraLife()).isFalse()
        assertThat(alive.lives).isEqualTo(GameState.DEFAULT_LIVES)

        solveTrapChain(alive)
        assertThat(alive.grantExtraLife()).isFalse()
    }

    @Test
    fun `T2-F04-05 stars floor at 1 regardless of high mistake counts`() {
        val level = E2ePaths.loadLevelFixture("FIX-LVL-TRAP-CHAIN.json")
        listOf(2, FIVE_MISTAKES, TWENTY_MISTAKES).forEach { targetMistakes ->
            val state = GameState(level)
            repeat(targetMistakes) {
                if (state.isLost()) {
                    assertThat(state.grantExtraLife()).isTrue()
                }
                assertThat(state.tap(1)).isEqualTo(MoveResult.Blocked(by = 2))
            }
            if (state.isLost()) {
                assertThat(state.grantExtraLife()).isTrue()
            }
            solveTrapChain(state)
            assertThat(state.isWon()).isTrue()
            assertThat(state.mistakes).isEqualTo(targetMistakes)
            assertThat(state.stars()).isEqualTo(1)
        }
    }

    private fun solveTrapChain(state: GameState) {
        assertThat(state.tap(2)).isEqualTo(MoveResult.Escaped)
        assertThat(state.tap(1)).isEqualTo(MoveResult.Escaped)
        assertThat(state.tap(3)).isEqualTo(MoveResult.Escaped)
    }

    private companion object {
        private const val FIVE_MISTAKES = 5
        private const val TWENTY_MISTAKES = 20
    }
}
