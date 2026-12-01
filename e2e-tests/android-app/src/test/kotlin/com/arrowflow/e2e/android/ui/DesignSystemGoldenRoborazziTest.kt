package com.arrowflow.e2e.android.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.arrowflow.core.designsystem.component.ArrowBoard
import com.arrowflow.core.designsystem.component.ArrowBoardDirection
import com.arrowflow.core.designsystem.component.ArrowBoardUiModel
import com.arrowflow.core.designsystem.component.ArrowRenderCell
import com.arrowflow.core.designsystem.component.ArrowRenderModel
import com.arrowflow.core.designsystem.component.ArrowVisualState
import com.arrowflow.core.designsystem.theme.ArrowFlowTheme
import com.arrowflow.core.designsystem.theme.ArrowFlowThemeId
import com.arrowflow.core.designsystem.theme.ColorblindMode
import com.arrowflow.core.engine.Dir
import com.arrowflow.core.engine.EngineJson
import com.arrowflow.core.engine.GameState
import com.arrowflow.core.engine.Level
import com.github.takahirom.roborazzi.captureRoboImage
import com.google.common.truth.Truth.assertThat
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

private data class GoldenCaptureCase(
    val fileName: String,
    val themeId: ArrowFlowThemeId,
    val board: ArrowBoardUiModel,
    val debugOverlay: Boolean,
    val colorblind: Boolean,
    val reducedMotion: Boolean,
)

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w412dp-h915dp-xhdpi")
class DesignSystemGoldenRoborazziTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `capture and verify all 8 ArrowBoard goldens under Classic Paper and Midnight themes`() {
        val fixturesDir = File(System.getProperty("arrowflow.fixturesDir") ?: "e2e-tests/fixtures")
        val goldensObj =
            Json { ignoreUnknownKeys = true }
                .parseToJsonElement(File(fixturesDir, "v2/FIX-V2-GOLDENS-8.json").readText(Charsets.UTF_8))
                .jsonObject
        val scenarios = goldensObj["scenarios"]!!.jsonArray
        assertThat(scenarios).hasSize(EXPECTED_SCENARIO_COUNT)

        val cases =
            scenarios.flatMap { entry ->
                val obj = entry.jsonObject
                val name = obj["name"]!!.jsonPrimitive.content
                val fixtureName = obj["fixture"]!!.jsonPrimitive.content
                val debugOverlay = obj["debugOverlay"]!!.jsonPrimitive.boolean
                val colorblind = obj["colorblind"]!!.jsonPrimitive.boolean
                val reducedMotion = obj["reducedMotion"]!!.jsonPrimitive.boolean
                val level = EngineJson.decodeLevel(File(fixturesDir, "levels/$fixtureName").readText(Charsets.UTF_8))
                val boardModel = level.toBoardUiModel(stateOverridesFor(name, level))
                listOf(
                    GoldenCaptureCase(
                        fileName = "classic_paper_$name.png",
                        themeId = ArrowFlowThemeId.CLASSIC_PAPER,
                        board = boardModel,
                        debugOverlay = debugOverlay,
                        colorblind = colorblind,
                        reducedMotion = reducedMotion,
                    ),
                    GoldenCaptureCase(
                        fileName = "midnight_$name.png",
                        themeId = ArrowFlowThemeId.MIDNIGHT,
                        board = boardModel,
                        debugOverlay = debugOverlay,
                        colorblind = colorblind,
                        reducedMotion = reducedMotion,
                    ),
                )
            }

        val snapshotRoot = resolveSnapshotRoot()
        snapshotRoot.mkdirs()

        var activeCase by mutableStateOf(cases.first())
        composeRule.setContent {
            val c = activeCase
            ArrowFlowTheme(
                themeId = c.themeId.id,
                colorblindMode = if (c.colorblind) ColorblindMode.COLORBLIND else ColorblindMode.DEFAULT,
                reducedMotion = c.reducedMotion,
            ) {
                Box(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .background(ArrowFlowTheme.colors.bg)
                            .padding(BOARD_PADDING_DP),
                    contentAlignment = Alignment.Center,
                ) {
                    ArrowBoard(
                        board = c.board,
                        onArrowTap = {},
                        colorblindMode = if (c.colorblind) ColorblindMode.COLORBLIND else ColorblindMode.DEFAULT,
                        debugOverlay = c.debugOverlay,
                        modifier = Modifier.size(BOARD_SIZE_DP),
                    )
                }
            }
        }

        cases.forEach { captureCase ->
            activeCase = captureCase
            composeRule.waitForIdle()
            composeRule.onRoot().captureRoboImage(filePath = File(snapshotRoot, captureCase.fileName).path)
        }
    }

    private fun stateOverridesFor(
        scenarioName: String,
        level: Level,
    ): Map<Int, ArrowVisualState> {
        if (level.arrows.isEmpty()) return emptyMap()
        return when (scenarioName) {
            "hint_state" ->
                GameState(level)
                    .removable()
                    .firstOrNull()
                    ?.let { mapOf(it to ArrowVisualState.HINT) }
                    .orEmpty()
            "bump_state" -> {
                val removableIds = GameState(level).removable()
                level.arrows
                    .firstOrNull { it.id !in removableIds }
                    ?.let { mapOf(it.id to ArrowVisualState.BLOCKED) }
                    .orEmpty()
            }
            else -> emptyMap()
        }
    }

    private fun Level.toBoardUiModel(stateOverrides: Map<Int, ArrowVisualState>): ArrowBoardUiModel =
        ArrowBoardUiModel(
            width = width,
            height = height,
            arrows =
                arrows.mapIndexed { idx, arrow ->
                    ArrowRenderModel(
                        id = arrow.id,
                        cells = arrow.cells.map { ArrowRenderCell(it.x, it.y) },
                        headDir =
                            when (arrow.dir) {
                                Dir.UP -> ArrowBoardDirection.UP
                                Dir.DOWN -> ArrowBoardDirection.DOWN
                                Dir.LEFT -> ArrowBoardDirection.LEFT
                                Dir.RIGHT -> ArrowBoardDirection.RIGHT
                            },
                        colorIndex = idx,
                        state = stateOverrides[arrow.id] ?: ArrowVisualState.IDLE,
                    )
                },
        )

    private fun resolveSnapshotRoot(): File {
        val repoRoot = System.getProperty("arrowflow.repoRoot")
        return if (repoRoot != null) {
            File(repoRoot, "e2e-tests/android-app/src/test/snapshots/roborazzi")
        } else {
            File("src/test/snapshots/roborazzi")
        }
    }

    private companion object {
        private const val EXPECTED_SCENARIO_COUNT: Int = 8
        private val BOARD_SIZE_DP = 360.dp
        private val BOARD_PADDING_DP = 16.dp
    }
}
