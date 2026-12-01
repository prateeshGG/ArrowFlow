package com.arrowflow.feature.daily

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.arrowflow.core.designsystem.theme.ArrowFlowTheme
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DailyScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun dailyOfflineStateMatchesCanonicalReferenceAndOpensStreakFromFlameChip() {
        var retried = false
        var streakOpened = false

        composeRule.setContent {
            ArrowFlowTheme {
                DailyScreen(
                    state =
                        DailyUiState(
                            isLoading = false,
                            dateUtc = "2026-12-01",
                            fromServer = false,
                            pendingCount = 1,
                            currentStreak = 5,
                            bestStreak = 12,
                        ),
                    onSelectTab = {},
                    onRetryFetch = { retried = true },
                    onStartRankedAttempt = {},
                    onPlayPractice = {},
                    onWatchAdShield = {},
                    onBuyShieldCoins = {},
                    onOpenStreak = { streakOpened = true },
                )
            }
        }

        composeRule.onNodeWithText("You are offline. Your score will upload when you reconnect.").assertIsDisplayed()
        composeRule.onNodeWithText("Pending upload: 1 score").assertIsDisplayed()
        composeRule.onNodeWithText("Daily Challenge").assertIsDisplayed()
        composeRule.onNodeWithText("Play (offline)").assertIsDisplayed()
        composeRule.onNodeWithText("Leaderboard needs a connection").assertIsDisplayed()
        composeRule.onNodeWithText("Retry").performClick()
        composeRule.onNodeWithContentDescription("5 day streak").performClick()

        assertThat(retried).isTrue()
        assertThat(streakOpened).isTrue()
    }
}
