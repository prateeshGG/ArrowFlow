package com.arrowflow.core.engine

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class LevelValidatorAndModelsTest {
    @Test
    fun `dir opposite, fromDelta, cell step, and arrow tail head work as specified`() {
        assertThat(Dir.UP.opposite()).isEqualTo(Dir.DOWN)
        assertThat(Dir.DOWN.opposite()).isEqualTo(Dir.UP)
        assertThat(Dir.LEFT.opposite()).isEqualTo(Dir.RIGHT)
        assertThat(Dir.RIGHT.opposite()).isEqualTo(Dir.LEFT)

        assertThat(Dir.fromDelta(0, -1)).isEqualTo(Dir.UP)
        assertThat(Dir.fromDelta(0, 1)).isEqualTo(Dir.DOWN)
        assertThat(Dir.fromDelta(-1, 0)).isEqualTo(Dir.LEFT)
        assertThat(Dir.fromDelta(1, 0)).isEqualTo(Dir.RIGHT)
        assertThat(Dir.fromDelta(1, 1)).isNull()
        assertThat(Dir.fromDelta(2, 0)).isNull()
        assertThat(Dir.fromDelta(0, 0)).isNull()

        val tail = Cell(1, 2)
        val head = tail.step(Dir.UP)
        assertThat(head).isEqualTo(Cell(1, 1))
        val arrow = Arrow(id = 0, cells = listOf(tail, head), dir = Dir.UP)
        assertThat(arrow.tail).isEqualTo(tail)
        assertThat(arrow.head).isEqualTo(head)
    }

    @Test
    fun `validator rejects invalid dimensions and overflow`() {
        assertThat(LevelValidator.isValid(level(width = 0, height = 4))).isFalse()
        assertThat(LevelValidator.isValid(level(width = -2, height = 4))).isFalse()
        assertThat(LevelValidator.isValid(level(width = 4, height = 0))).isFalse()
        assertThat(LevelValidator.isValid(level(width = OVERFLOW_DIM, height = OVERFLOW_DIM))).isFalse()
        assertThrows(IllegalArgumentException::class.java) {
            LevelValidator.validate(level(width = 4, height = 4), minArrowLength = 0)
        }
    }

    @Test
    fun `validator rejects negative or duplicate ids and short arrows`() {
        val negId = level(arrows = listOf(Arrow(id = -1, cells = listOf(Cell(0, 0), Cell(1, 0)), dir = Dir.RIGHT)))
        assertThat(LevelValidator.validate(negId).errors.joinToString()).contains("must be >= 0")

        val dupId =
            level(
                arrows =
                    listOf(
                        Arrow(id = 1, cells = listOf(Cell(0, 0), Cell(1, 0)), dir = Dir.RIGHT),
                        Arrow(id = 1, cells = listOf(Cell(0, 1), Cell(1, 1)), dir = Dir.RIGHT),
                    ),
            )
        assertThat(LevelValidator.validate(dupId).errors.joinToString()).contains("Duplicate")

        val emptyCells = level(arrows = listOf(Arrow(id = 0, cells = emptyList(), dir = Dir.RIGHT)))
        assertThat(LevelValidator.isValid(emptyCells)).isFalse()

        val singleCell = level(arrows = listOf(Arrow(id = 0, cells = listOf(Cell(0, 0)), dir = Dir.RIGHT)))
        assertThat(LevelValidator.isValid(singleCell, minArrowLength = 1)).isTrue()
        assertThat(LevelValidator.isValid(singleCell, minArrowLength = 2)).isFalse()
    }

    @Test
    fun `validator rejects out of bounds, self overlap, cross overlap, non orthogonal, and dir mismatch`() {
        val outOfBounds =
            level(
                width = 3,
                height = 3,
                arrows = listOf(Arrow(id = 0, cells = listOf(Cell(2, 0), Cell(3, 0)), dir = Dir.RIGHT)),
            )
        assertThat(LevelValidator.isValid(outOfBounds)).isFalse()

        val selfOverlap =
            level(
                arrows = listOf(Arrow(id = 0, cells = listOf(Cell(0, 0), Cell(1, 0), Cell(0, 0)), dir = Dir.LEFT)),
            )
        assertThat(LevelValidator.validate(selfOverlap).errors.joinToString()).contains("overlaps itself")

        val crossOverlap =
            level(
                arrows =
                    listOf(
                        Arrow(id = 0, cells = listOf(Cell(0, 0), Cell(1, 0)), dir = Dir.RIGHT),
                        Arrow(id = 1, cells = listOf(Cell(1, 0), Cell(1, 1)), dir = Dir.DOWN),
                    ),
            )
        assertThat(LevelValidator.validate(crossOverlap).errors.joinToString()).contains("overlaps arrow 0")

        val diagonal =
            level(
                arrows = listOf(Arrow(id = 0, cells = listOf(Cell(0, 0), Cell(1, 1)), dir = Dir.RIGHT)),
            )
        assertThat(LevelValidator.validate(diagonal).errors.joinToString()).contains("orthogonal")

        val jump =
            level(
                arrows = listOf(Arrow(id = 0, cells = listOf(Cell(0, 0), Cell(2, 0)), dir = Dir.RIGHT)),
            )
        assertThat(LevelValidator.isValid(jump)).isFalse()

        val badDir =
            level(
                arrows = listOf(Arrow(id = 0, cells = listOf(Cell(0, 0), Cell(1, 0)), dir = Dir.UP)),
            )
        assertThat(LevelValidator.validate(badDir).errors.joinToString()).contains("head segment")
        assertThrows(IllegalArgumentException::class.java) {
            LevelValidator.requireValid(badDir)
        }
    }

    @Test
    fun `validator rejects empty arrows list`() {
        val emptyBoard = level(width = 4, height = 4, arrows = emptyList())
        val result = LevelValidator.validate(emptyBoard)
        assertThat(result.isValid).isFalse()
        assertThat(result.errors).containsExactly("Level must contain at least one arrow")
        assertThrows(IllegalArgumentException::class.java) {
            LevelValidator.requireValid(emptyBoard)
        }
        assertThrows(IllegalArgumentException::class.java) {
            GameState(emptyBoard)
        }
    }

    private fun level(
        width: Int = 4,
        height: Int = 4,
        arrows: List<Arrow> = emptyList(),
    ): Level =
        Level(
            id = "val-test",
            seed = 1L,
            width = width,
            height = height,
            arrows = arrows,
            meta =
                LevelMeta(
                    difficulty = 0f,
                    chainDepth = 0,
                    minFreeMoves = 0,
                    avgFreeMoves = 0f,
                    generatorVersion = 1,
                ),
        )

    private companion object {
        const val OVERFLOW_DIM: Int = 50_000
    }
}
