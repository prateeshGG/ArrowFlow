package com.arrowflow.core.engine

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class GameStateTest {
    @Test
    fun `clear ray, bent arrow, and head on border all escape and win`() {
        val level =
            testLevel(
                id = "escape-types",
                width = 4,
                height = 4,
                arrows =
                    listOf(
                        Arrow(id = 0, cells = listOf(Cell(0, 0), Cell(1, 0)), dir = Dir.RIGHT),
                        Arrow(id = 1, cells = listOf(Cell(1, 1), Cell(1, 2), Cell(2, 2)), dir = Dir.RIGHT),
                        Arrow(id = 2, cells = listOf(Cell(2, 3), Cell(3, 3)), dir = Dir.RIGHT),
                    ),
            )
        val state = GameState(level)

        assertThat(state.removable()).containsExactly(0, 1, 2)
        assertThat(state.tap(0)).isEqualTo(MoveResult.Escaped)
        assertThat(state.tap(1)).isEqualTo(MoveResult.Escaped)
        assertThat(state.tap(2)).isEqualTo(MoveResult.Escaped)
        assertThat(state.isWon()).isTrue()
        assertThat(state.isLost()).isFalse()
        assertThat(state.moves).isEqualTo(3)
        assertThat(state.mistakes).isEqualTo(0)
        assertThat(state.stars()).isEqualTo(GameState.STARS_PERFECT)
        assertThat(state.removable()).isEmpty()
    }

    @Test
    fun `adjacent parallel and perpendicular arrows do not block each other`() {
        val level =
            testLevel(
                id = "adjacent-clear",
                width = 4,
                height = 4,
                arrows =
                    listOf(
                        Arrow(id = 0, cells = listOf(Cell(0, 0), Cell(1, 0)), dir = Dir.RIGHT),
                        Arrow(id = 1, cells = listOf(Cell(0, 1), Cell(1, 1)), dir = Dir.RIGHT),
                        Arrow(id = 2, cells = listOf(Cell(2, 1), Cell(2, 2)), dir = Dir.DOWN),
                    ),
            )
        val state = GameState(level)

        assertThat(state.removable()).containsExactly(0, 2)
        assertThat(state.tap(1)).isEqualTo(MoveResult.Blocked(by = 2))
        assertThat(state.tap(0)).isEqualTo(MoveResult.Escaped)
        assertThat(state.tap(2)).isEqualTo(MoveResult.Escaped)
        assertThat(state.removable()).containsExactly(1)
        assertThat(state.tap(1)).isEqualTo(MoveResult.Escaped)
        assertThat(state.isWon()).isTrue()
    }

    @Test
    fun `blocked tap identifies first blocker along ray and decrements lives`() {
        val level =
            testLevel(
                id = "first-blocker",
                width = 5,
                height = 3,
                arrows =
                    listOf(
                        Arrow(id = 0, cells = listOf(Cell(0, 1), Cell(1, 1)), dir = Dir.RIGHT),
                        Arrow(id = 1, cells = listOf(Cell(2, 0), Cell(2, 1)), dir = Dir.DOWN),
                        Arrow(id = 2, cells = listOf(Cell(4, 0), Cell(4, 1)), dir = Dir.DOWN),
                    ),
            )
        val state = GameState(level)

        val result = state.tap(0)

        assertThat(result).isEqualTo(MoveResult.Blocked(by = 1))
        assertThat(state.lives).isEqualTo(2)
        assertThat(state.mistakes).isEqualTo(1)
        assertThat(state.moves).isEqualTo(0)
        assertThat(state.remainingArrowCount).isEqualTo(3)
    }

    @Test
    fun `self blocking curled arrow returns blocked by itself`() {
        val curled =
            Arrow(
                id = 0,
                cells =
                    listOf(
                        Cell(1, 0),
                        Cell(2, 0),
                        Cell(2, 1),
                        Cell(2, 2),
                        Cell(1, 2),
                        Cell(0, 2),
                        Cell(0, 1),
                        Cell(1, 1),
                    ),
                dir = Dir.RIGHT,
            )
        val level = testLevel(id = "self-block", width = 3, height = 3, arrows = listOf(curled))
        val state = GameState(level)

        assertThat(state.removable()).isEmpty()
        assertThat(state.tap(0)).isEqualTo(MoveResult.Blocked(by = 0))
        assertThat(state.mistakes).isEqualTo(1)
        assertThat(state.lives).isEqualTo(2)
    }

    @Test
    fun `tap returns invalid for unknown, already removed, won, and lost states`() {
        val level =
            testLevel(
                id = "invalid-taps",
                width = 4,
                height = 4,
                arrows =
                    listOf(
                        Arrow(id = 0, cells = listOf(Cell(0, 0), Cell(1, 0)), dir = Dir.RIGHT),
                        Arrow(id = 1, cells = listOf(Cell(2, 0), Cell(2, 1)), dir = Dir.DOWN),
                    ),
            )

        val winState = GameState(level)
        assertThat(winState.tap(UNKNOWN_ARROW_ID)).isEqualTo(MoveResult.Invalid)
        assertThat(winState.tap(1)).isEqualTo(MoveResult.Escaped)
        assertThat(winState.tap(1)).isEqualTo(MoveResult.Invalid)
        assertThat(winState.tap(0)).isEqualTo(MoveResult.Escaped)
        assertThat(winState.isWon()).isTrue()
        assertThat(winState.tap(0)).isEqualTo(MoveResult.Invalid)

        val loseState = GameState(level, initialLives = 1)
        assertThat(loseState.tap(0)).isEqualTo(MoveResult.Blocked(by = 1))
        assertThat(loseState.isLost()).isTrue()
        assertThat(loseState.lives).isEqualTo(0)
        assertThat(loseState.tap(1)).isEqualTo(MoveResult.Invalid)
    }

    @Test
    fun `undo restores occupancy and blockers without refunding lives or mistakes`() {
        val level = chainLevel()
        val state = GameState(level)

        assertThat(state.undo()).isFalse()
        assertThat(state.tap(0)).isEqualTo(MoveResult.Blocked(by = 1))
        assertThat(state.lives).isEqualTo(2)
        assertThat(state.mistakes).isEqualTo(1)

        assertThat(state.tap(2)).isEqualTo(MoveResult.Escaped)
        assertThat(state.removable()).containsExactly(1, 3)
        assertThat(state.tap(1)).isEqualTo(MoveResult.Escaped)
        assertThat(state.removable()).containsExactly(0, 3)

        assertThat(state.undo()).isTrue()
        assertThat(state.moves).isEqualTo(1)
        assertThat(state.remainingArrowCount).isEqualTo(3)
        assertThat(state.lives).isEqualTo(2)
        assertThat(state.mistakes).isEqualTo(1)
        assertThat(state.removable()).containsExactly(1, 3)
        assertThat(state.tap(0)).isEqualTo(MoveResult.Blocked(by = 1))
        assertThat(state.lives).isEqualTo(1)
        assertThat(state.mistakes).isEqualTo(2)

        assertThat(state.undo()).isTrue()
        assertThat(state.moves).isEqualTo(0)
        assertThat(state.removable()).containsExactly(2, 3)
        assertThat(state.undo()).isFalse()
    }

    @Test
    fun `undo returns false when won or lost`() {
        val level =
            testLevel(
                id = "undo-terminal",
                width = 4,
                height = 4,
                arrows =
                    listOf(
                        Arrow(id = 0, cells = listOf(Cell(0, 0), Cell(1, 0)), dir = Dir.RIGHT),
                        Arrow(id = 1, cells = listOf(Cell(2, 0), Cell(2, 1)), dir = Dir.DOWN),
                    ),
            )

        val wonState = GameState(level)
        assertThat(wonState.tap(1)).isEqualTo(MoveResult.Escaped)
        assertThat(wonState.tap(0)).isEqualTo(MoveResult.Escaped)
        assertThat(wonState.isWon()).isTrue()
        assertThat(wonState.undo()).isFalse()

        val lostState = GameState(level, initialLives = 1)
        assertThat(lostState.tap(1)).isEqualTo(MoveResult.Escaped)
        assertThat(lostState.undo()).isTrue()
        assertThat(lostState.tap(1)).isEqualTo(MoveResult.Escaped)
        assertThat(lostState.undo()).isTrue()
        assertThat(lostState.tap(0)).isEqualTo(MoveResult.Blocked(by = 1))
        assertThat(lostState.isLost()).isTrue()
        assertThat(lostState.undo()).isFalse()
    }

    @Test
    fun `grantExtraLife revives lost game only and allows win with star rating`() {
        val level = chainLevel()
        val state = GameState(level)

        assertThat(state.grantExtraLife()).isFalse()
        assertThat(state.stars()).isEqualTo(0)

        repeat(GameState.DEFAULT_LIVES) {
            assertThat(state.tap(0)).isEqualTo(MoveResult.Blocked(by = 1))
        }
        assertThat(state.isLost()).isTrue()
        assertThat(state.lives).isEqualTo(0)
        assertThat(state.mistakes).isEqualTo(3)

        assertThat(state.grantExtraLife()).isTrue()
        assertThat(state.isLost()).isFalse()
        assertThat(state.lives).isEqualTo(1)
        assertThat(state.grantExtraLife()).isFalse()

        assertThat(state.tap(2)).isEqualTo(MoveResult.Escaped)
        assertThat(state.undo()).isTrue()
        assertThat(state.tap(2)).isEqualTo(MoveResult.Escaped)
        assertThat(state.tap(1)).isEqualTo(MoveResult.Escaped)
        assertThat(state.tap(0)).isEqualTo(MoveResult.Escaped)
        assertThat(state.tap(3)).isEqualTo(MoveResult.Escaped)

        assertThat(state.isWon()).isTrue()
        assertThat(state.stars()).isEqualTo(GameState.STARS_MIN)
        assertThat(state.grantExtraLife()).isFalse()
    }

    @Test
    fun `stars awards 3 for zero mistakes, 2 for one mistake, and 1 for two or more`() {
        val level =
            testLevel(
                id = "stars",
                width = 4,
                height = 3,
                arrows =
                    listOf(
                        Arrow(id = 0, cells = listOf(Cell(0, 0), Cell(1, 0)), dir = Dir.RIGHT),
                        Arrow(id = 1, cells = listOf(Cell(2, 0), Cell(2, 1)), dir = Dir.DOWN),
                    ),
            )

        val oneMistake = GameState(level)
        assertThat(oneMistake.tap(0)).isEqualTo(MoveResult.Blocked(by = 1))
        assertThat(oneMistake.tap(1)).isEqualTo(MoveResult.Escaped)
        assertThat(oneMistake.tap(0)).isEqualTo(MoveResult.Escaped)
        assertThat(oneMistake.stars()).isEqualTo(GameState.STARS_ONE_MISTAKE)

        val twoMistakes = GameState(level)
        assertThat(twoMistakes.tap(0)).isEqualTo(MoveResult.Blocked(by = 1))
        assertThat(twoMistakes.tap(0)).isEqualTo(MoveResult.Blocked(by = 1))
        assertThat(twoMistakes.tap(1)).isEqualTo(MoveResult.Escaped)
        assertThat(twoMistakes.tap(0)).isEqualTo(MoveResult.Escaped)
        assertThat(twoMistakes.stars()).isEqualTo(GameState.STARS_MIN)
    }

    @Test
    fun `snapshot roundtrip restores full state, extra life, and undo stack`() {
        val level = chainLevel()
        val original = GameState(level)
        assertThat(original.tap(0)).isEqualTo(MoveResult.Blocked(by = 1))
        assertThat(original.tap(2)).isEqualTo(MoveResult.Escaped)

        val snap = original.snapshot()
        val restored = GameState.fromSnapshot(level, snap)

        assertThat(restored.lives).isEqualTo(2)
        assertThat(restored.mistakes).isEqualTo(1)
        assertThat(restored.moves).isEqualTo(1)
        assertThat(restored.removable()).containsExactly(1, 3)

        assertThat(restored.undo()).isTrue()
        assertThat(restored.removable()).containsExactly(2, 3)
        assertThat(restored.lives).isEqualTo(2)
        assertThat(restored.mistakes).isEqualTo(1)

        val revived = GameState(level)
        repeat(GameState.DEFAULT_LIVES) {
            assertThat(revived.tap(0)).isEqualTo(MoveResult.Blocked(by = 1))
        }
        assertThat(revived.grantExtraLife()).isTrue()
        assertThat(revived.tap(2)).isEqualTo(MoveResult.Escaped)
        assertThat(revived.tap(1)).isEqualTo(MoveResult.Escaped)
        assertThat(revived.undo()).isTrue()

        val revivedSnap = revived.snapshot()
        val restoredRevived = GameState.fromSnapshot(level, revivedSnap)
        assertThat(restoredRevived.lives).isEqualTo(1)
        assertThat(restoredRevived.mistakes).isEqualTo(GameState.DEFAULT_LIVES)
        assertThat(restoredRevived.moves).isEqualTo(1)
        assertThat(restoredRevived.isLost()).isFalse()
        assertThat(restoredRevived.removable()).containsExactly(1, 3)
        assertThat(restoredRevived.tap(1)).isEqualTo(MoveResult.Escaped)
        assertThat(restoredRevived.tap(0)).isEqualTo(MoveResult.Escaped)
        assertThat(restoredRevived.tap(3)).isEqualTo(MoveResult.Escaped)
        assertThat(restoredRevived.isWon()).isTrue()
        assertThat(restoredRevived.stars()).isEqualTo(GameState.STARS_MIN)
    }

    @Test
    fun `fromSnapshot rejects invalid and tampered snapshots`() {
        val level = chainLevel()
        val base = GameState(level).snapshot()

        assertThrows(IllegalArgumentException::class.java) {
            GameState.fromSnapshot(level, base.copy(levelId = "other"))
        }
        assertThrows(IllegalArgumentException::class.java) {
            GameState.fromSnapshot(level, base.copy(initialLives = 0))
        }
        assertThrows(IllegalArgumentException::class.java) {
            GameState.fromSnapshot(level, base.copy(lives = -1))
        }
        assertThrows(IllegalArgumentException::class.java) {
            GameState.fromSnapshot(level, base.copy(mistakes = -1))
        }
        assertThrows(IllegalArgumentException::class.java) {
            GameState.fromSnapshot(level, base.copy(moves = -1))
        }
        assertThrows(IllegalArgumentException::class.java) {
            GameState.fromSnapshot(level, base.copy(lives = base.initialLives + 1))
        }
        assertThrows(IllegalArgumentException::class.java) {
            GameState.fromSnapshot(level, base.copy(lives = INFLATED_LIVES))
        }
        assertThrows(IllegalArgumentException::class.java) {
            GameState.fromSnapshot(level, base.copy(lives = 0, mistakes = 0))
        }
        assertThrows(IllegalArgumentException::class.java) {
            GameState.fromSnapshot(level, base.copy(lives = 1, mistakes = 1))
        }
        assertThrows(IllegalArgumentException::class.java) {
            GameState.fromSnapshot(level, base.copy(moves = 1, removedArrowIds = emptyList()))
        }
        assertThrows(IllegalArgumentException::class.java) {
            GameState.fromSnapshot(level, base.copy(moves = 1, removedArrowIds = listOf(UNKNOWN_ARROW_ID)))
        }
        assertThrows(IllegalArgumentException::class.java) {
            GameState.fromSnapshot(level, base.copy(moves = 2, removedArrowIds = listOf(2, 2)))
        }
        assertThrows(IllegalArgumentException::class.java) {
            GameState.fromSnapshot(level, base.copy(moves = 1, removedArrowIds = listOf(0)))
        }
        assertThrows(IllegalArgumentException::class.java) {
            GameState.fromSnapshot(level, base.copy(moves = 2, removedArrowIds = listOf(1, 2)))
        }
        assertThrows(IllegalArgumentException::class.java) {
            GameState.fromSnapshot(
                level,
                base.copy(
                    lives = 0,
                    mistakes = GameState.DEFAULT_LIVES,
                    moves = level.arrows.size,
                    removedArrowIds = listOf(2, 1, 0, 3),
                ),
            )
        }
    }

    private fun chainLevel(): Level =
        testLevel(
            id = "chain-4",
            width = 4,
            height = 4,
            arrows =
                listOf(
                    Arrow(id = 0, cells = listOf(Cell(0, 1), Cell(1, 1)), dir = Dir.RIGHT),
                    Arrow(id = 1, cells = listOf(Cell(2, 0), Cell(2, 1)), dir = Dir.DOWN),
                    Arrow(id = 2, cells = listOf(Cell(2, 2), Cell(3, 2)), dir = Dir.RIGHT),
                    Arrow(id = 3, cells = listOf(Cell(0, 3), Cell(1, 3)), dir = Dir.RIGHT),
                ),
        )

    private fun testLevel(
        id: String,
        width: Int,
        height: Int,
        arrows: List<Arrow>,
    ): Level =
        Level(
            id = id,
            seed = DEFAULT_SEED,
            width = width,
            height = height,
            arrows = arrows,
            meta =
                LevelMeta(
                    difficulty = DEFAULT_DIFFICULTY,
                    chainDepth = 1,
                    minFreeMoves = 1,
                    avgFreeMoves = 1f,
                    generatorVersion = 1,
                ),
        )

    private companion object {
        const val UNKNOWN_ARROW_ID: Int = 999
        const val INFLATED_LIVES: Int = 999
        const val DEFAULT_SEED: Long = 42L
        const val DEFAULT_DIFFICULTY: Float = 15f
    }
}
