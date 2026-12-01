package com.arrowflow.feature.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.arrowflow.core.designsystem.theme.ArrowFlowTheme
import com.arrowflow.core.levelgen.DifficultyBand
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class HomeScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun dashboardCallbacksFireForPlayDailyLeaderboardThemesMapShopAndSettings() {
        val playedLevels = mutableListOf<Int>()
        var dailyClicks = 0
        var leaderboardOpened = false
        var shopOpened = false
        var themesOpened = false
        var settingsOpened = false
        var mapToggled: Boolean? = null

        composeRule.setContent {
            ArrowFlowTheme {
                HomeScreen(
                    state =
                        HomeUiState(
                            currentLevel = 7,
                            currentBand = DifficultyBand.EASY,
                            coins = 120,
                            streakDays = 4,
                            showBanner = false,
                        ),
                    onPlayLevel = { playedLevels.add(it) },
                    onOpenDaily = { dailyClicks++ },
                    onOpenLeaderboard = { leaderboardOpened = true },
                    onOpenShop = { shopOpened = true },
                    onOpenThemes = { themesOpened = true },
                    onOpenSettings = { settingsOpened = true },
                    onToggleLevelMap = { mapToggled = it },
                )
            }
        }

        composeRule.onNodeWithText("Level 7 • Easy").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("PLAY").performScrollTo().performClick()
        composeRule.onNodeWithText("Daily Challenge").performScrollTo().performClick()
        composeRule.onNodeWithText("Leaderboard").performScrollTo().performClick()
        composeRule.onNodeWithText("Levels Map").performScrollTo().performClick()
        composeRule.onNodeWithText("Themes").performScrollTo().performClick()
        composeRule.onNodeWithContentDescription("Settings").performClick()
        composeRule.onNodeWithContentDescription("120 coins").performClick()
        composeRule.onNodeWithContentDescription("4 day streak").performClick()

        assertThat(playedLevels).containsExactly(7)
        assertThat(dailyClicks).isEqualTo(2)
        assertThat(leaderboardOpened).isTrue()
        assertThat(shopOpened).isTrue()
        assertThat(themesOpened).isTrue()
        assertThat(settingsOpened).isTrue()
        assertThat(mapToggled).isTrue()
    }

    @Test
    fun levelMapDisplaysNodesBossTagAndBlocksLockedClicks() {
        val playedLevels = mutableListOf<Int>()
        var mapToggled: Boolean? = null
        val nodes =
            listOf(
                LevelNodeUi(levelIndex = 10, stars = 0, unlocked = false, isCurrent = false, isBoss = true),
                LevelNodeUi(levelIndex = 2, stars = 0, unlocked = true, isCurrent = true, isBoss = false),
                LevelNodeUi(levelIndex = 1, stars = 3, unlocked = true, isCurrent = false, isBoss = false),
            )

        composeRule.setContent {
            ArrowFlowTheme {
                HomeScreen(
                    state =
                        HomeUiState(
                            currentLevel = 2,
                            showingLevelMap = true,
                            levelNodes = nodes,
                        ),
                    onPlayLevel = { playedLevels.add(it) },
                    onOpenDaily = {},
                    onOpenLeaderboard = {},
                    onOpenShop = {},
                    onOpenThemes = {},
                    onOpenSettings = {},
                    onToggleLevelMap = { mapToggled = it },
                )
            }
        }

        composeRule.onNodeWithText("LEVELS").assertIsDisplayed()
        composeRule.onNodeWithText("CHALLENGE").assertIsDisplayed()
        composeRule.onNodeWithText("1").performClick()
        composeRule.onNodeWithText("2").performClick()
        composeRule.onNodeWithText("10").performClick()
        composeRule.onNodeWithContentDescription("Back").performClick()

        assertThat(playedLevels).containsExactly(1, 2).inOrder()
        assertThat(mapToggled).isFalse()
    }

    @Test
    fun bannerSlotVisibilityFollowsShowBanner() {
        var state by mutableStateOf(HomeUiState(showBanner = true))

        composeRule.setContent {
            ArrowFlowTheme {
                HomeScreen(
                    state = state,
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

        composeRule.onNodeWithText("Sponsored banner slot").assertIsDisplayed()

        composeRule.runOnUiThread {
            state = state.copy(showBanner = false)
        }
        composeRule.onNodeWithText("Sponsored banner slot").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "hi")
    fun homeDashboardAndLevelMapRenderHindiStrings() {
        var state by
            mutableStateOf(
                HomeUiState(
                    currentLevel = 3,
                    currentBand = DifficultyBand.TUTORIAL,
                    showBanner = true,
                    showingLevelMap = false,
                    levelNodes =
                        listOf(
                            LevelNodeUi(
                                levelIndex = 10,
                                stars = 0,
                                unlocked = false,
                                isCurrent = false,
                                isBoss = true,
                            ),
                        ),
                ),
            )

        composeRule.setContent {
            ArrowFlowTheme {
                HomeScreen(
                    state = state,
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

        composeRule.onNodeWithText("खेलें").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("दैनिक चुनौती").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("प्रायोजित बैनर स्थान").assertIsDisplayed()

        composeRule.runOnUiThread {
            state = state.copy(showingLevelMap = true)
        }
        composeRule.onNodeWithText("स्तर").assertIsDisplayed()
        composeRule.onNodeWithText("चुनौती").assertIsDisplayed()
    }
}
