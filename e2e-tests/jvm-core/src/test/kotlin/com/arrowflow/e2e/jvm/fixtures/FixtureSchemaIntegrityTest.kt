package com.arrowflow.e2e.jvm.fixtures

import com.arrowflow.core.engine.EngineJson
import com.arrowflow.core.engine.GameState
import com.arrowflow.core.engine.LevelValidator
import com.arrowflow.e2e.jvm.E2ePaths
import com.arrowflow.tools.levelbake.GreedySolver
import com.google.common.truth.Truth.assertThat
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Test
import java.io.File

class FixtureSchemaIntegrityTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `all valid level fixtures pass LevelValidator and deadlock fixture has zero removable arrows`() {
        val validFiles =
            listOf(
                "FIX-LVL-MINI-CLEAR.json",
                "FIX-LVL-BORDER-HEAD.json",
                "FIX-LVL-BENT-L.json",
                "FIX-LVL-TRAP-CHAIN.json",
                "FIX-LVL-3-BLOCKERS.json",
                "FIX-V2-7X7-SAMPLE.json",
                "FIX-V2-12X12-DENSE.json",
                "FIX-LVL-250-EXPERT.json",
            )
        validFiles.forEach { fileName ->
            val level = E2ePaths.loadLevelFixture(fileName)
            val validation = LevelValidator.validate(level, minArrowLength = 2)
            assertThat(validation.isValid).isTrue()
            val solve = GreedySolver.solve(level)
            assertThat(solve.solved).isTrue()
            assertThat(solve.mistakes).isEqualTo(0)
        }

        val expert250 = E2ePaths.loadLevelFixture("FIX-LVL-250-EXPERT.json")
        assertThat(expert250.width).isEqualTo(TWENTY_FOUR)
        assertThat(expert250.height).isEqualTo(TWENTY_FOUR)
        assertThat(expert250.arrows).hasSize(TWO_HUNDRED_FIFTY)

        val emptyBoard = E2ePaths.loadLevelFixture("FIX-LVL-EMPTY-0.json")
        assertThat(emptyBoard.width).isEqualTo(4)
        assertThat(emptyBoard.arrows).isEmpty()

        val deadlock = E2ePaths.loadLevelFixture("FIX-LVL-DEADLOCK-CYCLE.json")
        val deadlockState = GameState(deadlock)
        assertThat(deadlockState.removable()).isEmpty()
    }

    @Test
    fun `invalid level fixtures fail LevelValidator cleanly`() {
        val invalidFiles =
            listOf(
                "invalid/FIX-LVL-INVALID-EMPTY-ARROW.json",
                "invalid/FIX-LVL-INVALID-ZERO-GRID.json",
                "invalid/FIX-LVL-INVALID-OOB.json",
                "invalid/FIX-LVL-INVALID-OVERLAP.json",
                "invalid/FIX-LVL-INVALID-DIR-MISMATCH.json",
            )
        invalidFiles.forEach { relPath ->
            val level = E2ePaths.loadLevelFixture(relPath)
            assertThat(LevelValidator.isValid(level, minArrowLength = 2)).isFalse()
        }
    }

    @Test
    fun `replay config l10n and v2 fixtures parse cleanly with expected cardinality`() {
        val fixtures = E2ePaths.fixturesDir()
        listOf(
            "FIX-TAP-VALID-0MISTAKE.json",
            "FIX-TAP-1MISTAKE-UNDO.json",
            "FIX-TAP-TAMPERED-FAST-50MS.json",
            "FIX-TAP-TAMPERED-ILLEGAL-ARROW.json",
            "FIX-TAP-TRUNCATED.json",
        ).forEach { name ->
            val replay = E2ePaths.loadReplayFixture(name)
            assertThat(replay.taps).isNotEmpty()
        }

        val analyticsObj = parseFixtureObject(fixtures, "configs/FIX-ANALYTICS-19.json")
        val events = analyticsObj["events"]!!.jsonArray
        assertThat(events).hasSize(ANALYTICS_EVENT_COUNT)
        assertThat(events.map { it.jsonObject["name"]!!.jsonPrimitive.content }.toSet())
            .hasSize(ANALYTICS_EVENT_COUNT)

        val v2Tokens = parseFixtureObject(fixtures, "v2/FIX-V2-TOKENS.json")
        assertThat(v2Tokens["tokens"]!!.jsonObject).hasSize(V2_TOKEN_COUNT)
        assertThat(v2Tokens["arrowPalette"]!!.jsonArray).hasSize(PALETTE_SIZE)

        val goldens = parseFixtureObject(fixtures, "v2/FIX-V2-GOLDENS-8.json")
        assertThat(goldens["scenarios"]!!.jsonArray).hasSize(GOLDEN_COUNT)

        val screens = parseFixtureObject(fixtures, "v2/FIX-V2-SCREENS-32.json")
        assertThat(screens["screens"]!!.jsonArray).hasSize(SCREEN_COUNT)

        val colorblind = parseFixtureObject(fixtures, "l10n/FIX-A11Y-COLORBLIND-PALETTES.json")
        assertThat(colorblind["tailMarks"]!!.jsonArray).hasSize(PALETTE_SIZE)

        val rcDefaults = parseFixtureObject(fixtures, "configs/FIX-RC-DEFAULTS.json")
        assertThat(rcDefaults["interstitialStartLevel"]!!.jsonPrimitive.content.toInt()).isEqualTo(SIX)
        assertThat(EngineJson.encodeLevel(E2ePaths.loadLevelFixture("FIX-LVL-MINI-CLEAR.json"))).isNotEmpty()
    }

    private fun parseFixtureObject(
        fixturesDir: File,
        relPath: String,
    ) = json.parseToJsonElement(File(fixturesDir, relPath).readText(Charsets.UTF_8)).jsonObject

    private companion object {
        private const val TWENTY_FOUR = 24
        private const val TWO_HUNDRED_FIFTY = 250
        private const val ANALYTICS_EVENT_COUNT = 19
        private const val V2_TOKEN_COUNT = 13
        private const val PALETTE_SIZE = 6
        private const val GOLDEN_COUNT = 8
        private const val SCREEN_COUNT = 32
        private const val SIX = 6
    }
}
