package com.arrowflow.e2e.jvm.f07levelgen

import com.arrowflow.core.engine.Arrow
import com.arrowflow.core.engine.Cell
import com.arrowflow.core.engine.Dir
import com.arrowflow.core.engine.GameState
import com.arrowflow.core.engine.Level
import com.arrowflow.core.engine.LevelMeta
import com.arrowflow.core.engine.LevelValidator
import com.arrowflow.core.engine.MoveResult
import com.arrowflow.core.engine.ReplayValidator
import com.arrowflow.core.engine.TapEvent
import com.arrowflow.core.levelgen.DifficultyBand
import com.arrowflow.core.levelgen.DifficultyWeights
import com.arrowflow.core.levelgen.GeneratorConfig
import com.arrowflow.core.levelgen.LevelGenerator
import com.arrowflow.core.levelgen.SeedHasher
import com.arrowflow.tools.levelbake.GreedySolver
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class F07ReverseGeneratorTest {
    @Test
    fun `T1-F07-01 generateCampaignLevel is strictly deterministic for same levelIndex`() {
        val g1 = LevelGenerator.generateCampaignLevel(LEVEL_25)
        val g2 = LevelGenerator.generateCampaignLevel(LEVEL_25)
        assertThat(g1).isEqualTo(g2)
    }

    @Test
    fun `T1-F07-02 50 generated levels across all 5 bands solve cleanly by solutionOrder and GreedySolver`() {
        DifficultyBand.entries.forEach { band ->
            repeat(SAMPLES_PER_BAND_10) { i ->
                val seed = SeedHasher.attemptSeed(SEED_BASE, band.ordinal * SAMPLES_PER_BAND_10 + i)
                val gen = LevelGenerator.generateFromSeed(seed, band, "sol-$band-$i")
                val state = GameState(gen.level)
                assertThat(gen.solutionOrder).hasSize(gen.level.arrows.size)
                gen.solutionOrder.forEach { arrowId ->
                    assertThat(state.tap(arrowId)).isEqualTo(MoveResult.Escaped)
                }
                assertThat(state.isWon()).isTrue()
                assertThat(state.mistakes).isEqualTo(0)

                val greedy = GreedySolver.solve(gen.level)
                assertThat(greedy.solved).isTrue()
                assertThat(greedy.mistakes).isEqualTo(0)
            }
        }
    }

    @Test
    fun `T1-F07-03 20 medium and hard levels have zero overlaps in-bounds cells and target fill`() {
        val mediumAndHard = listOf(DifficultyBand.MEDIUM, DifficultyBand.HARD)
        mediumAndHard.forEach { band ->
            repeat(SAMPLES_PER_BAND_10) { i ->
                val seed = SeedHasher.attemptSeed(SEED_DENSITY_BASE, band.ordinal * SAMPLES_PER_BAND_10 + i)
                val level = LevelGenerator.generateFromSeed(seed, band, "dens-$band-$i").level
                assertThat(LevelValidator.isValid(level, minArrowLength = 2)).isTrue()
                val occupied = level.arrows.flatMap { it.cells }
                assertThat(occupied.toSet()).hasSize(occupied.size)
                occupied.forEach { cell ->
                    assertThat(cell.x in 0 until level.width).isTrue()
                    assertThat(cell.y in 0 until level.height).isTrue()
                }
                val fillRatio = occupied.size.toFloat() / (level.width * level.height).toFloat()
                assertThat(fillRatio).isAtLeast(MIN_FILL_RATIO)
                assertThat(fillRatio).isAtMost(MAX_FILL_RATIO)
            }
        }
    }

    @Test
    fun `T1-F07-04 hard and expert campaign levels achieve non-trivial chainDepth at least 3`() {
        val hard200 = LevelGenerator.generateCampaignLevel(LEVEL_200).level
        val expert450 = LevelGenerator.generateCampaignLevel(LEVEL_450).level
        assertThat(hard200.meta.chainDepth).isAtLeast(3)
        assertThat(expert450.meta.chainDepth).isAtLeast(3)
    }

    @Test
    fun `T1-F07-05 generatorVersion config tags generated LevelMeta`() {
        val config = GeneratorConfig(generatorVersion = 1)
        val generated = LevelGenerator.generateFromSeed(SEED_777, DifficultyBand.MEDIUM, "m-777", config)
        assertThat(generated.level.meta.generatorVersion).isEqualTo(1)
        assertThat(generated.band).isEqualTo(DifficultyBand.MEDIUM)
    }

    @Test
    fun `T2-F07-01 extreme target weights exhaust attempts gracefully and return valid solvable level`() {
        val extremeConfig =
            GeneratorConfig(
                weights =
                    DifficultyWeights(
                        chainDepth = EXTREME_WEIGHT,
                        minFreeMoves = EXTREME_WEIGHT,
                        avgFreeMoves = 0f,
                        trapScore = 0f,
                        arrowCount = 0f,
                        density = 0f,
                    ),
                generatorVersion = 1,
            )
        val gen = LevelGenerator.generateFromSeed(SEED_777, DifficultyBand.MEDIUM, "fallback-med", extremeConfig)
        val taps = gen.solutionOrder.mapIndexed { idx, id -> TapEvent((idx + 1) * TAP_STEP_MS, id) }
        val replay = ReplayValidator.replay(gen.level, taps)
        assertThat(replay.won).isTrue()
        assertThat(replay.mistakes).isEqualTo(0)
    }

    @Test
    fun `T2-F07-02 minimum tutorial generation and 3x3 board validate and solve via GreedySolver`() {
        val tut4 = LevelGenerator.generateCampaignLevel(4)
        assertThat(tut4.band).isEqualTo(DifficultyBand.TUTORIAL)
        assertThat(tut4.level.width in 4..FIVE).isTrue()
        assertThat(GreedySolver.solve(tut4.level).solved).isTrue()

        val mini3x3 =
            Level(
                id = "mini-3x3",
                seed = 3L,
                width = 3,
                height = 3,
                arrows =
                    listOf(
                        Arrow(1, listOf(Cell(0, 0), Cell(1, 0)), Dir.RIGHT),
                        Arrow(2, listOf(Cell(2, 1), Cell(2, 0)), Dir.UP),
                        Arrow(3, listOf(Cell(1, 2), Cell(0, 2)), Dir.LEFT),
                    ),
                meta = LevelMeta(10f, 2, 1, 2f, 1),
            )
        assertThat(LevelValidator.isValid(mini3x3, minArrowLength = 2)).isTrue()
        assertThat(GreedySolver.solve(mini3x3).solved).isTrue()
    }

    @Test
    fun `T2-F07-03 10 expert high-density boards are 100 percent solvable with zero overlaps`() {
        repeat(SAMPLES_PER_BAND_10) { i ->
            val seed = SeedHasher.attemptSeed(SEED_EXPERT_BASE, i)
            val gen = LevelGenerator.generateFromSeed(seed, DifficultyBand.EXPERT, "exp-$i")
            assertThat(gen.band).isEqualTo(DifficultyBand.EXPERT)
            assertThat(LevelValidator.isValid(gen.level, minArrowLength = 2)).isTrue()
            assertThat(GreedySolver.verifyStoredSolution(gen.level, gen.solutionOrder)).isTrue()
            assertThat(GreedySolver.solve(gen.level).solved).isTrue()
        }
    }

    @Test
    fun `T2-F07-04 non-positive campaign levelIndex throws IllegalArgumentException`() {
        assertThrows<IllegalArgumentException> { LevelGenerator.generateCampaignLevel(0) }
        assertThrows<IllegalArgumentException> { LevelGenerator.generateCampaignLevel(-1) }
    }

    @Test
    fun `T2-F07-05 v1 campaign level 25 output remains bit-for-bit frozen across calls`() {
        val first = LevelGenerator.generateCampaignLevel(LEVEL_25, GeneratorConfig(generatorVersion = 1))
        val second = LevelGenerator.generateCampaignLevel(LEVEL_25, GeneratorConfig(generatorVersion = 1))
        assertThat(first.level).isEqualTo(second.level)
        assertThat(first.solutionOrder).isEqualTo(second.solutionOrder)
        assertThat(first.level.seed).isEqualTo(SeedHasher.campaignSeed(LEVEL_25, 1))
    }

    private companion object {
        private const val LEVEL_25 = 25
        private const val LEVEL_200 = 200
        private const val LEVEL_450 = 450
        private const val SAMPLES_PER_BAND_10 = 10
        private const val FIVE = 5
        private const val SEED_777 = 777L
        private const val SEED_BASE = 10_001L
        private const val SEED_DENSITY_BASE = 20_002L
        private const val SEED_EXPERT_BASE = 30_003L
        private const val MIN_FILL_RATIO = 0.55f
        private const val MAX_FILL_RATIO = 0.82f
        private const val EXTREME_WEIGHT = 10f
        private const val TAP_STEP_MS = 200L
    }
}
