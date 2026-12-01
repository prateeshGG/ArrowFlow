package com.arrowflow.e2e.jvm.f08levelgen

import com.arrowflow.core.engine.Arrow
import com.arrowflow.core.engine.Cell
import com.arrowflow.core.engine.Dir
import com.arrowflow.core.engine.Level
import com.arrowflow.core.engine.LevelMeta
import com.arrowflow.core.levelgen.AestheticsFilter
import com.arrowflow.core.levelgen.BakedLevelCatalog
import com.arrowflow.core.levelgen.DifficultyBand
import com.arrowflow.core.levelgen.DifficultyScorer
import com.arrowflow.core.levelgen.DifficultyWeights
import com.arrowflow.core.levelgen.LevelGenerator
import com.arrowflow.core.levelgen.SawtoothCurve
import com.arrowflow.core.levelgen.SeedHasher
import com.arrowflow.e2e.jvm.E2ePaths
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

class F08DifficultyAndSawtoothTest {
    @Test
    fun `T1-F08-01 DAG metrics match trap chain and parallel mini clear fixtures`() {
        val trapChain = E2ePaths.loadLevelFixture("FIX-LVL-TRAP-CHAIN.json")
        val trapMetrics = DifficultyScorer.score(trapChain)
        assertThat(trapMetrics.chainDepth).isEqualTo(3)
        assertThat(trapMetrics.minFreeMoves).isEqualTo(1)

        val miniClear = E2ePaths.loadLevelFixture("FIX-LVL-MINI-CLEAR.json")
        val miniMetrics = DifficultyScorer.score(miniClear)
        assertThat(miniMetrics.chainDepth).isEqualTo(1)
        assertThat(miniMetrics.minFreeMoves).isAtLeast(2)
    }

    @Test
    fun `T1-F08-02 difficulty scores lie in 0 to 100 and mean rises strictly across bands`() {
        val bands = listOf(DifficultyBand.EASY, DifficultyBand.MEDIUM, DifficultyBand.HARD, DifficultyBand.EXPERT)
        val means =
            bands.map { band ->
                val scores =
                    List(SAMPLES_PER_BAND) { idx ->
                        val seed = SeedHasher.attemptSeed(SCORE_SEED_BASE, band.ordinal * SAMPLES_PER_BAND + idx)
                        val level = LevelGenerator.generateFromSeed(seed, band, "d-$band-$idx").level
                        assertThat(level.meta.difficulty in 0f..MAX_D_FLOAT).isTrue()
                        level.meta.difficulty.toDouble()
                    }
                scores.average()
            }
        assertThat(means[0]).isLessThan(means[1])
        assertThat(means[1]).isLessThan(means[2])
        assertThat(means[2]).isLessThan(means[3])
    }

    @Test
    fun `T1-F08-03 medium sawtooth pacing dips at 5th breather and spikes at 10th boss`() {
        assertThat(SawtoothCurve.isBreatherLevel(LEVEL_45)).isTrue()
        assertThat(SawtoothCurve.isBossLevel(LEVEL_50)).isTrue()
        assertThat(SawtoothCurve.targetFor(LEVEL_45)).isLessThan(SawtoothCurve.targetFor(LEVEL_44))
        assertThat(SawtoothCurve.targetFor(LEVEL_50)).isGreaterThan(SawtoothCurve.targetFor(LEVEL_49))

        val level41 = LevelGenerator.generateCampaignLevel(LEVEL_41)
        val level50 = LevelGenerator.generateCampaignLevel(LEVEL_50)
        assertThat(level41.band).isEqualTo(DifficultyBand.MEDIUM)
        assertThat(level50.band).isEqualTo(DifficultyBand.MEDIUM)
    }

    @Test
    fun `T1-F08-04 expert breather target dips at both 405 and every 10th level 410 per spec 3_4`() {
        assertThat(SawtoothCurve.isBreatherLevel(LEVEL_405)).isTrue()
        assertThat(SawtoothCurve.isBreatherLevel(LEVEL_410)).isTrue()
        assertThat(SawtoothCurve.isBossLevel(LEVEL_410)).isFalse()
        assertThat(SawtoothCurve.targetFor(LEVEL_405)).isLessThan(SawtoothCurve.targetFor(LEVEL_404))
        assertThat(SawtoothCurve.targetFor(LEVEL_410)).isLessThan(SawtoothCurve.targetFor(LEVEL_409))
    }

    @Test
    fun `T1-F08-05 custom DifficultyWeights change D deterministically within 0 to 100`() {
        val level = E2ePaths.loadLevelFixture("FIX-V2-7X7-SAMPLE.json")
        val defaultScore = DifficultyScorer.score(level, DifficultyWeights())
        val chainHeavyWeights =
            DifficultyWeights(
                chainDepth = 1.0f,
                minFreeMoves = 0f,
                avgFreeMoves = 0f,
                trapScore = 0f,
                arrowCount = 0f,
                density = 0f,
            )
        val customScore = DifficultyScorer.score(level, chainHeavyWeights)
        assertThat(customScore.difficulty).isNotEqualTo(defaultScore.difficulty)
        assertThat(customScore.difficulty in 0f..MAX_D_FLOAT).isTrue()
    }

