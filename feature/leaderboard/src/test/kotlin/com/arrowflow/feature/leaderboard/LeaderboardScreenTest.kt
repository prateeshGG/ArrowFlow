package com.arrowflow.feature.leaderboard

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.arrowflow.core.data.remote.LeaderboardEntryDto
import com.arrowflow.core.designsystem.theme.ArrowFlowTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LeaderboardScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun leaderboardRendersPodiumAndPinnedYouRow() {
        composeRule.setContent {
            ArrowFlowTheme {
                LeaderboardScreen(
                    state =
                        LeaderboardUiState(
                            isLoading = false,
                            entries =
                                listOf(
                                    LeaderboardEntryDto(1, "u1", "Max", 0, "US", 1120, false),
                                    LeaderboardEntryDto(2, "u2", "Asha", 1, "IN", 1090, false),
                                    LeaderboardEntryDto(3, "u3", "Leo", 2, "GB", 1040, false),
                                ),
                            myEntry = LeaderboardEntryDto(14, "me", "You", 0, "IN", 890, true),
                        ),
                    onSelectBoardType = {},
                    onSelectScope = {},
                    onRetry = {},
                    onOpenFriends = {},
                    onDismissFriends = {},
                    onAddFriend = {},
                    onRemoveFriend = {},
                    onReportUser = {},
                    onShareInvite = {},
                    onCopyCode = {},
                )
            }
        }

        composeRule.onNodeWithText("Max").assertIsDisplayed()
        composeRule.onNodeWithText("You, #14").assertIsDisplayed()
    }
}
