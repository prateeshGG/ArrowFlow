package com.arrowflow.app

import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import com.arrowflow.core.designsystem.theme.ArrowFlowTheme
import com.arrowflow.feature.home.HomeScreen
import com.arrowflow.feature.home.HomeUiState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ArrowFlowShellScreenTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun homeScreenRendersLocalizedPlayButtonDailyAndLeaderboardInEnglish() {
        composeTestRule.setContent {
            ArrowFlowTheme {
                HomeScreen(
                    state = HomeUiState(currentLevel = 1, coins = 120, streakDays = 3),
                    onPlayLevel = {},
                    onOpenDaily = {},
                    onOpenLeaderboard = {},
                    onOpenShop = {},
                    onOpenThemes = {},
                    onOpenSettings = {},
                    onToggleLevelMap = {},
                )
            }
        }

        composeTestRule.onNodeWithText("ArrowFlow").assertIsDisplayed()
        composeTestRule.onNodeWithText("PLAY").assertIsDisplayed()
        composeTestRule.onNodeWithText("Daily Challenge").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Leaderboard").performScrollTo().assertIsDisplayed()
        composeTestRule
            .onNodeWithContentDescription("Settings")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
    }

    @Test
    @Config(qualifiers = "hi")
    fun homeScreenRendersHindiStrings() {
        composeTestRule.setContent {
            ArrowFlowTheme {
                HomeScreen(
                    state = HomeUiState(currentLevel = 1, coins = 120, streakDays = 3),
                    onPlayLevel = {},
                    onOpenDaily = {},
                    onOpenLeaderboard = {},
                    onOpenShop = {},
                    onOpenThemes = {},
                    onOpenSettings = {},
                    onToggleLevelMap = {},
                )
            }
        }

        composeTestRule.onNodeWithText("खेलें").assertIsDisplayed()
        composeTestRule.onNodeWithText("दैनिक चुनौती").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("लीडरबोर्ड").performScrollTo().assertIsDisplayed()
        composeTestRule
            .onNodeWithContentDescription("सेटिंग्स")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
    }
}
