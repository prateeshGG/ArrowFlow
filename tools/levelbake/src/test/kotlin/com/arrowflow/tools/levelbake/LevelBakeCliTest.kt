package com.arrowflow.tools.levelbake

import com.arrowflow.core.engine.Arrow
import com.arrowflow.core.engine.Cell
import com.arrowflow.core.engine.Dir
import com.arrowflow.core.engine.EngineJson
import com.arrowflow.core.engine.Level
import com.arrowflow.core.engine.LevelMeta
import com.arrowflow.core.levelgen.BakedLevelPack
import com.arrowflow.core.levelgen.DifficultyBand
import com.arrowflow.core.levelgen.TutorialLevels
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.nio.file.Path

class LevelBakeCliTest {
    @Test
    fun `parseCliArgs supports subcommands and rejects invalid flags`() {
        val parsed =
            parseCliArgs(
                arrayOf(
                    "calibrate",
                    "--per-band",
                    "25",
                    "--report",
                    "build/cal.md",
                ),
            )
        assertThat(parsed).isNotNull()
        assertThat(parsed!!.command).isEqualTo("calibrate")
        assertThat(parsed.perBand).isEqualTo(PER_BAND_SAMPLE)
        assertThat(parsed.reportFile.name).isEqualTo("cal.md")

        assertThat(parseCliArgs(arrayOf("--bad-flag", "1"))).isNull()
        assertThat(parseCliArgs(arrayOf("fuzz", "--seeds"))).isNull()
        assertThat(parseCliArgs(arrayOf("fuzz", "--seeds", "not-an-int"))).isNull()
        assertThat(executeCli(parsed.copy(command = "unknown"))).isEqualTo(1)
    }

    @Test
    fun `GreedySolver solves tutorial levels and detects unsolvable cycle`() {
        val tutorial1 = TutorialLevels.get(1)
        val solved = GreedySolver.solve(tutorial1.level)
        assertThat(solved.solved).isTrue()
        assertThat(solved.mistakes).isEqualTo(0)
        assertThat(GreedySolver.verifyStoredSolution(tutorial1.level, tutorial1.solutionOrder)).isTrue()
        assertThat(GreedySolver.verifyStoredSolution(tutorial1.level, listOf(0, 1))).isFalse()

        val cyclic =
            Level(
                id = "cycle-2",
                seed = 1L,
                width = 4,
                height = 4,
                arrows =
                    listOf(
                        Arrow(id = 0, cells = listOf(Cell(0, 1), Cell(1, 1)), dir = Dir.RIGHT),
                        Arrow(id = 1, cells = listOf(Cell(2, 1), Cell(2, 2)), dir = Dir.DOWN),
                        Arrow(id = 2, cells = listOf(Cell(3, 3), Cell(2, 3)), dir = Dir.LEFT),
                        Arrow(id = 3, cells = listOf(Cell(1, 3), Cell(1, 2)), dir = Dir.UP),
                    ),
                meta = LevelMeta(0f, 0, 0, 0f, 1),
            )
        val stuck = GreedySolver.solve(cyclic)
        assertThat(stuck.solved).isFalse()
    }

    @Test
    fun `bake and verify roundtrip via CLI succeeds and missing verify fails`(
        @TempDir tempDir: Path,
    ) {
        val outJson = File(tempDir.toFile(), "baked.json")
        val bakeArgs =
            parseCliArgs(arrayOf("bake", "--out", outJson.absolutePath))!!
        assertThat(executeCli(bakeArgs)).isEqualTo(0)
        assertThat(outJson.exists()).isTrue()

        val verifyArgs =
            parseCliArgs(arrayOf("verify", "--in", outJson.absolutePath))!!
        assertThat(executeCli(verifyArgs)).isEqualTo(0)

        val missingArgs =
            parseCliArgs(arrayOf("verify", "--in", File(tempDir.toFile(), "missing.json").absolutePath))!!
        assertThat(executeCli(missingArgs)).isEqualTo(1)
    }

    @Test
    fun `verify rejects tampered level id or band with non-zero exit`(
        @TempDir tempDir: Path,
    ) {
        val outJson = File(tempDir.toFile(), "baked.json")
        assertThat(executeCli(parseCliArgs(arrayOf("bake", "--out", outJson.absolutePath))!!)).isEqualTo(0)
        val pack = EngineJson.json.decodeFromString<BakedLevelPack>(outJson.readText(Charsets.UTF_8))

        val badIdFile = File(tempDir.toFile(), "tampered_id.json")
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
        badIdFile.writeText(EngineJson.json.encodeToString(badIdPack), Charsets.UTF_8)
        assertThat(executeCli(parseCliArgs(arrayOf("verify", "--in", badIdFile.absolutePath))!!)).isEqualTo(1)

        val badBandFile = File(tempDir.toFile(), "tampered_band.json")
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
        badBandFile.writeText(EngineJson.json.encodeToString(badBandPack), Charsets.UTF_8)
        assertThat(executeCli(parseCliArgs(arrayOf("verify", "--in", badBandFile.absolutePath))!!)).isEqualTo(1)
    }

    @Test
    fun `calibrate and fuzz execute cleanly for small counts`(
        @TempDir tempDir: Path,
    ) {
        val reportFile = File(tempDir.toFile(), "report.md")
        val calArgs =
            parseCliArgs(
                arrayOf(
                    "calibrate",
                    "--per-band",
                    SMALL_CAL_COUNT.toString(),
                    "--report",
                    reportFile.absolutePath,
                ),
            )!!
        assertThat(executeCli(calArgs)).isEqualTo(0)
        val reportText = reportFile.readText(Charsets.UTF_8)
        assertThat(reportText).contains("Band Summary")
        assertThat(reportText).contains("Metric Histograms")
        assertThat(reportText).contains("Campaign Levels 1–100")

        val fuzzArgs = parseCliArgs(arrayOf("fuzz", "--seeds", SMALL_FUZZ_COUNT.toString()))!!
        assertThat(executeCli(fuzzArgs)).isEqualTo(0)
    }

    private companion object {
        const val PER_BAND_SAMPLE: Int = 25
        const val SMALL_CAL_COUNT: Int = 10
        const val SMALL_FUZZ_COUNT: Int = 100
        const val TAMPER_ENTRY_INDEX: Int = 49
    }
}
