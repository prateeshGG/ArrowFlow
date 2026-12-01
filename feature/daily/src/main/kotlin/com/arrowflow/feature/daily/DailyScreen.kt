package com.arrowflow.feature.daily

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arrowflow.core.designsystem.component.ArrowBoard
import com.arrowflow.core.designsystem.component.ArrowFlowIcon
import com.arrowflow.core.designsystem.component.ArrowFlowIconRes
import com.arrowflow.core.designsystem.component.GameButton
import com.arrowflow.core.designsystem.component.GameCard
import com.arrowflow.core.designsystem.component.GameChip
import com.arrowflow.core.designsystem.component.GameEmptyState
import com.arrowflow.core.designsystem.component.GameSecondaryButton
import com.arrowflow.core.designsystem.component.GameTextButton
import com.arrowflow.core.designsystem.component.GameToast
import com.arrowflow.core.designsystem.component.OfflineBanner
import com.arrowflow.core.designsystem.component.PaperBackground
import com.arrowflow.core.designsystem.component.PendingUploadChip
import com.arrowflow.core.designsystem.component.ScreenTitle
import com.arrowflow.core.designsystem.component.StatChip
import com.arrowflow.core.designsystem.component.StreakPill
import com.arrowflow.core.designsystem.theme.ArrowFlowTheme
import com.arrowflow.core.designsystem.theme.GameTokens

@Composable
public fun DailyRoute(
    onPlayDaily: (dateUtc: String, isRanked: Boolean) -> Unit,
    onOpenStreak: () -> Unit = {},
    onOpenResult: () -> Unit = {},
    onOpenLeaderboard: () -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: DailyViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    DailyScreen(
        state = state,
        onSelectTab = viewModel::selectTab,
        onRetryFetch = viewModel::refreshChallenge,
        onStartRankedAttempt = { onPlayDaily(state.dateUtc, true) },
        onPlayPractice = { onPlayDaily(state.dateUtc, false) },
        onWatchAdShield = viewModel::onWatchAdForShield,
        onBuyShieldCoins = viewModel::onBuyShieldWithCoins,
        onOpenStreak = onOpenStreak,
        onOpenResult = onOpenResult,
        onOpenLeaderboard = onOpenLeaderboard,
        modifier = modifier,
    )
}

