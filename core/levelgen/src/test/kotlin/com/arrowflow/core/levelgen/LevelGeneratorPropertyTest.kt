package com.arrowflow.core.levelgen

import com.arrowflow.core.engine.Dir
import com.arrowflow.core.engine.GameState
import com.arrowflow.core.engine.LevelValidator
import com.arrowflow.core.engine.MoveResult
import com.arrowflow.core.engine.ReplayValidator
import com.arrowflow.core.engine.TapEvent
import com.google.common.truth.Truth.assertThat
import net.jqwik.api.ForAll
import net.jqwik.api.Property

class LevelGeneratorPropertyTest {
    @Property(tries = FUZZ_TRIES)
    fun hundredKSeedsGenerateValidSolvableLevels(
        @ForAll seed: Long,
    ) {
        val band = bandForSeed(seed)
        val generated = LevelGenerator.generateFromSeed(seed, band, "prop-$seed")
        assertGeneratedInvariants(generated)

        if ((seed and DETERMINISM_MASK) == 0L) {
            val repeated = LevelGenerator.generateFromSeed(seed, band, "prop-$seed")
            assertThat(repeated).isEqualTo(generated)
        }
    }

    @Property(tries = HARD_EXPERT_TRIES)
    fun hardSeedsSatisfyV2Invariants(
        @ForAll seed: Long,
    ) {
        val generated = LevelGenerator.generateFromSeed(seed, DifficultyBand.HARD, "hard-$seed")
        assertGeneratedInvariants(generated)
    }

    @Property(tries = HARD_EXPERT_TRIES)
    fun expertSeedsSatisfyV2Invariants(
        @ForAll seed: Long,
    ) {
        val generated = LevelGenerator.generateFromSeed(seed, DifficultyBand.EXPERT, "expert-$seed")
        assertGeneratedInvariants(generated)
    }

    private fun assertGeneratedInvariants(generated: GeneratedLevel) {
        val level = generated.level
        LevelValidator.requireValid(level, minArrowLength = 2)

        val occupied = HashSet<Int>(level.width * level.height)
        for (arrow in level.arrows) {
            assertThat(arrow.cells.size).isAtLeast(2)
            for (i in arrow.cells.indices) {
                val cell = arrow.cells[i]
                assertThat(cell.x).isIn(0 until level.width)
                assertThat(cell.y).isIn(0 until level.height)
                assertThat(occupied.add(cell.y * level.width + cell.x)).isTrue()
                if (i > 0) {
                    val prev = arrow.cells[i - 1]
                    assertThat(Dir.fromDelta(cell.x - prev.x, cell.y - prev.y)).isNotNull()
                }
            }
            val prev = arrow.cells[arrow.cells.size - 2]
            val head = arrow.cells.last()
            assertThat(Dir.fromDelta(head.x - prev.x, head.y - prev.y)).isEqualTo(arrow.dir)
        }

        val events =
            generated.solutionOrder.mapIndexed { idx, arrowId ->
                TapEvent(tMs = (idx + 1).toLong() * TAP_INTERVAL_MS, arrowId = arrowId)
            }
        val replay = ReplayValidator.replay(level, events)
        assertThat(replay.won).isTrue()
        assertThat(replay.lost).isFalse()
        assertThat(replay.mistakes).isEqualTo(0)

        val greedyState = GameState(level)
        while (!greedyState.isWon()) {
            val nextId = greedyState.removable().firstOrNull()
            assertThat(nextId).isNotNull()
            assertThat(greedyState.tap(nextId!!)).isEqualTo(MoveResult.Escaped)
        }
        assertThat(greedyState.mistakes).isEqualTo(0)
    }

    private fun bandForSeed(seed: Long): DifficultyBand {
        val bucket = ((seed ushr 1) % PCT_BASE).toInt()
        return when {
            bucket < TUTORIAL_CUTOFF -> DifficultyBand.TUTORIAL
            bucket < EASY_CUTOFF -> DifficultyBand.EASY
            bucket < MEDIUM_CUTOFF -> DifficultyBand.MEDIUM
            bucket < HARD_CUTOFF -> DifficultyBand.HARD
            else -> DifficultyBand.EXPERT
        }
    }

    private companion object {
        const val FUZZ_TRIES: Int = 100_000
        const val HARD_EXPERT_TRIES: Int = 100
        const val DETERMINISM_MASK: Long = 0x1FFL
        const val TAP_INTERVAL_MS: Long = 150L
        const val PCT_BASE: Long = 100L
        const val TUTORIAL_CUTOFF: Int = 30
        const val EASY_CUTOFF: Int = 70
        const val MEDIUM_CUTOFF: Int = 96
        const val HARD_CUTOFF: Int = 99
    }
}
