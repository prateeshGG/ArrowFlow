package com.arrowflow.core.levelgen

import com.arrowflow.core.engine.Arrow
import com.arrowflow.core.engine.Cell
import com.arrowflow.core.engine.Dir
import com.arrowflow.core.engine.Level
import com.arrowflow.core.engine.LevelMeta
import com.arrowflow.core.engine.LevelValidator

/**
 * Hand-authored onboarding levels 1–3 aligned with UI Design Update v2 (`4x4` Tutorial 1
 * with 3 arrows) and `docs/decisions.md §2.2`.
 */
public object TutorialLevels {
    /** Total number of hand-authored tutorial levels (`1..3`). */
    public const val HAND_AUTHORED_COUNT: Int = 3

    private const val LEVEL_1_INDEX: Int = 1
    private const val LEVEL_2_INDEX: Int = 2
    private const val LEVEL_3_INDEX: Int = 3
    private const val BOARD_SIZE_4: Int = 4
    private const val BOARD_SIZE_5: Int = 5

    private val cachedEntries: List<GeneratedLevel> by lazy {
        listOf(
            buildLevel1(),
            buildLevel2(),
            buildLevel3(),
        )
    }

    /** Returns the hand-authored [GeneratedLevel] for 1-based [levelIndex] in `1..3`. */
    public fun get(levelIndex: Int): GeneratedLevel {
        require(levelIndex in LEVEL_1_INDEX..HAND_AUTHORED_COUNT) {
            "Hand-authored tutorial levelIndex must be in 1..$HAND_AUTHORED_COUNT, was $levelIndex"
        }
        return cachedEntries[levelIndex - 1]
    }

    /** Returns all 3 hand-authored tutorial [Level]s in campaign order. */
    public fun allLevels(): List<Level> = cachedEntries.map { it.level }

    /** Returns all 3 hand-authored [GeneratedLevel] entries with verified solution orders. */
    public fun allGenerated(): List<GeneratedLevel> = cachedEntries

    private fun buildLevel1(): GeneratedLevel {
        val arrows =
            listOf(
                Arrow(id = 0, cells = listOf(Cell(0, 0), Cell(1, 0)), dir = Dir.RIGHT),
                Arrow(id = 1, cells = listOf(Cell(1, 1), Cell(1, 2)), dir = Dir.DOWN),
                Arrow(id = 2, cells = listOf(Cell(2, 2), Cell(3, 2)), dir = Dir.RIGHT),
            )
        return finalizeTutorial(
            levelIndex = LEVEL_1_INDEX,
            size = BOARD_SIZE_4,
            arrows = arrows,
            solutionOrder = listOf(0, 1, 2),
        )
    }

    private fun buildLevel2(): GeneratedLevel {
        val arrows =
            listOf(
                Arrow(id = 0, cells = listOf(Cell(0, 1), Cell(1, 1)), dir = Dir.RIGHT),
                Arrow(id = 1, cells = listOf(Cell(2, 0), Cell(2, 1)), dir = Dir.DOWN),
                Arrow(id = 2, cells = listOf(Cell(2, 2), Cell(3, 2)), dir = Dir.RIGHT),
                Arrow(id = 3, cells = listOf(Cell(0, 3), Cell(1, 3)), dir = Dir.RIGHT),
            )
        return finalizeTutorial(
            levelIndex = LEVEL_2_INDEX,
            size = BOARD_SIZE_4,
            arrows = arrows,
            solutionOrder = listOf(2, 1, 0, 3),
        )
    }

    private fun buildLevel3(): GeneratedLevel {
        val arrows =
            listOf(
                Arrow(id = 0, cells = listOf(Cell(0, 0), Cell(1, 0), Cell(1, 1), Cell(2, 1)), dir = Dir.RIGHT),
                Arrow(id = 1, cells = listOf(Cell(3, 0), Cell(3, 1), Cell(3, 2)), dir = Dir.DOWN),
                Arrow(id = 2, cells = listOf(Cell(2, 3), Cell(3, 3), Cell(3, 4)), dir = Dir.DOWN),
                Arrow(id = 3, cells = listOf(Cell(0, 2), Cell(0, 3), Cell(1, 3)), dir = Dir.RIGHT),
                Arrow(id = 4, cells = listOf(Cell(4, 1), Cell(4, 2), Cell(4, 3)), dir = Dir.DOWN),
            )
        return finalizeTutorial(
            levelIndex = LEVEL_3_INDEX,
            size = BOARD_SIZE_5,
            arrows = arrows,
            solutionOrder = listOf(4, 2, 1, 0, 3),
        )
    }

    private fun finalizeTutorial(
        levelIndex: Int,
        size: Int,
        arrows: List<Arrow>,
        solutionOrder: List<Int>,
    ): GeneratedLevel {
        val seed = SeedHasher.campaignSeed(levelIndex)
        val draft =
            Level(
                id = "campaign-$levelIndex",
                seed = seed,
                width = size,
                height = size,
                arrows = arrows,
                meta = LevelMeta(0f, 0, 0, 0f, generatorVersion = 1),
            )
        LevelValidator.requireValid(draft, minArrowLength = 2)
        val metrics = DifficultyScorer.score(draft)
        val level =
            draft.copy(
                meta =
                    LevelMeta(
                        difficulty = metrics.difficulty,
                        chainDepth = metrics.chainDepth,
                        minFreeMoves = metrics.minFreeMoves,
                        avgFreeMoves = metrics.avgFreeMoves,
                        generatorVersion = 1,
                    ),
            )
        return GeneratedLevel(level = level, solutionOrder = solutionOrder, band = DifficultyBand.TUTORIAL)
    }
}
