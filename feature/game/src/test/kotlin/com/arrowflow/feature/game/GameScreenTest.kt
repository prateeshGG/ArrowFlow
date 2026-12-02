package com.arrowflow.feature.game

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.arrowflow.core.designsystem.component.ArrowBoardDirection
import com.arrowflow.core.designsystem.component.ArrowBoardUiModel
import com.arrowflow.core.designsystem.component.ArrowRenderCell
import com.arrowflow.core.designsystem.component.ArrowRenderModel
import com.arrowflow.core.designsystem.theme.ArrowFlowTheme
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class GameScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun gameplayHudBoardAndPauseDialogRenderAndRespond() {
        var pausedClicked = false
        var hintClicked = false
        val sampleBoard =
            ArrowBoardUiModel(
                width = 4,
                height = 4,
                arrows =
                    listOf(
                        ArrowRenderModel(
                            id = 1,
                            cells = listOf(ArrowRenderCell(0, 1), ArrowRenderCell(1, 1)),
                            headDir = ArrowBoardDirection.RIGHT,
                            colorIndex = 0,
                        ),
                    ),
            )

        composeRule.setContent {
            ArrowFlowTheme {
                GameScreen(
                    state =
                        GameUiState(
                            isLoading = false,
                            levelIndex = 5,
                            board = sampleBoard,
                            lives = 3,
                            hintsAvailable = 2,
                            undosAvailable = 3,
                        ),
                    renderer = ComposeCanvasBoardRenderer(),
                    onTapArrow = {},
                    onPauseClick = { pausedClicked = true },
                    onResumeClick = {},
                    onRestartClick = {},
                    onHomeClick = {},
                    onHintClick = { hintClicked = true },
                    onUndoClick = {},
                    onToggleSound = {},
                    onToggleHaptics = {},
                    onNextLevel = {},
                    onWatchDoubleCoins = {},
                    onChallengeFriend = {},
                    onBackToDaily = {},
                    onWatchAdHeart = {},
                    onUseCoinsHeart = {},
                    onWatchAdHint = {},
                    onUseCoinsHint = {},
                    onWatchAdUndo = {},
                    onUseCoinsUndo = {},
                    onDismissSubPopup = {},
                    onNotificationResponse = {},
                )
            }
        }

        composeRule.onNodeWithText("Level 5").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("3 of 3 hearts remaining").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Hint (2)").performClick()
        composeRule.onNodeWithContentDescription("Pause game").performClick()

        assertThat(hintClicked).isTrue()
        assertThat(pausedClicked).isTrue()
    }

    @Test
    fun firstWinNotificationSheetDisplaysLocalizedStringsAndInvokesCallbacks() {
        val responses = mutableListOf<Boolean>()
        composeRule.setContent {
            ArrowFlowTheme {
                GameScreen(
                    state =
                        GameUiState(
                            isLoading = false,
                            levelIndex = 1,
                            popup = GamePopupState.NOTIFICATION_PROMPT,
                        ),
                    renderer = ComposeCanvasBoardRenderer(),
                    onTapArrow = {},
                    onPauseClick = {},
                    onResumeClick = {},
                    onRestartClick = {},
                    onHomeClick = {},
                    onHintClick = {},
                    onUndoClick = {},
                    onToggleSound = {},
                    onToggleHaptics = {},
                    onNextLevel = {},
                    onWatchDoubleCoins = {},
                    onChallengeFriend = {},
                    onBackToDaily = {},
                    onWatchAdHeart = {},
                    onUseCoinsHeart = {},
                    onWatchAdHint = {},
                    onUseCoinsHint = {},
                    onWatchAdUndo = {},
                    onUseCoinsUndo = {},
                    onDismissSubPopup = {},
                    onNotificationResponse = { responses.add(it) },
                )
            }
        }

        composeRule.onNodeWithText("Stay on a streak?").assertIsDisplayed()
        composeRule
            .onNodeWithText(
                "Get one gentle daily reminder when a new challenge is ready or your streak is at risk.",
            ).assertIsDisplayed()
        composeRule.onNodeWithText("Allow").performClick()
        composeRule.onNodeWithText("Not now").performClick()

        assertThat(responses).containsExactly(true, false).inOrder()
    }

    @Test
    @Config(qualifiers = "hi")
    fun firstWinNotificationSheetRendersHindiStrings() {
        composeRule.setContent {
            ArrowFlowTheme {
                GameScreen(
                    state =
                        GameUiState(
                            isLoading = false,
                            levelIndex = 1,
                            popup = GamePopupState.NOTIFICATION_PROMPT,
                        ),
                    renderer = ComposeCanvasBoardRenderer(),
                    onTapArrow = {},
                    onPauseClick = {},
                    onResumeClick = {},
                    onRestartClick = {},
                    onHomeClick = {},
                    onHintClick = {},
                    onUndoClick = {},
                    onToggleSound = {},
                    onToggleHaptics = {},
                    onNextLevel = {},
                    onWatchDoubleCoins = {},
                    onChallengeFriend = {},
                    onBackToDaily = {},
                    onWatchAdHeart = {},
                    onUseCoinsHeart = {},
                    onWatchAdHint = {},
                    onUseCoinsHint = {},
                    onWatchAdUndo = {},
                    onUseCoinsUndo = {},
                    onDismissSubPopup = {},
                    onNotificationResponse = {},
                )
            }
        }

        composeRule.onNodeWithText("अपनी स्ट्रीक बनाए रखें?").assertIsDisplayed()
        composeRule.onNodeWithText("अनुमति दें").assertIsDisplayed()
        composeRule.onNodeWithText("अभी नहीं").assertIsDisplayed()
    }
}
