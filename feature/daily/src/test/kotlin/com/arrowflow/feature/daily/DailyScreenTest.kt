package com.arrowflow.feature.daily

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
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
    fun dailyOfflineBannerAndCalendarTabSwitchRenderCleanly() {
        var selectedTab: DailyTab? = null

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
                    onSelectTab = { selectedTab = it },
                    onRetryFetch = {},
                    onStartRankedAttempt = {},
                    onPlayPractice = {},
                    onWatchAdShield = {},
                    onBuyShieldCoins = {},
                )
            }
        }

        composeRule.onNodeWithText("Daily Challenge").assertIsDisplayed()
        composeRule.onNodeWithText("You are offline. Your score will upload when you reconnect.").assertIsDisplayed()
        composeRule.onNodeWithText("Calendar").performClick()

        assertThat(selectedTab).isEqualTo(DailyTab.CALENDAR)
    }
}