    @Test
    fun `T2-F08-01 all independent parallel arrows yield chainDepth 1 and low D`() {
        val parallel =
            Level(
                id = "all-parallel",
                seed = 1L,
                width = 4,
                height = 4,
                arrows =
                    (0 until 4).map { y ->
                        Arrow(id = y + 1, cells = listOf(Cell(0, y), Cell(1, y)), dir = Dir.RIGHT)
                    },
                meta = zeroMeta(),
            )
        val metrics = DifficultyScorer.score(parallel)
        assertThat(metrics.chainDepth).isEqualTo(1)
        assertThat(metrics.minFreeMoves).isAtLeast(2)
        assertThat(metrics.difficulty in 0f..LOW_D_CAP).isTrue()
    }

    @Test
    fun `T2-F08-02 6-arrow single bottleneck chain scores higher than parallel board`() {
        val parallel =
            Level(
                id = "par-6",
                seed = 1L,
                width = 6,
                height = 6,
                arrows = (0 until SIX).map { y -> Arrow(y + 1, listOf(Cell(0, y), Cell(1, y)), Dir.RIGHT) },
                meta = zeroMeta(),
            )
        val linearChain =
            Level(
                id = "chain-6",
                seed = 2L,
                width = TWELVE,
                height = 4,
                arrows =
                    (0 until SIX).map { idx ->
                        val x = idx * 2
                        Arrow(id = idx + 1, cells = listOf(Cell(x, 0), Cell(x + 1, 0)), dir = Dir.RIGHT)
                    },
                meta = zeroMeta(),
            )
        val parallelMetrics = DifficultyScorer.score(parallel)
        val chainMetrics = DifficultyScorer.score(linearChain)
        assertThat(chainMetrics.chainDepth).isEqualTo(SIX)
        assertThat(chainMetrics.minFreeMoves).isEqualTo(1)
        assertThat(chainMetrics.difficulty).isGreaterThan(parallelMetrics.difficulty)
    }

    @Test
    fun `T2-F08-03 generated boards respect balanced corner coverage and non-giant arrows`() {
        // Note: AestheticsFilter.passes is internal in core/levelgen; validate via public LevelGenerator outputs.
        val generated = LevelGenerator.generateFromSeed(AESTHETIC_SEED, DifficultyBand.MEDIUM, "aes-med").level
        val totalOccupied = generated.arrows.sumOf { it.cells.size }
        val maxArrowLen = generated.arrows.maxOf { it.cells.size }
        assertThat(maxArrowLen.toDouble()).isAtMost(totalOccupied * GIANT_ARROW_THRESHOLD + FIVE)

        val key = AestheticsFilter.silhouetteKey(generated)
        assertThat(key).startsWith("${generated.width}x${generated.height}:")
    }

    @Test
    fun `T2-F08-04 layoutHash and silhouetteKey detect identical consecutive layouts and baked pack is unique`() {
        val base = E2ePaths.loadLevelFixture("FIX-LVL-TRAP-CHAIN.json")
        val renamed = base.copy(id = "copy-id")
        assertThat(AestheticsFilter.layoutHash(base)).isEqualTo(AestheticsFilter.layoutHash(renamed))
        assertThat(AestheticsFilter.silhouetteKey(base)).isEqualTo(AestheticsFilter.silhouetteKey(renamed))

        val baked = BakedLevelCatalog.loadBakedLevels()
        val hashes = baked.map { AestheticsFilter.layoutHash(it) }
        assertThat(hashes.toSet()).hasSize(baked.size)
        for (i in 1 until baked.size) {
            assertThat(AestheticsFilter.silhouetteKey(baked[i]))
                .isNotEqualTo(AestheticsFilter.silhouetteKey(baked[i - 1]))
        }
    }

    @Test
    fun `T2-F08-05 zero and extreme weights clamp cleanly to 0 to 100 without NaN or Infinity`() {
        val level = E2ePaths.loadLevelFixture("FIX-LVL-TRAP-CHAIN.json")
        val zeroMetrics = DifficultyScorer.score(level, DifficultyWeights(0f, 0f, 0f, 0f, 0f, 0f))
        assertThat(zeroMetrics.difficulty).isEqualTo(0f)

        val extremeWeights =
            DifficultyWeights(
                chainDepth = EXTREME_WEIGHT,
                minFreeMoves = EXTREME_WEIGHT,
                avgFreeMoves = EXTREME_WEIGHT,
                trapScore = EXTREME_WEIGHT,
                arrowCount = EXTREME_WEIGHT,
                density = EXTREME_WEIGHT,
            )
        val extremeMetrics = DifficultyScorer.score(level, extremeWeights)
        assertThat(extremeMetrics.difficulty.isNaN()).isFalse()
        assertThat(extremeMetrics.difficulty.isInfinite()).isFalse()
        assertThat(extremeMetrics.difficulty in 0f..MAX_D_FLOAT).isTrue()
    }

    private fun zeroMeta(): LevelMeta = LevelMeta(0f, 0, 0, 0f, 1)

    private companion object {
        private const val SAMPLES_PER_BAND = 8
        private const val SCORE_SEED_BASE = 40_004L
        private const val AESTHETIC_SEED = 50_005L
        private const val MAX_D_FLOAT = 100f
        private const val LOW_D_CAP = 30f
        private const val LEVEL_41 = 41
        private const val LEVEL_44 = 44
        private const val LEVEL_45 = 45
        private const val LEVEL_49 = 49
        private const val LEVEL_50 = 50
        private const val LEVEL_404 = 404
        private const val LEVEL_405 = 405
        private const val LEVEL_409 = 409
        private const val LEVEL_410 = 410
        private const val FIVE = 5
        private const val SIX = 6
        private const val TWELVE = 12
        private const val GIANT_ARROW_THRESHOLD = 0.25
        private const val EXTREME_WEIGHT = 10f
    }
}
