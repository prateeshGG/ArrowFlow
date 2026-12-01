package com.arrowflow.e2e.android.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arrowflow.core.designsystem.component.ArrowBoard
import com.arrowflow.core.designsystem.component.ArrowBoardDirection
import com.arrowflow.core.designsystem.component.ArrowBoardUiModel
import com.arrowflow.core.designsystem.component.ArrowFlowBottomNav
import com.arrowflow.core.designsystem.component.ArrowFlowDialog
import com.arrowflow.core.designsystem.component.ArrowFlowNavTab
import com.arrowflow.core.designsystem.component.ArrowFlowSheet
import com.arrowflow.core.designsystem.component.ArrowFlowTailMarkBadge
import com.arrowflow.core.designsystem.component.ArrowFlowTopBar
import com.arrowflow.core.designsystem.component.ArrowRenderCell
import com.arrowflow.core.designsystem.component.ArrowRenderModel
import com.arrowflow.core.designsystem.component.ArrowVisualState
import com.arrowflow.core.designsystem.component.CandyButton
import com.arrowflow.core.designsystem.component.CandyButtonVariant
import com.arrowflow.core.designsystem.component.CoinPill
import com.arrowflow.core.designsystem.component.GlassCard
import com.arrowflow.core.designsystem.component.HeartsRow
import com.arrowflow.core.designsystem.component.LevelPill
import com.arrowflow.core.designsystem.component.RoundIconButton
import com.arrowflow.core.designsystem.component.StarRating
import com.arrowflow.core.designsystem.component.StatChip
import com.arrowflow.core.designsystem.theme.ArrowFlowClassicPaperTokens
import com.arrowflow.core.designsystem.theme.ArrowFlowDarkTokens
import com.arrowflow.core.designsystem.theme.ArrowFlowShapeDefaults
import com.arrowflow.core.designsystem.theme.ArrowFlowTheme
import com.arrowflow.core.designsystem.theme.ArrowFlowThemeId
import com.arrowflow.core.designsystem.theme.ArrowFlowTypography
import com.arrowflow.core.designsystem.theme.ArrowTailMark
import com.arrowflow.core.designsystem.theme.ColorblindMode
import com.arrowflow.core.designsystem.theme.relativeLuminance
import com.arrowflow.core.designsystem.theme.wcagContrastRatio
import com.arrowflow.core.engine.Dir
import com.arrowflow.core.engine.EngineJson
import com.arrowflow.core.engine.Level
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class M1DesignSystemV2Test {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `T1-F15-02 and T2-F15-06 verify Classic Paper and Midnight themes shapes and tokens`() {
        assertThat(ArrowFlowClassicPaperTokens.bg).isEqualTo(TOKEN_PAPER_BG)
        assertThat(ArrowFlowClassicPaperTokens.boardPanel).isEqualTo(TOKEN_PAPER_BOARD)
        assertThat(ArrowFlowClassicPaperTokens.boardBorder).isEqualTo(TOKEN_PAPER_BORDER)
        assertThat(ArrowFlowClassicPaperTokens.textPrimary).isEqualTo(TOKEN_PAPER_INK_BODY)
        assertThat(ArrowFlowClassicPaperTokens.textMuted).isEqualTo(TOKEN_PAPER_INK_TITLE)
        assertThat(ArrowFlowClassicPaperTokens.ctaReward).isEqualTo(TOKEN_PAPER_REWARD)
        assertThat(ArrowFlowDarkTokens.bg).isEqualTo(TOKEN_MIDNIGHT_BG)
        assertThat(ArrowFlowDarkTokens.boardPanel).isEqualTo(TOKEN_MIDNIGHT_BOARD)
        assertThat(ArrowFlowDarkTokens.textPrimary).isEqualTo(TOKEN_MIDNIGHT_TEXT)

        assertThat(ArrowFlowShapeDefaults.card).isNotNull()
        assertThat(ArrowFlowShapeDefaults.sheet).isNotNull()
        assertThat(ArrowFlowShapeDefaults.boardPanel).isNotNull()

        var observedDefaultBg: Color? = null
        var observedMidnightBg: Color? = null
        composeRule.setContent {
            ArrowFlowTheme {
                observedDefaultBg = ArrowFlowTheme.colors.bg
            }
            ArrowFlowTheme(themeId = ArrowFlowThemeId.MIDNIGHT.id) {
                observedMidnightBg = ArrowFlowTheme.colors.bg
            }
        }
        composeRule.runOnIdle {
            assertThat(observedDefaultBg).isEqualTo(ArrowFlowClassicPaperTokens.bg)
            assertThat(observedMidnightBg).isEqualTo(ArrowFlowDarkTokens.bg)
        }
    }

    @Test
    fun `T1-F15-06 contrast ratios are at least 4_5 and all typography slots are at least 14sp`() {
        val surfacePairs =
            listOf(
                ArrowFlowClassicPaperTokens.textPrimary to ArrowFlowClassicPaperTokens.bg,
                ArrowFlowClassicPaperTokens.textPrimary to ArrowFlowClassicPaperTokens.surface,
                ArrowFlowClassicPaperTokens.textMuted to ArrowFlowClassicPaperTokens.bg,
                ArrowFlowClassicPaperTokens.textMuted to ArrowFlowClassicPaperTokens.surface,
                ArrowFlowClassicPaperTokens.onPrimaryButton to ArrowFlowClassicPaperTokens.ctaPrimary,
                ArrowFlowClassicPaperTokens.onRewardButton to ArrowFlowClassicPaperTokens.ctaReward,
                ArrowFlowDarkTokens.textPrimary to ArrowFlowDarkTokens.bg,
                ArrowFlowDarkTokens.textPrimary to ArrowFlowDarkTokens.surface,
                ArrowFlowDarkTokens.textMuted to ArrowFlowDarkTokens.bg,
                ArrowFlowDarkTokens.onPrimaryButton to ArrowFlowDarkTokens.ctaPrimary,
                ArrowFlowDarkTokens.onRewardButton to ArrowFlowDarkTokens.ctaReward,
            )
        surfacePairs.forEach { (fg, bg) ->
            assertThat(wcagContrastRatio(fg, bg)).isAtLeast(MIN_WCAG_CONTRAST)
        }

        val allStyles =
            listOf(
                ArrowFlowTypography.displayLarge,
                ArrowFlowTypography.displayMedium,
                ArrowFlowTypography.displaySmall,
                ArrowFlowTypography.headlineLarge,
                ArrowFlowTypography.headlineMedium,
                ArrowFlowTypography.headlineSmall,
                ArrowFlowTypography.titleLarge,
                ArrowFlowTypography.titleMedium,
                ArrowFlowTypography.titleSmall,
                ArrowFlowTypography.bodyLarge,
                ArrowFlowTypography.bodyMedium,
                ArrowFlowTypography.bodySmall,
                ArrowFlowTypography.labelLarge,
                ArrowFlowTypography.labelMedium,
                ArrowFlowTypography.labelSmall,
            )
        allStyles.forEach { style ->
            assertThat(style.fontSize.value).isAtLeast(MIN_FONT_SP.value)
        }
    }

    @Test
    fun `T1-F22-04 colorblind palette exposes 6 distinct tail marks and high luminance spread`() {
        var defaultHexes: List<Color> = emptyList()
        var cbHexes: List<Color> = emptyList()
        var marks: List<ArrowTailMark> = emptyList()

        composeRule.setContent {
            Column {
                ArrowFlowTheme(colorblindMode = ColorblindMode.DEFAULT) {
                    defaultHexes = ArrowFlowTheme.palette.arrowTokens.map { it.fill }
                }
                ArrowFlowTheme(colorblindMode = ColorblindMode.COLORBLIND) {
                    val cbTokens = ArrowFlowTheme.palette.arrowTokens
                    cbHexes = cbTokens.map { it.fill }
                    marks = cbTokens.map { it.tailMark }
                    Row {
                        cbTokens.forEach { token ->
                            ArrowFlowTailMarkBadge(
                                tailMark = token.tailMark,
                                fillColor = token.fill,
                                markColor = token.onFill,
                                contentDescription = "mark_${token.semanticTag}",
                            )
                        }
                    }
                }
            }
        }

        composeRule.runOnIdle {
            assertThat(defaultHexes).containsExactlyElementsIn(DEFAULT_ARROW_COLORS).inOrder()
            assertThat(cbHexes).containsExactlyElementsIn(CB_ARROW_COLORS).inOrder()
            assertThat(marks.toSet()).containsExactlyElementsIn(ArrowTailMark.entries)
            val luminances = cbHexes.map { relativeLuminance(it) }
            assertThat(luminances.max() - luminances.min()).isAtLeast(MIN_LUMINANCE_SPREAD)
        }
    }

    @Test
    fun `T1-F10-01 T1-F10-02 T2-F10-01 T2-F10-03 T2-F10-04 ArrowBoard hit-test and visual states`() {
        val emptyLevel = loadLevel("FIX-LVL-EMPTY-0.json")
        val bentLevel = loadLevel("FIX-LVL-BENT-L.json")
        val tappedIds = mutableListOf<Int>()

        composeRule.setContent {
            ArrowFlowTheme(colorblindMode = ColorblindMode.COLORBLIND) {
                var activeModel by remember {
                    mutableStateOf(
                        bentLevel.toUiModel(
                            mapOf(1 to ArrowVisualState.HINT, 2 to ArrowVisualState.BLOCKED),
                        ),
                    )
                }
                Column {
                    ArrowBoard(
                        board = emptyLevel.toUiModel(),
                        onArrowTap = { tappedIds += it },
                        modifier = Modifier.size(BOARD_SIZE_DP),
                        debugOverlay = true,
                        boardContentDescription = "empty_board",
                    )
                    ArrowBoard(
                        board = activeModel,
                        onArrowTap = { id ->
                            tappedIds += id
                            activeModel =
                                activeModel.copy(
                                    arrows =
                                        activeModel.arrows.map { arrow ->
                                            if (arrow.id == id) arrow.copy(state = ArrowVisualState.REMOVED) else arrow
                                        },
                                )
                        },
                        modifier = Modifier.size(BOARD_SIZE_DP),
                        debugOverlay = true,
                        boardContentDescription = "bent_board",
                    )
                }
            }
        }

        val boardNode = composeRule.onNodeWithContentDescription("bent_board")
        val semanticsNode = boardNode.fetchSemanticsNode()
        val widthPx = semanticsNode.size.width.toFloat()
        val padPx = with(composeRule.density) { BOARD_PADDING_DP.toPx() }
        val cellPx = (widthPx - 2f * padPx) / bentLevel.width.toFloat()

        // Tap outside grid (top-left margin) -> no-op
        boardNode.performTouchInput { click(Offset(OUTSIDE_PX, OUTSIDE_PX)) }
        // Tap empty cell (4, 4) -> no-op
        boardNode.performTouchInput { click(cellOffset(padPx, cellPx, 4, 4)) }
        composeRule.runOnIdle { assertThat(tappedIds).isEmpty() }

        // Tap tail cell (1, 3) of bent arrow 1 -> removes arrow 1
        boardNode.performTouchInput { click(cellOffset(padPx, cellPx, 1, 3)) }
        composeRule.runOnIdle { assertThat(tappedIds).containsExactly(1) }

        // Tap head cell (2, 1) of now-REMOVED arrow 1 -> ignored
        boardNode.performTouchInput { click(cellOffset(padPx, cellPx, 2, 1)) }
        composeRule.runOnIdle { assertThat(tappedIds).containsExactly(1) }

        // Tap head cell (2, 3) of arrow 2 -> removes arrow 2
        boardNode.performTouchInput { click(cellOffset(padPx, cellPx, 2, 3)) }
        composeRule.runOnIdle { assertThat(tappedIds).containsExactly(1, 2).inOrder() }

        composeRule.onNodeWithContentDescription("empty_board").performTouchInput {
            click(cellOffset(padPx, cellPx, 1, 1))
        }
        composeRule.runOnIdle { assertThat(tappedIds).hasSize(2) }
    }

    @Test
    fun `Section 6 components preserve 48dp targets under RTL and 200 percent font scale`() {
        var playClicks = 0
        var dialogDismissed = false
        var sheetDismissed = false

        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalLayoutDirection provides LayoutDirection.Rtl,
                LocalDensity provides Density(density = baseDensity.density, fontScale = FONT_SCALE_200),
            ) {
                ArrowFlowTheme {
                    Section6RtlScaleHarness(
                        onPlayClick = { playClicks++ },
                        onDialogDismiss = { dialogDismissed = true },
                        onSheetDismiss = { sheetDismissed = true },
                    )
                }
            }
        }

        composeRule.onNodeWithContentDescription("close_sheet").performClick()
        composeRule.onNodeWithContentDescription("close_dialog").performClick()

        val playBtn = composeRule.onNodeWithText("Play")
        playBtn.assertIsDisplayed()
        playBtn.assertWidthIsAtLeast(MIN_TARGET_DP)
        playBtn.assertHeightIsAtLeast(MIN_TARGET_DP)
        playBtn.performClick()

        val hintBtn = composeRule.onNodeWithContentDescription("hint_btn")
        hintBtn.assertWidthIsAtLeast(ROUND_BTN_DP)
        hintBtn.assertHeightIsAtLeast(ROUND_BTN_DP)

        val coinPill = composeRule.onNodeWithContentDescription("coins_120")
        coinPill.assertWidthIsAtLeast(MIN_TARGET_DP)
        coinPill.assertHeightIsAtLeast(MIN_TARGET_DP)

        composeRule.runOnIdle {
            assertThat(playClicks).isEqualTo(1)
            assertThat(dialogDismissed).isTrue()
            assertThat(sheetDismissed).isTrue()
            val semantics = hintBtn.fetchSemanticsNode().config[SemanticsProperties.ContentDescription]
            assertThat(semantics).contains("hint_btn")
        }
    }

    @Composable
    private fun Section6RtlScaleHarness(
        onPlayClick: () -> Unit,
        onDialogDismiss: () -> Unit,
        onSheetDismiss: () -> Unit,
        modifier: Modifier = Modifier,
    ) {
        var selectedTab by remember { mutableStateOf(ArrowFlowNavTab.HOME) }
        var showDialog by remember { mutableStateOf(true) }
        var showSheet by remember { mutableStateOf(true) }
        Column(modifier = modifier.verticalScroll(rememberScrollState()).padding(12.dp)) {
            ArrowFlowTopBar(title = "ArrowFlow")
            Row {
                LevelPill(label = "Level 1", highlighted = true)
                HeartsRow(lives = 2, contentDescription = "hearts_2")
                CoinPill(coins = 120, contentDescription = "coins_120", onAddClick = {})
            }
            StarRating(earnedStars = 3, contentDescription = "stars_3")
            StatChip(label = "Par", value = "12")
            GlassCard(onClick = {}) { Text(text = "Daily Card", modifier = Modifier.padding(12.dp)) }
            CandyButton(text = "Play", onClick = onPlayClick, variant = CandyButtonVariant.PRIMARY)
            RoundIconButton(
                icon = Icons.Rounded.Lightbulb,
                contentDescription = "hint_btn",
                onClick = {},
                badgeCount = 3,
            )
            ArrowFlowBottomNav(selectedTab = selectedTab, onSelectTab = { selectedTab = it })
            if (showDialog) {
                ArrowFlowDialog(
                    title = "Dialog",
                    closeContentDescription = "close_dialog",
                    onDismiss = {
                        showDialog = false
                        onDialogDismiss()
                    },
                ) { Text("Dialog Body") }
            }
            if (showSheet) {
                ArrowFlowSheet(
                    title = "Sheet",
                    closeContentDescription = "close_sheet",
                    onDismiss = {
                        showSheet = false
                        onSheetDismiss()
                    },
                ) { Text("Sheet Body") }
            }
        }
    }

    private fun loadLevel(fileName: String): Level {
        val dir = System.getProperty("arrowflow.fixturesDir") ?: "e2e-tests/fixtures"
        return EngineJson.decodeLevel(File(dir, "levels/$fileName").readText(Charsets.UTF_8))
    }

    private fun Level.toUiModel(stateOverrides: Map<Int, ArrowVisualState> = emptyMap()): ArrowBoardUiModel =
        ArrowBoardUiModel(
            width = width,
            height = height,
            arrows =
                arrows.mapIndexed { idx, arrow ->
                    ArrowRenderModel(
                        id = arrow.id,
                        cells = arrow.cells.map { ArrowRenderCell(it.x, it.y) },
                        headDir = arrow.dir.toBoardDir(),
                        colorIndex = idx,
                        state = stateOverrides[arrow.id] ?: ArrowVisualState.IDLE,
                    )
                },
        )

    private fun Dir.toBoardDir(): ArrowBoardDirection =
        when (this) {
            Dir.UP -> ArrowBoardDirection.UP
            Dir.DOWN -> ArrowBoardDirection.DOWN
            Dir.LEFT -> ArrowBoardDirection.LEFT
            Dir.RIGHT -> ArrowBoardDirection.RIGHT
        }

    private fun cellOffset(
        padPx: Float,
        cellPx: Float,
        gx: Int,
        gy: Int,
    ): Offset = Offset(padPx + (gx + HALF_CELL) * cellPx, padPx + (gy + HALF_CELL) * cellPx)

    private companion object {
        private val TOKEN_PAPER_BG = Color(0xFFFBF7F2)
        private val TOKEN_PAPER_BOARD = Color(0xFFFFFDFB)
        private val TOKEN_PAPER_BORDER = Color(0xFFD9CBC2)
        private val TOKEN_PAPER_INK_BODY = Color(0xFF2F2A2A)
        private val TOKEN_PAPER_INK_TITLE = Color(0xFF5B4A4A)
        private val TOKEN_PAPER_REWARD = Color(0xFFF8AE50)
        private val TOKEN_MIDNIGHT_BG = Color(0xFF14182B)
        private val TOKEN_MIDNIGHT_BOARD = Color(0xFF1D2340)
        private val TOKEN_MIDNIGHT_TEXT = Color(0xFFEDEAF5)
        private val DEFAULT_ARROW_COLORS =
            listOf(
                Color(0xFF3C6E9F),
                Color(0xFF62B0A8),
                Color(0xFFFF7E67),
                Color(0xFFF8AE50),
                Color(0xFF9A62B0),
                Color(0xFF6F7694),
            )
        private val CB_ARROW_COLORS =
            listOf(
                Color(0xFF1F4E8C),
                Color(0xFF7C3AED),
                Color(0xFFE8641B),
                Color(0xFF34A89A),
                Color(0xFFF472B6),
                Color(0xFFFCE36D),
            )
        private const val MIN_WCAG_CONTRAST = 4.5
        private val MIN_FONT_SP = 14.sp
        private const val MIN_LUMINANCE_SPREAD = 0.50
        private val BOARD_SIZE_DP = 300.dp
        private val BOARD_PADDING_DP = 12.dp
        private const val HALF_CELL = 0.5f
        private const val OUTSIDE_PX = 2f
        private const val FONT_SCALE_200 = 2.0f
        private val MIN_TARGET_DP = 48.dp
        private val ROUND_BTN_DP = 56.dp
    }
}