@Composable
public fun DailyScreen(
    state: DailyUiState,
    onSelectTab: (DailyTab) -> Unit,
    onRetryFetch: () -> Unit,
    onStartRankedAttempt: () -> Unit,
    onPlayPractice: () -> Unit,
    onWatchAdShield: () -> Unit,
    onBuyShieldCoins: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenStreak: () -> Unit = { onSelectTab(DailyTab.CALENDAR) },
    onOpenResult: () -> Unit = {},
    onOpenLeaderboard: () -> Unit = {},
) {
    val colors = ArrowFlowTheme.colors
    PaperBackground(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (!state.fromServer && !state.isLoading) {
                OfflineBanner(message = stringResource(R.string.daily_offline_banner))
            }

            Column(
                modifier =
                    Modifier
                        .weight(1f)
                        .widthIn(max = GameTokens.Sizes.contentMaxWidth)
                        .fillMaxWidth()
                        .padding(horizontal = GameTokens.Spacing.dp16),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (state.pendingCount > 0) {
                    Spacer(modifier = Modifier.height(10.dp))
                    PendingUploadChip(
                        label = stringResource(R.string.daily_pending_upload_scores, state.pendingCount),
                        onClick = onRetryFetch,
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Spacer(modifier = Modifier.size(48.dp))
                    ScreenTitle(
                        text = stringResource(R.string.daily_title),
                        modifier = Modifier.weight(1f),
                    )
                    StreakPill(
                        streakDays = state.currentStreak,
                        contentDescription = stringResource(R.string.daily_streak_days, state.currentStreak),
                        onClick = onOpenStreak,
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                if (state.isLoading) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = colors.primaryButtonFill)
                    }
                } else if (state.selectedTab == DailyTab.CALENDAR) {
                    StreakCalendarContent(
                        state = state,
                        onWatchAdShield = onWatchAdShield,
                        onBuyShieldCoins = onBuyShieldCoins,
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    DailyTodayContent(
                        state = state,
                        onRetryFetch = onRetryFetch,
                        onStartRankedAttempt = onStartRankedAttempt,
                        onPlayPractice = onPlayPractice,
                        onOpenStreak = onOpenStreak,
                        onOpenResult = onOpenResult,
                        onOpenLeaderboard = onOpenLeaderboard,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        state.toastKey?.let { key ->
            val msg =
                when (key) {
                    "shield_granted" -> stringResource(R.string.daily_shield_granted)
                    "not_enough_coins" -> stringResource(R.string.daily_not_enough_coins)
                    else -> stringResource(R.string.daily_ad_unavailable)
                }
            GameToast(
                message = msg,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 24.dp),
            )
        }
    }
}

@Composable
private fun DailyTodayContent(
    state: DailyUiState,
    onRetryFetch: () -> Unit,
    onStartRankedAttempt: () -> Unit,
    onPlayPractice: () -> Unit,
    onOpenStreak: () -> Unit,
    onOpenResult: () -> Unit,
    onOpenLeaderboard: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ArrowFlowTheme.colors
    Column(
        modifier = modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        GameCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(GameTokens.Spacing.cardPadding),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                if (state.fromServer) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        GameChip(
                            label = "${state.dateUtc} • ${state.difficultyTag}",
                            selected = true,
                            onClick = {},
                        )
                        Text(
                            text = stringResource(R.string.daily_next_in, formatCountdown(state.msRemaining)),
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.textMuted,
                        )
                    }
                }

                Box(
                    modifier =
                        Modifier
                            .clip(RoundedCornerShape(GameTokens.Radius.md))
                            .background(colors.boardPanel)
                            .border(BorderStroke(2.dp, colors.boardBorder), RoundedCornerShape(GameTokens.Radius.md))
                            .padding(8.dp),
                ) {
                    ArrowBoard(
                        board = state.previewBoard,
                        onArrowTap = { if (!state.todayCompleted) onStartRankedAttempt() else onPlayPractice() },
                        modifier = Modifier.size(184.dp),
                    )
                }

                if (state.fromServer) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                    ) {
                        StatChip(
                            label = stringResource(R.string.daily_streak_days, state.currentStreak),
                            value = stringResource(R.string.daily_best_streak, state.bestStreak),
                        )
                        StatChip(
                            label = stringResource(R.string.daily_par_moves, state.parMoves),
                            value = if (state.todayRank != null) "#${state.todayRank}" else "--",
                        )
                    }
                }

                if (state.todayCompleted && state.todayScore != null) {
                    DailyCompletedActions(
                        score = state.todayScore,
                        onPlayPractice = onPlayPractice,
                        onOpenResult = onOpenResult,
                    )
                } else if (!state.fromServer) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        GameButton(
                            text = stringResource(R.string.daily_play_offline),
                            onClick = onStartRankedAttempt,
                            leadingIconRes = ArrowFlowIconRes.Play,
                            modifier = Modifier.weight(1f),
                        )
                        ArrowFlowIcon(
                            resId = ArrowFlowIconRes.OfflineBolt,
                            contentDescription = null,
                            size = 28.dp,
                        )
                    }
                } else {
                    DailyAvailableActions(
                        onStartRankedAttempt = onStartRankedAttempt,
                        onPlayPractice = onPlayPractice,
                    )
                }

                if (state.fromServer) {
                    Text(
                        text = stringResource(R.string.daily_one_attempt_note),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textMuted,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }

        if (!state.fromServer) {
            GameEmptyState(
                message = stringResource(R.string.daily_leaderboard_offline),
                iconRes = ArrowFlowIconRes.CloudOff,
                actionLabel = stringResource(R.string.daily_retry),
                onActionClick = onRetryFetch,
            )
        } else {
            GameCard(modifier = Modifier.fillMaxWidth(), onClick = onOpenLeaderboard) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(GameTokens.Spacing.cardPadding),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ArrowFlowIcon(resId = ArrowFlowIconRes.Podium, contentDescription = null, size = 28.dp)
                        Text(
                            text = stringResource(R.string.daily_top_players),
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.navInk,
                        )
                    }
                    GameChip(
                        label = stringResource(R.string.daily_my_streak),
                        selected = false,
                        onClick = onOpenStreak,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun DailyCompletedActions(
    score: Int,
    onPlayPractice: () -> Unit,
    onOpenResult: () -> Unit,
) {
    val colors = ArrowFlowTheme.colors
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = stringResource(R.string.daily_completed_score, score),
            style = MaterialTheme.typography.titleLarge,
            color = colors.navSelected,
        )
        GameButton(
            text = stringResource(R.string.daily_view_result),
            onClick = onOpenResult,
            leadingIconRes = ArrowFlowIconRes.Podium,
            modifier = Modifier.fillMaxWidth(),
        )
        GameSecondaryButton(
            text = stringResource(R.string.daily_practice),
            onClick = onPlayPractice,
            leadingIconRes = ArrowFlowIconRes.Play,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun DailyAvailableActions(
    onStartRankedAttempt: () -> Unit,
    onPlayPractice: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        GameButton(
            text = stringResource(R.string.daily_start_ranked),
            onClick = onStartRankedAttempt,
            leadingIconRes = ArrowFlowIconRes.Play,
            modifier = Modifier.fillMaxWidth(),
        )
        GameTextButton(
            text = stringResource(R.string.daily_practice),
            onClick = onPlayPractice,
        )
    }
}

private fun formatCountdown(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val hrs = totalSec / 3600L
    val mins = (totalSec % 3600L) / 60L
    val secs = totalSec % 60L
    return "%02d:%02d:%02d".format(hrs, mins, secs)
}
