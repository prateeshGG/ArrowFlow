package com.arrowflow.e2e.jvm.f03engine

import com.arrowflow.core.engine.Arrow
import com.arrowflow.core.engine.Cell
import com.arrowflow.core.engine.Dir
import com.arrowflow.core.engine.GameState
import com.arrowflow.core.engine.Level
import com.arrowflow.core.engine.LevelMeta
import com.arrowflow.core.engine.MoveResult
import com.arrowflow.e2e.jvm.E2ePaths
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

class F03EscapeRayAndBumpTest {
    private val defaultMeta =
        LevelMeta(
            difficulty = 10f,
            chainDepth = 1,
            minFreeMoves = 1,
            avgFreeMoves = 1f,
            generatorVersion = 1,
        )

    @Test
    fun `T1-F03-01 clear ray removes arrow without costing a life`() {
        val state = GameState(E2ePaths.loadLevelFixture("FIX-LVL-MINI-CLEAR.json"))
        assertThat(state.tap(1)).isEqualTo(MoveResult.Escaped)
        assertThat(state.removable()).doesNotContain(1)
        assertThat(state.lives).isEqualTo(GameState.DEFAULT_LIVES)
        assertThat(state.remainingArrowCount).isEqualTo(2)
    }

    @Test
    fun `T1-F03-02 head on board border exits immediately`() {
        val state = GameState(E2ePaths.loadLevelFixture("FIX-LVL-BORDER-HEAD.json"))
        assertThat(state.tap(1)).isEqualTo(MoveResult.Escaped)
        assertThat(state.tap(2)).isEqualTo(MoveResult.Escaped)
        assertThat(state.isWon()).isTrue()
    }

    @Test
    fun `T1-F03-03 bent arrow escape clears all its cells to unblock trapped arrow`() {
        val state = GameState(E2ePaths.loadLevelFixture("FIX-LVL-BENT-L.json"))
        assertThat(state.tap(2)).isEqualTo(MoveResult.Blocked(by = 1))
        assertThat(state.tap(1)).isEqualTo(MoveResult.Escaped)
        assertThat(state.tap(2)).isEqualTo(MoveResult.Escaped)
        assertThat(state.isWon()).isTrue()
    }

    @Test
    fun `T1-F03-04 blocked ray bump reports blocker decrements life and increments mistakes`() {
        val state = GameState(E2ePaths.loadLevelFixture("FIX-LVL-TRAP-CHAIN.json"))
        assertThat(state.tap(1)).isEqualTo(MoveResult.Blocked(by = 2))
        assertThat(state.lives).isEqualTo(2)
        assertThat(state.mistakes).isEqualTo(1)
        assertThat(state.remainingArrowCount).isEqualTo(3)
    }

    @Test
    fun `T1-F03-05 unlock chain resolves sequentially`() {
        val state = GameState(E2ePaths.loadLevelFixture("FIX-LVL-TRAP-CHAIN.json"))
        assertThat(state.tap(2)).isEqualTo(MoveResult.Escaped)
        assertThat(state.removable()).containsExactly(1)
        assertThat(state.tap(1)).isEqualTo(MoveResult.Escaped)
        assertThat(state.removable()).containsExactly(3)
        assertThat(state.tap(3)).isEqualTo(MoveResult.Escaped)
        assertThat(state.isWon()).isTrue()
    }

    @Test
    fun `T1-F03-06 all 4 directions scan to border and escape cleanly`() {
        val level =
            Level(
                id = "all-dirs",
                seed = 3L,
                width = 5,
                height = 5,
                arrows =
                    listOf(
                        Arrow(1, listOf(Cell(2, 1), Cell(2, 0)), Dir.UP),
                        Arrow(2, listOf(Cell(2, 3), Cell(2, 4)), Dir.DOWN),
                        Arrow(3, listOf(Cell(1, 2), Cell(0, 2)), Dir.LEFT),
                        Arrow(4, listOf(Cell(3, 2), Cell(4, 2)), Dir.RIGHT),
                    ),
                meta = defaultMeta,
            )
        val state = GameState(level)
        listOf(1, 2, 3, 4).forEach { id ->
            assertThat(state.tap(id)).isEqualTo(MoveResult.Escaped)
        }
        assertThat(state.isWon()).isTrue()
    }

