package com.arrowflow.e2e.jvm.tier3

import com.arrowflow.core.engine.EngineJson
import com.arrowflow.core.engine.GameState
import com.arrowflow.core.engine.MoveResult
import com.arrowflow.core.engine.ReplayValidator
import com.arrowflow.core.engine.TapEvent
import com.arrowflow.core.levelgen.BakedLevelCatalog
import com.arrowflow.core.levelgen.DifficultyBand
import com.arrowflow.core.levelgen.DifficultyWeights
import com.arrowflow.core.levelgen.GeneratorConfig
import com.arrowflow.core.levelgen.LevelGenerator
import com.arrowflow.core.levelgen.SawtoothCurve
import com.arrowflow.core.levelgen.SeedHasher
import com.arrowflow.tools.levelbake.GreedySolver
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

class Tier3JvmPairwiseTest {
    @Test
    fun `T3-02 levels 101 to 150 solve 50 of 50 via solutionOrder and GreedySolver with sawtooth pacing`() {
        for (levelIndex in LEVEL_101..LEVEL_150) {
            val gen = LevelGenerator.generateCampaignLevel(levelIndex)
            assertThat(gen.band).isEqualTo(DifficultyBand.MEDIUM)
            assertThat(GreedySolver.verifyStoredSolution(gen.level, gen.solutionOrder)).isTrue()
            val greedy = GreedySolver.solve(gen.level)
            assertThat(greedy.solved).isTrue()
            assertThat(greedy.mistakes).isEqualTo(0)

            if (levelIndex % TEN == FIVE) {
                assertThat(SawtoothCurve.targetFor(levelIndex))
                    .isLessThan(SawtoothCurve.targetFor(levelIndex - 1))
            }
            if (levelIndex % TEN == 0) {
                assertThat(SawtoothCurve.targetFor(levelIndex))
                    .isGreaterThan(SawtoothCurve.targetFor(levelIndex - 1))
            }
        }
    }

    @Test
    fun `F05 plus F07 daily seed deterministically replays to identical hash across runs`() {
        val seed = SeedHasher.dailySeed("2026-12-01", "daily-e2e-salt")
        val g1 = LevelGenerator.generateFromSeed(seed, DifficultyBand.HARD, "daily-2026-12-01")
        val g2 = LevelGenerator.generateFromSeed(seed, DifficultyBand.HARD, "daily-2026-12-01")
        assertThat(g1).isEqualTo(g2)

        val taps = g1.solutionOrder.mapIndexed { idx, id -> TapEvent((idx + 1) * TAP_GAP_MS, id) }
        val r1 = ReplayValidator.replay(g1.level, taps)
        val r2 = ReplayValidator.replay(g2.level, taps)
        assertThat(r1).isEqualTo(r2)
        assertThat(r1.won).isTrue()
        assertThat(r1.stars).isEqualTo(3)
    }

    @Test
    fun `F02 plus F04 plus F05 snapshot undo and replay stay consistent`() {
        val gen = LevelGenerator.generateFromSeed(SEED_COMBO, DifficultyBand.EASY, "combo-e2e")
        val state = GameState(gen.level)
        val firstId = gen.solutionOrder.first()
        val blockedId =
            gen.level.arrows
                .firstOrNull { it.id !in state.removable() }
                ?.id

        assertThat(state.tap(firstId)).isEqualTo(MoveResult.Escaped)
        if (blockedId != null) {
            assertThat(state.tap(blockedId)).isInstanceOf(MoveResult.Blocked::class.java)
        }
        assertThat(state.undo()).isTrue()

        val encodedSnap = EngineJson.encodeSnapshot(state.snapshot())
        val restored = GameState.fromSnapshot(gen.level, EngineJson.decodeSnapshot(encodedSnap))
        gen.solutionOrder.forEach { id ->
            assertThat(restored.tap(id)).isEqualTo(MoveResult.Escaped)
        }
        assertThat(restored.isWon()).isTrue()
        val expectedStars = if (blockedId != null) 2 else 3
        assertThat(restored.stars()).isEqualTo(expectedStars)
    }

    @Test
    fun `F06 plus F08 plus F09 custom weights alter procedural generation without mutating baked pack`() {
        val bakedBefore = BakedLevelCatalog.loadBakedLevels()[FORTY_NINE]
        val v2Weights =
            DifficultyWeights(
                chainDepth = 0.6f,
                minFreeMoves = 0.2f,
                avgFreeMoves = 0.1f,
                trapScore = 0.1f,
                arrowCount = 0f,
                density = 0f,
            )
        val procedural150 = LevelGenerator.generateCampaignLevel(LEVEL_150, GeneratorConfig(weights = v2Weights))
        val default150 = LevelGenerator.generateCampaignLevel(LEVEL_150, GeneratorConfig())
        val bakedAfter = BakedLevelCatalog.loadBakedLevels()[FORTY_NINE]

        assertThat(bakedAfter).isEqualTo(bakedBefore)
        assertThat(procedural150.level.meta.difficulty).isNotEqualTo(default150.level.meta.difficulty)
    }

    private companion object {
        private const val LEVEL_101 = 101
        private const val LEVEL_150 = 150
        private const val TEN = 10
        private const val FIVE = 5
        private const val FORTY_NINE = 49
        private const val TAP_GAP_MS = 200L
        private const val SEED_COMBO = 88_088L
    }
}
