package com.arrowflow.e2e.jvm.f09levelbake

import com.arrowflow.core.engine.EngineJson
import com.arrowflow.core.engine.GameState
import com.arrowflow.core.engine.MoveResult
import com.arrowflow.core.levelgen.BakedLevelCatalog
import com.arrowflow.core.levelgen.BakedLevelPack
import com.arrowflow.core.levelgen.DifficultyBand
import com.arrowflow.core.levelgen.LevelGenerator
import com.arrowflow.core.levelgen.SeedHasher
import com.arrowflow.e2e.jvm.E2ePaths
import com.arrowflow.tools.levelbake.GreedySolver
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.util.concurrent.TimeUnit

class F09BakedPackAndLevelBakeCliTest {
    @Test
    fun `T1-F09-01 BakedLevelCatalog loads 3 tutorials and 100 solvable baked levels`() {
        val tutorials = BakedLevelCatalog.loadTutorialLevels()
        val pack = BakedLevelCatalog.loadBakedPack()
        assertThat(tutorials).hasSize(3)
        assertThat(pack.entries).hasSize(BAKED_COUNT)

        pack.entries.forEachIndexed { idx, entry ->
            assertThat(entry.levelIndex).isEqualTo(idx + 1)
            assertThat(GreedySolver.verifyStoredSolution(entry.level, entry.solutionOrder)).isTrue()
            val greedy = GreedySolver.solve(entry.level)
            assertThat(greedy.solved).isTrue()
            assertThat(greedy.mistakes).isEqualTo(0)

            val state = GameState(entry.level)
            entry.solutionOrder.forEach { id ->
                assertThat(state.tap(id)).isEqualTo(MoveResult.Escaped)
            }
            assertThat(state.isWon()).isTrue()
        }
    }

    @Test
    fun `T1-F09-02 levelbake CLI bake and verify subprocesses pass on 100 baked levels`(
        @TempDir tempDir: File,
    ) {
        val outPack = File(tempDir, "baked.json")
        val bakeRes = runCli("bake", "--out", outPack.absolutePath)
        assertThat(bakeRes.exitCode).isEqualTo(0)
        assertThat(bakeRes.stdout).contains("Baked 100 levels")
        assertThat(outPack.exists()).isTrue()

        val verifyRes = runCli("verify", "--in", outPack.absolutePath)
        assertThat(verifyRes.exitCode).isEqualTo(0)
        assertThat(verifyRes.stdout).contains("Verified 100 baked levels")
    }

    @Test
    fun `T1-F09-03 levelbake CLI fuzz subprocess passes across seeded levels`() {
        val fuzzRes = runCli("fuzz", "--seeds", FUZZ_SUBPROCESS_SEEDS.toString())
        assertThat(fuzzRes.exitCode).isEqualTo(0)
        assertThat(fuzzRes.stdout).contains("Fuzz verified $FUZZ_SUBPROCESS_SEEDS seeds")
    }

    @Test
    fun `T1-F09-04 levelbake CLI calibrate generates 5-band histogram report and committed report has 1000 per band`(
        @TempDir tempDir: File,
    ) {
        val outReport = File(tempDir, "cal_report.md")
        val calRes =
            runCli(
                "calibrate",
                "--per-band",
                CAL_PER_BAND_SUBPROCESS.toString(),
                "--report",
                outReport.absolutePath,
            )
        assertThat(calRes.exitCode).isEqualTo(0)
        assertThat(outReport.exists()).isTrue()
        val generatedMd = outReport.readText(Charsets.UTF_8)
        DifficultyBand.entries.forEach { band ->
            assertThat(generatedMd).contains("### ${band.name} (`n=$CAL_PER_BAND_SUBPROCESS`)")
        }

        val committedReport = File(E2ePaths.repoRoot(), "docs/levelbake_calibration_report.md").readText(Charsets.UTF_8)
        DifficultyBand.entries.forEach { band ->
            assertThat(committedReport).contains("### ${band.name} (`n=$COMMITTED_PER_BAND`)")
        }
        assertThat(committedReport).contains("PASS (<50ms)")
        assertThat(committedReport).contains("PASS (<300ms)")
    }

    @Test
    fun `T1-F09-05 and T2-F09-05 Medium p95 under 50ms and Expert p95 under 300ms while 1ms fails`() {
        // Warmup
        LevelGenerator.generateFromSeed(1L, DifficultyBand.MEDIUM, "warm-m")
        LevelGenerator.generateFromSeed(1L, DifficultyBand.EXPERT, "warm-e")

        val medTimes =
            DoubleArray(PERF_SAMPLE_COUNT) { idx ->
                val t0 = System.nanoTime()
                LevelGenerator.generateFromSeed(
                    seed = SeedHasher.attemptSeed(PERF_SEED_BASE, idx),
                    band = DifficultyBand.MEDIUM,
                    id = "pm-$idx",
                )
                (System.nanoTime() - t0).toDouble() / NANOS_PER_MS
            }.sortedArray()
        val expTimes =
            DoubleArray(PERF_SAMPLE_COUNT) { idx ->
                val t0 = System.nanoTime()
                LevelGenerator.generateFromSeed(
                    seed = SeedHasher.attemptSeed(PERF_SEED_BASE, idx),
                    band = DifficultyBand.EXPERT,
                    id = "pe-$idx",
                )
                (System.nanoTime() - t0).toDouble() / NANOS_PER_MS
            }.sortedArray()

        val medP95 = medTimes[((PERF_SAMPLE_COUNT - 1) * P95_RATIO).toInt()]
        val expP95 = expTimes[((PERF_SAMPLE_COUNT - 1) * P95_RATIO).toInt()]
        assertThat(medP95).isLessThan(MEDIUM_SLA_MS)
        assertThat(expP95).isLessThan(EXPERT_SLA_MS)
        assertThat(expP95).isGreaterThan(IMPOSSIBLE_1MS_BUDGET)
    }

