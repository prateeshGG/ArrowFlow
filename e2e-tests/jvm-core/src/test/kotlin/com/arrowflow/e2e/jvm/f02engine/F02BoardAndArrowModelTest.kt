package com.arrowflow.e2e.jvm.f02engine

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
import org.junit.jupiter.api.assertThrows

class F02BoardAndArrowModelTest {
    private val defaultMeta =
        LevelMeta(
            difficulty = 10f,
            chainDepth = 1,
            minFreeMoves = 1,
            avgFreeMoves = 1f,
            generatorVersion = 1,
        )

    @Test
    fun `T1-F02-01 straight arrow initializes GameState with 3 lives and removable id`() {
        val level =
            Level(
                id = "f02-01",
                seed = 1L,
                width = 4,
                height = 4,
                arrows = listOf(Arrow(id = 1, cells = listOf(Cell(1, 1), Cell(2, 1)), dir = Dir.RIGHT)),
                meta = defaultMeta,
            )
        val state = GameState(level)
        assertThat(state.lives).isEqualTo(GameState.DEFAULT_LIVES)
        assertThat(state.isWon()).isFalse()
        assertThat(state.isLost()).isFalse()
        assertThat(state.remainingArrowCount).isEqualTo(1)
        assertThat(state.removable()).containsExactly(1)
    }

    @Test
    fun `T1-F02-02 multi-bend L-shaped arrow constructs cleanly when dir matches last segment`() {
        val bent =
            Arrow(
                id = 2,
                cells = listOf(Cell(1, 3), Cell(1, 2), Cell(2, 2), Cell(2, 1)),
                dir = Dir.UP,
            )
        val level = Level(id = "f02-02", seed = 2L, width = 5, height = 5, arrows = listOf(bent), meta = defaultMeta)
        val state = GameState(level)
        assertThat(state.removable()).containsExactly(2)
    }

    @Test
    fun `T1-F02-03 multi-arrow occupancy keeps distinct cells and preserves LevelMeta`() {
        val level = E2ePaths.loadLevelFixture("FIX-LVL-MINI-CLEAR.json")
        val allCells = level.arrows.flatMap { it.cells }
        assertThat(allCells.toSet()).hasSize(allCells.size)
        assertThat(level.meta.chainDepth).isEqualTo(1)
        assertThat(level.meta.minFreeMoves).isEqualTo(3)
        val state = GameState(level)
        assertThat(state.isWon()).isFalse()
        assertThat(state.remainingArrowCount).isEqualTo(3)
    }

    @Test
    fun `T1-F02-04 snapshot and fromSnapshot preserve state across serialization boundary`() {
        val level = E2ePaths.loadLevelFixture("FIX-LVL-MINI-CLEAR.json")
        val original = GameState(level)
        assertThat(original.tap(1)).isEqualTo(MoveResult.Escaped)
        val snapshot = original.snapshot()
        val restored = GameState.fromSnapshot(level, snapshot)
        assertThat(restored.removable()).isEqualTo(original.removable())
        assertThat(restored.lives).isEqualTo(original.lives)
        assertThat(restored.mistakes).isEqualTo(original.mistakes)
        assertThat(restored.remainingArrowCount).isEqualTo(original.remainingArrowCount)
        assertThat(restored.stars()).isEqualTo(original.stars())
    }

    @Test
    fun `T1-F02-05 custom initialLives of 5 survives 4 blocked taps and loses on 5th`() {
        val level = E2ePaths.loadLevelFixture("FIX-LVL-TRAP-CHAIN.json")
        val state = GameState(level, initialLives = CUSTOM_LIVES)
        assertThat(state.lives).isEqualTo(CUSTOM_LIVES)

        repeat(CUSTOM_LIVES - 1) {
            assertThat(state.tap(1)).isEqualTo(MoveResult.Blocked(by = 2))
            assertThat(state.isLost()).isFalse()
        }
        assertThat(state.lives).isEqualTo(1)
        assertThat(state.tap(1)).isEqualTo(MoveResult.Blocked(by = 2))
        assertThat(state.lives).isEqualTo(0)
        assertThat(state.isLost()).isTrue()
    }

    @Test
    fun `T2-F02-01 empty arrow cells rejected with IllegalArgumentException`() {
        val invalid = E2ePaths.loadLevelFixture("invalid/FIX-LVL-INVALID-EMPTY-ARROW.json")
        assertThrows<IllegalArgumentException> { GameState(invalid) }
    }

    @Test
    fun `T2-F02-02 zero or negative grid dimensions rejected`() {
        val zeroGrid = E2ePaths.loadLevelFixture("invalid/FIX-LVL-INVALID-ZERO-GRID.json")
        assertThrows<IllegalArgumentException> { GameState(zeroGrid) }

        val negativeGrid = zeroGrid.copy(width = -3, height = 4)
        assertThrows<IllegalArgumentException> { GameState(negativeGrid) }
    }

    @Test
    fun `T2-F02-03 out-of-bounds cell rejected`() {
        val oobNegative = E2ePaths.loadLevelFixture("invalid/FIX-LVL-INVALID-OOB.json")
        assertThrows<IllegalArgumentException> { GameState(oobNegative) }

        val oobPositive =
            Level(
                id = "oob-pos",
                seed = 1L,
                width = 4,
                height = 4,
                arrows = listOf(Arrow(1, listOf(Cell(3, 0), Cell(4, 0)), Dir.RIGHT)),
                meta = defaultMeta,
            )
        assertThrows<IllegalArgumentException> { GameState(oobPositive) }
    }

    @Test
    fun `T2-F02-04 overlapping arrows and self-overlapping cells rejected`() {
        val overlap = E2ePaths.loadLevelFixture("invalid/FIX-LVL-INVALID-OVERLAP.json")
        val ex = assertThrows<IllegalArgumentException> { GameState(overlap) }
        assertThat(ex.message).isNotEmpty()

        val selfOverlap =
            Level(
                id = "self-overlap",
                seed = 1L,
                width = 4,
                height = 4,
                arrows = listOf(Arrow(1, listOf(Cell(0, 0), Cell(1, 0), Cell(0, 0)), Dir.LEFT)),
                meta = defaultMeta,
            )
        assertThrows<IllegalArgumentException> { GameState(selfOverlap) }
    }

    @Test
    fun `T2-F02-05 non-contiguous jump and direction mismatch rejected`() {
        val diagonalJump =
            Level(
                id = "diag-jump",
                seed = 1L,
                width = 4,
                height = 4,
                arrows = listOf(Arrow(1, listOf(Cell(0, 0), Cell(2, 0)), Dir.RIGHT)),
                meta = defaultMeta,
            )
        assertThrows<IllegalArgumentException> { GameState(diagonalJump) }

        val dirMismatch = E2ePaths.loadLevelFixture("invalid/FIX-LVL-INVALID-DIR-MISMATCH.json")
        assertThrows<IllegalArgumentException> { GameState(dirMismatch) }
    }

    private companion object {
        private const val CUSTOM_LIVES = 5
    }
}
