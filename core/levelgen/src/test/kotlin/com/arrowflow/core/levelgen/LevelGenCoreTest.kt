package com.arrowflow.core.levelgen

import com.arrowflow.core.engine.Arrow
import com.arrowflow.core.engine.Cell
import com.arrowflow.core.engine.Dir
import com.arrowflow.core.engine.EngineJson
import com.arrowflow.core.engine.GameState
import com.arrowflow.core.engine.Level
import com.arrowflow.core.engine.LevelMeta
import com.arrowflow.core.engine.LevelValidator
import com.arrowflow.core.engine.MoveResult
import com.arrowflow.core.engine.ReplayValidator
import com.arrowflow.core.engine.TapEvent
import com.google.common.collect.Range
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class LevelGenCoreTest {
    @Test
    fun `TutorialLevels 1 to 3 match v2 spec and solve with zero mistakes`() {
        val t1 = TutorialLevels.get(1)
        assertThat(t1.level.width).isEqualTo(4)
        assertThat(t1.level.height).isEqualTo(4)
        assertThat(t1.level.arrows).hasSize(3)

        val t2 = TutorialLevels.get(2)
        assertThat(t2.level.width).isEqualTo(4)
        assertThat(t2.level.height).isEqualTo(4)
        assertThat(t2.level.arrows).hasSize(4)
        assertThat(t2.level.meta.chainDepth).isAtLeast(3)

        val t3 = TutorialLevels.get(3)
        assertThat(t3.level.width).isEqualTo(5)
        assertThat(t3.level.height).isEqualTo(5)
        assertThat(t3.level.arrows).hasSize(5)

        for (entry in TutorialLevels.allGenerated()) {
            LevelValidator.requireValid(entry.level, minArrowLength = 2)
            val events =
                entry.solutionOrder.mapIndexed { idx, id ->
                    TapEvent(tMs = (idx + 1).toLong() * TAP_STEP_MS, arrowId = id)
                }
            val replay = ReplayValidator.replay(entry.level, events)
            assertThat(replay.won).isTrue()
            assertThat(replay.mistakes).isEqualTo(0)
        }

        assertThrows(IllegalArgumentException::class.java) {
            TutorialLevels.get(0)
        }
        assertThrows(IllegalArgumentException::class.java) {
            TutorialLevels.get(4)
        }
    }

    @Test
    fun `SawtoothCurve maps bands, boss spikes, and breathers cleanly`() {
        assertThat(SawtoothCurve.bandForLevel(1)).isEqualTo(DifficultyBand.TUTORIAL)
        assertThat(SawtoothCurve.bandForLevel(SawtoothCurve.TUTORIAL_MAX_LEVEL))
            .isEqualTo(DifficultyBand.TUTORIAL)
        assertThat(SawtoothCurve.bandForLevel(LEVEL_6)).isEqualTo(DifficultyBand.EASY)
        assertThat(SawtoothCurve.bandForLevel(SawtoothCurve.EASY_MAX_LEVEL)).isEqualTo(DifficultyBand.EASY)
        assertThat(SawtoothCurve.bandForLevel(LEVEL_41)).isEqualTo(DifficultyBand.MEDIUM)
        assertThat(SawtoothCurve.bandForLevel(SawtoothCurve.MEDIUM_MAX_LEVEL)).isEqualTo(DifficultyBand.MEDIUM)
        assertThat(SawtoothCurve.bandForLevel(LEVEL_151)).isEqualTo(DifficultyBand.HARD)
        assertThat(SawtoothCurve.bandForLevel(SawtoothCurve.HARD_MAX_LEVEL)).isEqualTo(DifficultyBand.HARD)
        assertThat(SawtoothCurve.bandForLevel(LEVEL_401)).isEqualTo(DifficultyBand.EXPERT)

        assertThat(SawtoothCurve.isBossLevel(10)).isTrue()
        assertThat(SawtoothCurve.isBossLevel(LEVEL_20)).isTrue()
        assertThat(SawtoothCurve.isBossLevel(LEVEL_15)).isFalse()
        assertThat(SawtoothCurve.isBreatherLevel(LEVEL_15)).isTrue()
        assertThat(SawtoothCurve.isBreatherLevel(LEVEL_25)).isTrue()

        assertThat(SawtoothCurve.targetFor(LEVEL_20)).isGreaterThan(SawtoothCurve.targetFor(LEVEL_15))
        assertThat(SawtoothCurve.targetFor(LEVEL_20)).isGreaterThan(SawtoothCurve.targetFor(LEVEL_21))

        assertThat(SawtoothCurve.isBossLevel(LEVEL_410)).isFalse()
        assertThat(SawtoothCurve.isBreatherLevel(LEVEL_410)).isTrue()
        assertThat(SawtoothCurve.targetFor(LEVEL_410)).isLessThan(SawtoothCurve.targetFor(LEVEL_409))
        assertThat(SawtoothCurve.targetFor(LEVEL_411)).isGreaterThan(SawtoothCurve.targetFor(LEVEL_410))

        assertThrows(IllegalArgumentException::class.java) {
            SawtoothCurve.bandForLevel(0)
        }
    }

    @Test
    fun `DifficultyScorer computes DAG depth, tail-excluded minFreeMoves, and valid range`() {
        val emptyLevel =
            Level(
                id = "empty",
                seed = 1L,
                width = 4,
                height = 4,
                arrows = emptyList(),
                meta = LevelMeta(0f, 0, 0, 0f, 1),
            )
        assertThat(DifficultyScorer.score(emptyLevel).difficulty).isEqualTo(0f)

        val chain = TutorialLevels.get(2).level
        val chainMetrics = DifficultyScorer.score(chain)
        assertThat(chainMetrics.chainDepth).isEqualTo(3)
        assertThat(chainMetrics.minFreeMoves).isAtLeast(2)
        assertThat(chainMetrics.difficulty).isIn(Range.closed(0f, MAX_D_SCORE))
    }

    @Test
    fun `AestheticsFilter layoutHash is ID-invariant and rejects unbalanced boards`() {
        val a0 = Arrow(id = 0, cells = listOf(Cell(0, 0), Cell(1, 0)), dir = Dir.RIGHT)
        val a1 = Arrow(id = 1, cells = listOf(Cell(2, 2), Cell(3, 2)), dir = Dir.RIGHT)
        val l1 =
            Level(
                id = "h1",
                seed = 1L,
                width = 4,
                height = 4,
                arrows = listOf(a0, a1),
                meta = LevelMeta(0f, 1, 1, 1f, 1),
            )
        val l2 = l1.copy(arrows = listOf(a1.copy(id = 0), a0.copy(id = 1)))
        assertThat(AestheticsFilter.layoutHash(l1)).isEqualTo(AestheticsFilter.layoutHash(l2))
        assertThat(AestheticsFilter.silhouetteKey(l1)).isEqualTo(AestheticsFilter.silhouetteKey(l2))

        val sparseSix =
            Level(
                id = "sparse",
                seed = 1L,
                width = BOARD_SIZE_6,
                height = BOARD_SIZE_6,
                arrows = listOf(a0, a1),
                meta = LevelMeta(0f, 1, 1, 1f, 1),
            )
        assertThat(AestheticsFilter.passes(sparseSix, SawtoothCurve.parametersFor(DifficultyBand.EASY))).isFalse()
    }

    @Test
    fun `BakedLevelCatalog loads 3 tutorials and 100 unique valid solvable baked levels`() {
        val tutorials = BakedLevelCatalog.loadTutorialLevels()
        assertThat(tutorials).hasSize(TutorialLevels.HAND_AUTHORED_COUNT)
        assertThat(tutorials).isEqualTo(TutorialLevels.allLevels())

        val pack = BakedLevelCatalog.loadBakedPack()
        val levels = BakedLevelCatalog.loadBakedLevels()
        assertThat(levels).hasSize(BakedLevelCatalog.BAKED_LEVEL_COUNT)

        val hashes = HashSet<Long>(levels.size)
        var prevSilhouette: String? = null
        pack.entries.forEachIndexed { idx, entry ->
            assertThat(entry.levelIndex).isEqualTo(idx + 1)
            LevelValidator.requireValid(entry.level, minArrowLength = 2)
            assertThat(hashes.add(AestheticsFilter.layoutHash(entry.level))).isTrue()
            val sil = AestheticsFilter.silhouetteKey(entry.level)
            assertThat(sil).isNotEqualTo(prevSilhouette)
            prevSilhouette = sil

            val state = GameState(entry.level)
            for (arrowId in entry.solutionOrder) {
                assertThat(state.tap(arrowId)).isEqualTo(MoveResult.Escaped)
            }
            assertThat(state.isWon()).isTrue()
            assertThat(state.mistakes).isEqualTo(0)
        }
    }

    @Test
    fun `BakedLevelCatalog rejects tampered level id or band`() {
        val pack = BakedLevelCatalog.loadBakedPack()
        val badIdPack =
            pack.copy(
                entries =
                    pack.entries.mapIndexed { idx, entry ->
                        if (idx == TAMPER_ENTRY_INDEX) {
                            entry.copy(level = entry.level.copy(id = "bogus-999"))
                        } else {
                            entry
                        }
                    },
            )
        assertThrows(IllegalArgumentException::class.java) {
            BakedLevelCatalog.decodeAndValidatePack(EngineJson.json.encodeToString(badIdPack))
        }

        val badBandPack =
            pack.copy(
                entries =
                    pack.entries.mapIndexed { idx, entry ->
                        if (idx == TAMPER_ENTRY_INDEX) {
                            entry.copy(band = DifficultyBand.EXPERT)
                        } else {
                            entry
                        }
                    },
            )
        assertThrows(IllegalArgumentException::class.java) {
            BakedLevelCatalog.decodeAndValidatePack(EngineJson.json.encodeToString(badBandPack))
        }
    }

    @Test
    fun `generator meets Medium under 50ms and Expert under 300ms latency budgets`() {
        repeat(WARMUP_RUNS) {
            LevelGenerator.generateFromSeed(it.toLong(), DifficultyBand.MEDIUM, "warm-m-$it")
            LevelGenerator.generateFromSeed(it.toLong(), DifficultyBand.EXPERT, "warm-e-$it")
        }

        val medTimes =
            List(SLA_SAMPLES) { idx ->
                val t0 = System.nanoTime()
                LevelGenerator.generateFromSeed(SEED_OFFSET + idx, DifficultyBand.MEDIUM, "sla-m-$idx")
                (System.nanoTime() - t0).toDouble() / NANOS_PER_MS
            }.sorted()
        val expTimes =
            List(SLA_SAMPLES) { idx ->
                val t0 = System.nanoTime()
                LevelGenerator.generateFromSeed(SEED_OFFSET + idx, DifficultyBand.EXPERT, "sla-e-$idx")
                (System.nanoTime() - t0).toDouble() / NANOS_PER_MS
            }.sorted()

        assertThat(medTimes.average()).isLessThan(MEDIUM_SLA_MS)
        assertThat(expTimes.average()).isLessThan(EXPERT_SLA_MS)
        assertThat(medTimes[(medTimes.size * P95_NUM) / P95_DEN]).isLessThan(MEDIUM_SLA_MS)
        assertThat(expTimes[(expTimes.size * P95_NUM) / P95_DEN]).isLessThan(EXPERT_SLA_MS)
    }

    private companion object {
        const val TAP_STEP_MS: Long = 200L
        const val LEVEL_6: Int = 6
        const val LEVEL_15: Int = 15
        const val LEVEL_20: Int = 20
        const val LEVEL_21: Int = 21
        const val LEVEL_25: Int = 25
        const val LEVEL_41: Int = 41
        const val LEVEL_151: Int = 151
        const val LEVEL_401: Int = 401
        const val LEVEL_409: Int = 409
        const val LEVEL_410: Int = 410
        const val LEVEL_411: Int = 411
        const val MAX_D_SCORE: Float = 100f
        const val BOARD_SIZE_6: Int = 6
        const val WARMUP_RUNS: Int = 3
        const val SLA_SAMPLES: Int = 25
        const val SEED_OFFSET: Long = 9001L
        const val NANOS_PER_MS: Double = 1_000_000.0
        const val MEDIUM_SLA_MS: Double = 50.0
        const val EXPERT_SLA_MS: Double = 300.0
        const val P95_NUM: Int = 95
        const val P95_DEN: Int = 100
        const val TAMPER_ENTRY_INDEX: Int = 49
    }
}