    @Test
    fun `T2-F03-01 unknown and negative arrowId taps return Invalid without penalty`() {
        val state = GameState(E2ePaths.loadLevelFixture("FIX-LVL-MINI-CLEAR.json"))
        assertThat(state.tap(UNKNOWN_ID)).isEqualTo(MoveResult.Invalid)
        assertThat(state.tap(-1)).isEqualTo(MoveResult.Invalid)
        assertThat(state.lives).isEqualTo(GameState.DEFAULT_LIVES)
        assertThat(state.mistakes).isEqualTo(0)
    }

    @Test
    fun `T2-F03-02 double tapping already removed arrow returns Invalid without penalty`() {
        val state = GameState(E2ePaths.loadLevelFixture("FIX-LVL-MINI-CLEAR.json"))
        assertThat(state.tap(1)).isEqualTo(MoveResult.Escaped)
        assertThat(state.tap(1)).isEqualTo(MoveResult.Invalid)
        assertThat(state.lives).isEqualTo(GameState.DEFAULT_LIVES)
        assertThat(state.mistakes).isEqualTo(0)
    }

    @Test
    fun `T2-F03-03 ray collision reports nearest blocker rather than farther blocker`() {
        val state = GameState(E2ePaths.loadLevelFixture("FIX-LVL-3-BLOCKERS.json"))
        assertThat(state.tap(1)).isEqualTo(MoveResult.Blocked(by = 2))
    }

    @Test
    fun `T2-F03-04 border head pointing inward scans full board and hits blocker`() {
        val level =
            Level(
                id = "inward-border-head",
                seed = 4L,
                width = 5,
                height = 4,
                arrows =
                    listOf(
                        Arrow(1, listOf(Cell(0, 2)), Dir.RIGHT),
                        Arrow(2, listOf(Cell(3, 1), Cell(3, 2)), Dir.DOWN),
                    ),
                meta = defaultMeta,
            )
        val state = GameState(level)
        assertThat(state.tap(1)).isEqualTo(MoveResult.Blocked(by = 2))
        assertThat(state.lives).isEqualTo(2)
    }

    @Test
    fun `T2-F03-05 U-turn self-blocking arrow reports deterministic self-block without hanging`() {
        val uTurn =
            Arrow(
                id = 1,
                cells = listOf(Cell(0, 0), Cell(0, 1), Cell(1, 1), Cell(2, 1), Cell(2, 0), Cell(1, 0)),
                dir = Dir.LEFT,
            )
        val level = Level(id = "u-turn", seed = 5L, width = 4, height = 4, arrows = listOf(uTurn), meta = defaultMeta)
        val state = GameState(level)
        assertThat(state.removable()).isEmpty()
        assertThat(state.tap(1)).isEqualTo(MoveResult.Blocked(by = 1))
        assertThat(state.lives).isEqualTo(2)
    }

    @Test
    fun `T2-F03-06 adjacent parallel arrows do not collide laterally`() {
        val level =
            Level(
                id = "parallel",
                seed = 6L,
                width = 4,
                height = 4,
                arrows =
                    listOf(
                        Arrow(1, listOf(Cell(0, 1), Cell(1, 1)), Dir.RIGHT),
                        Arrow(2, listOf(Cell(0, 2), Cell(1, 2)), Dir.RIGHT),
                    ),
                meta = defaultMeta,
            )
        val state = GameState(level)
        assertThat(state.tap(1)).isEqualTo(MoveResult.Escaped)
        assertThat(state.tap(2)).isEqualTo(MoveResult.Escaped)
        assertThat(state.isWon()).isTrue()
    }

    private companion object {
        private const val UNKNOWN_ID = 999
    }
}
