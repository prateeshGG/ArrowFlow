package com.arrowflow.core.designsystem.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.arrowflow.core.designsystem.theme.ArrowFlowTheme
import com.arrowflow.core.designsystem.theme.ArrowTailMark
import com.arrowflow.core.designsystem.theme.ColorblindMode
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ArrowFlowComponentsTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun sectionControlsMeet48DpTouchTargetAndExposeContentDescriptions() {
        var clickedCount = 0

        composeTestRule.setContent {
            ArrowFlowTheme(
                colorblindMode = ColorblindMode.COLORBLIND,
                reducedMotion = true,
            ) {
                val motion = ArrowFlowTheme.motion
                assertThat(motion.reducedMotion).isTrue()
                assertThat(motion.animationSpeedMultiplier).isEqualTo(0f)
                assertThat(motion.scaledDuration(200)).isEqualTo(100)
                Section6ControlsHarness(onIncrementClick = { clickedCount++ })
            }
        }

        listOf(
            "Start puzzle level",
            "Watch ad for double coins",
            "Replay puzzle",
            "Quit game",
            "Hint button",
            "150 coins",
        ).forEach { desc ->
            composeTestRule
                .onNodeWithContentDescription(desc)
                .performScrollTo()
                .assertIsDisplayed()
                .assertWidthIsAtLeast(48.dp)
                .assertHeightIsAtLeast(48.dp)
                .performClick()
        }

        composeTestRule
            .onNodeWithContentDescription("Diamond colorblind mark")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("Level 1").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("7d").performScrollTo().assertIsDisplayed()
        composeTestRule
            .onNodeWithContentDescription("Home")
            .performScrollTo()
            .assertIsDisplayed()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)

        assertThat(clickedCount).isEqualTo(6)
    }

    @Test
    fun arrowBoardGlassCardAndRtlLayoutRenderCleanly() {
        var tappedArrowId: Int? = null
        val board =
            ArrowBoardUiModel(
                width = 4,
                height = 4,
                arrows =
                    listOf(
                        ArrowRenderModel(
                            id = 1,
                            cells = listOf(ArrowRenderCell(0, 1), ArrowRenderCell(1, 1), ArrowRenderCell(2, 1)),
                            headDir = ArrowBoardDirection.RIGHT,
                            colorIndex = 1,
                            state = ArrowVisualState.HINT,
                        ),
                    ),
            )

        composeTestRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                ArrowFlowTheme(colorblindMode = ColorblindMode.COLORBLIND) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        GlassCard {
                            Text(text = "Tutorial 1")
                        }
                        ArrowBoard(
                            board = board,
                            onArrowTap = { tappedArrowId = it },
                            colorblindMode = ColorblindMode.COLORBLIND,
                            debugOverlay = true,
                            boardContentDescription = "4 by 4 puzzle board",
                            modifier = Modifier.size(200.dp),
                        )
                    }
                }
            }
        }

        composeTestRule.onNodeWithText("Tutorial 1").assertIsDisplayed()
        composeTestRule
            .onNodeWithContentDescription("4 by 4 puzzle board")
            .assertIsDisplayed()
            .performTouchInput {
                click(Offset(width * 0.375f, height * 0.375f))
            }
        assertThat(tappedArrowId).isEqualTo(1)
    }

    @Test
    fun dialogAndSheetExposeCloseButtonsWith48DpTarget() {
        var dismissed = 0

        composeTestRule.setContent {
            ArrowFlowTheme {
                ArrowFlowDialog(
                    title = "Paused",
                    closeContentDescription = "Close pause dialog",
                    onDismiss = { dismissed++ },
                ) {
                    Text(text = "Game paused")
                }
            }
        }

        composeTestRule.onNodeWithText("Game paused").assertIsDisplayed()
        composeTestRule
            .onNodeWithContentDescription("Close pause dialog")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        assertThat(dismissed).isEqualTo(1)
    }

    @Test
    fun sheetExposesCloseButtonWith48DpTarget() {
        var dismissed = 0

        composeTestRule.setContent {
            ArrowFlowTheme {
                ArrowFlowSheet(
                    title = "Free Hint",
                    closeContentDescription = "Close hint sheet",
                    onDismiss = { dismissed++ },
                ) {
                    Text(text = "Watch a short video")
                }
            }
        }

        composeTestRule.onNodeWithText("Watch a short video").assertIsDisplayed()
        composeTestRule
            .onNodeWithContentDescription("Close hint sheet")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        assertThat(dismissed).isEqualTo(1)
    }

    @Test
    fun arrowBoardGeometryMaintainsMinimum0Point20CellGapInNormalAndDenseModes() {
        for (denseMode in listOf(false, true)) {
            val spec = resolveArrowGeometrySpec(denseMode = denseMode)
            assertThat(spec.minAdjacentHeadHeadGapRatio).isAtLeast(0.20f)
            assertThat(spec.minAdjacentHeadBodyGapRatio).isAtLeast(0.20f)
            assertThat(spec.minAdjacentBodyBodyGapRatio).isAtLeast(0.20f)
            assertThat(spec.maxHeadTipAdvanceRatio).isAtMost(0.50f)
        }
    }

    @Test
    fun candyButtonFaceFillsContainerWidthWhenFillMaxWidthIsProvided() {
        composeTestRule.setContent {
            ArrowFlowTheme {
                Box(modifier = Modifier.width(320.dp)) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        CandyButton(
                            text = "Play",
                            onClick = {},
                            contentDescription = "Full width button",
                            modifier = Modifier.fillMaxWidth(),
                        )
                        CandyButton(
                            text = "Ok",
                            onClick = {},
                            contentDescription = "Wrap width button",
                        )
                    }
                }
            }
        }

        val containerBounds =
            composeTestRule
                .onNodeWithContentDescription("Full width button")
                .getBoundsInRoot()
        val faceBounds =
            composeTestRule
                .onNode(
                    hasTestTag(CANDY_BUTTON_FACE_TAG) and
                        hasAnyAncestor(hasContentDescription("Full width button")),
                    useUnmergedTree = true,
                ).getBoundsInRoot()
        val wrapBounds =
            composeTestRule
                .onNodeWithContentDescription("Wrap width button")
                .getBoundsInRoot()

        val containerWidth = containerBounds.right - containerBounds.left
        val faceWidth = faceBounds.right - faceBounds.left
        val wrapWidth = wrapBounds.right - wrapBounds.left
        assertThat(containerWidth.value).isWithin(1f).of(320f)
        assertThat(faceWidth.value).isWithin(1f).of(containerWidth.value)
        assertThat(wrapWidth.value).isLessThan(200f)
    }

    @Test
    fun arrowBoardInvokesUpdatedOnArrowTapAfterRecompositionAndSyncsThemeColorblindMode() {
        val firstHits = mutableListOf<Int>()
        val secondHits = mutableListOf<Int>()
        var activeHandler by mutableStateOf<(Int) -> Unit>({ firstHits.add(it) })
        val board =
            ArrowBoardUiModel(
                width = 4,
                height = 4,
                arrows =
                    listOf(
                        ArrowRenderModel(
                            id = 1,
                            cells = listOf(ArrowRenderCell(0, 1), ArrowRenderCell(1, 1), ArrowRenderCell(2, 1)),
                            headDir = ArrowBoardDirection.RIGHT,
                            colorIndex = 0,
                        ),
                    ),
            )

        composeTestRule.setContent {
            ArrowFlowTheme(colorblindMode = ColorblindMode.COLORBLIND) {
                assertThat(ArrowFlowTheme.palette.colorblindMode).isEqualTo(ColorblindMode.COLORBLIND)
                ArrowBoard(
                    board = board,
                    onArrowTap = activeHandler,
                    boardContentDescription = "Recomposition test board",
                    modifier = Modifier.size(200.dp),
                )
            }
        }

        composeTestRule
            .onNodeWithContentDescription("Recomposition test board")
            .performTouchInput { click(Offset(width * 0.375f, height * 0.375f)) }
        assertThat(firstHits).containsExactly(1)
        assertThat(secondHits).isEmpty()

        activeHandler = { secondHits.add(it) }
        composeTestRule.waitForIdle()

        composeTestRule
            .onNodeWithContentDescription("Recomposition test board")
            .performTouchInput { click(Offset(width * 0.375f, height * 0.375f)) }
        assertThat(firstHits).containsExactly(1)
        assertThat(secondHits).containsExactly(1)
    }

    @Test
    fun arrowBoardRendersEscapingBentAndSingleCellArrowsSmoothlyAtMultipleProgressValues() {
        var progress by mutableFloatStateOf(0.25f)
        val board =
            ArrowBoardUiModel(
                width = 4,
                height = 4,
                arrows =
                    listOf(
                        ArrowRenderModel(
                            id = 1,
                            cells = listOf(ArrowRenderCell(0, 2), ArrowRenderCell(1, 2), ArrowRenderCell(1, 1)),
                            headDir = ArrowBoardDirection.UP,
                            colorIndex = 0,
                            state = ArrowVisualState.ESCAPING,
                        ),
                        ArrowRenderModel(
                            id = 2,
                            cells = listOf(ArrowRenderCell(3, 3)),
                            headDir = ArrowBoardDirection.RIGHT,
                            colorIndex = 2,
                            state = ArrowVisualState.ESCAPING,
                        ),
                    ),
            )

        composeTestRule.setContent {
            ArrowFlowTheme(colorblindMode = ColorblindMode.COLORBLIND) {
                ArrowBoard(
                    board = board,
                    onArrowTap = {},
                    escapingProgress = mapOf(1 to progress, 2 to progress),
                    boardContentDescription = "Escaping arrows board",
                    modifier = Modifier.size(200.dp),
                )
            }
        }

        composeTestRule.onNodeWithContentDescription("Escaping arrows board").assertIsDisplayed()
        progress = 0.65f
        composeTestRule.waitForIdle()
        progress = 1.0f
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithContentDescription("Escaping arrows board").assertIsDisplayed()
    }

    @Composable
    private fun Section6ControlsHarness(onIncrementClick: () -> Unit) {
        val palette = ArrowFlowTheme.palette
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
            ArrowFlowTopBar(title = "ArrowFlow")
            GameButton(
                text = "Play",
                onClick = onIncrementClick,
                contentDescription = "Start puzzle level",
            )
            RewardButton(
                text = "2x Coins",
                onClick = onIncrementClick,
                contentDescription = "Watch ad for double coins",
            )
            CandyButton(
                text = "Replay",
                onClick = onIncrementClick,
                variant = CandyButtonVariant.SECONDARY,
                contentDescription = "Replay puzzle",
            )
            CandyButton(
                text = "Quit",
                onClick = onIncrementClick,
                variant = CandyButtonVariant.DANGER,
                contentDescription = "Quit game",
            )
            RoundIconButton(
                icon = Icons.Rounded.Lightbulb,
                contentDescription = "Hint button",
                onClick = onIncrementClick,
                badgeCount = 2,
            )
            LevelPill(label = "Level 1", highlighted = true)
            HeartsRow(lives = 2, contentDescription = "2 of 3 hearts remaining")
            CoinPill(
                coins = 150,
                contentDescription = "150 coins",
                onAddClick = onIncrementClick,
            )
            StarRating(earnedStars = 3, contentDescription = "3 of 3 stars")
            StatChip(label = "Streak", value = "7d")
            GameProgress(progress = 0.6f)
            GameBanner(message = "Offline mode")
            ArrowFlowTailMarkBadge(
                tailMark = ArrowTailMark.DIAMOND,
                fillColor = palette.arrowTokens.first().fill,
                markColor = palette.arrowTokens.first().onFill,
                contentDescription = "Diamond colorblind mark",
            )
            GameTabBar(
                selectedTab = ArrowFlowNavTab.HOME,
                onSelectTab = {},
            )
        }
    }
}