    @Test
    fun `T2-F09-01 invalid CLI flags and unknown commands return non-zero exit code with stderr`() {
        val unknownFlag = runCli("verify", "--unknown-flag", "x")
        assertThat(unknownFlag.exitCode).isNotEqualTo(0)
        assertThat(unknownFlag.stderr).isNotEmpty()

        val missingValue = runCli("verify", "--in")
        assertThat(missingValue.exitCode).isNotEqualTo(0)
        assertThat(missingValue.stderr).isNotEmpty()

        val unknownCmd = runCli("boguscmd")
        assertThat(unknownCmd.exitCode).isNotEqualTo(0)
        assertThat(unknownCmd.stderr).contains("Unknown command")
    }

    @Test
    fun `T2-F09-02 and T2-F09-03 tampered 100-entry pack with deadlock or duplicate id fails CLI verify`(
        @TempDir tempDir: File,
    ) {
        val basePack = BakedLevelCatalog.loadBakedPack()
        val deadlock = E2ePaths.loadLevelFixture("FIX-LVL-DEADLOCK-CYCLE.json").copy(id = "campaign-10")
        val deadlockEntries = basePack.entries.toMutableList()
        deadlockEntries[NINE] = deadlockEntries[NINE].copy(level = deadlock, solutionOrder = listOf(1, 2, 3, 4))
        val deadlockFile = File(tempDir, "deadlock_pack.json")
        deadlockFile.writeText(EngineJson.json.encodeToString(BakedLevelPack(1, 1, deadlockEntries)), Charsets.UTF_8)

        val deadlockRes = runCli("verify", "--in", deadlockFile.absolutePath)
        assertThat(deadlockRes.exitCode).isNotEqualTo(0)
        assertThat(deadlockRes.stderr).isNotEmpty()

        val dupEntries = basePack.entries.toMutableList()
        dupEntries[TEN] = dupEntries[TEN].copy(level = dupEntries[TEN].level.copy(id = "campaign-10"))
        val dupFile = File(tempDir, "dup_id_pack.json")
        dupFile.writeText(EngineJson.json.encodeToString(BakedLevelPack(1, 1, dupEntries)), Charsets.UTF_8)

        val dupRes = runCli("verify", "--in", dupFile.absolutePath)
        assertThat(dupRes.exitCode).isNotEqualTo(0)
        assertThat(dupRes.stderr).contains("Entry 11")
        assertThat(dupRes.stderr).contains("campaign-10")
    }

    @Test
    fun `T2-F09-04 Easy and Expert bands remain separated without band overlap`() {
        val easyScores =
            List(BAND_CHECK_COUNT) { idx ->
                val gen =
                    LevelGenerator.generateFromSeed(
                        seed = SeedHasher.attemptSeed(PERF_SEED_BASE, idx),
                        band = DifficultyBand.EASY,
                        id = "e-$idx",
                    )
                gen.level.meta.difficulty
            }
        val expertScores =
            List(BAND_CHECK_COUNT) { idx ->
                val gen =
                    LevelGenerator.generateFromSeed(
                        seed = SeedHasher.attemptSeed(PERF_SEED_BASE, idx),
                        band = DifficultyBand.EXPERT,
                        id = "x-$idx",
                    )
                gen.level.meta.difficulty
            }
        assertThat(easyScores.max()).isLessThan(expertScores.min())
    }

    private data class CliResult(
        val exitCode: Int,
        val stdout: String,
        val stderr: String,
    )

    private fun runCli(vararg args: String): CliResult {
        val bin = E2ePaths.levelbakeBin()
        val pb = ProcessBuilder(listOf(bin.absolutePath) + args)
        pb.directory(E2ePaths.repoRoot())
        val proc = pb.start()
        val finished = proc.waitFor(CLI_TIMEOUT_SEC, TimeUnit.SECONDS)
        check(finished) { "levelbake CLI timed out after ${CLI_TIMEOUT_SEC}s for args=${args.toList()}" }
        val stdout = proc.inputStream.bufferedReader(Charsets.UTF_8).readText()
        val stderr = proc.errorStream.bufferedReader(Charsets.UTF_8).readText()
        return CliResult(exitCode = proc.exitValue(), stdout = stdout, stderr = stderr)
    }

    private companion object {
        private const val BAKED_COUNT = 100
        private const val FUZZ_SUBPROCESS_SEEDS = 5_000
        private const val CAL_PER_BAND_SUBPROCESS = 50
        private const val COMMITTED_PER_BAND = 1_000
        private const val PERF_SAMPLE_COUNT = 20
        private const val BAND_CHECK_COUNT = 10
        private const val PERF_SEED_BASE = 60_006L
        private const val NANOS_PER_MS = 1_000_000.0
        private const val P95_RATIO = 0.95
        private const val MEDIUM_SLA_MS = 50.0
        private const val EXPERT_SLA_MS = 300.0
        private const val IMPOSSIBLE_1MS_BUDGET = 1.0
        private const val NINE = 9
        private const val TEN = 10
        private const val CLI_TIMEOUT_SEC = 60L
    }
}
