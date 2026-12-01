package com.arrowflow.feature.daily

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arrowflow.core.billing.EconomyRepository
import com.arrowflow.core.data.repository.CalendarDayStatus
import com.arrowflow.core.data.repository.DailyChallengeRepository
import com.arrowflow.core.designsystem.component.ArrowBoard
import com.arrowflow.core.designsystem.component.DotGridBackground
import com.arrowflow.core.designsystem.component.GameBanner
import com.arrowflow.core.designsystem.component.GameButton
import com.arrowflow.core.designsystem.component.GameCard
import com.arrowflow.core.designsystem.component.GameChip
import com.arrowflow.core.designsystem.component.GameTextButton
import com.arrowflow.core.designsystem.component.GameToast
import com.arrowflow.core.designsystem.component.GameTopBar
import com.arrowflow.core.designsystem.component.RewardButton
import com.arrowflow.core.designsystem.component.StatChip
import com.arrowflow.core.designsystem.theme.ArrowFlowTheme
import com.arrowflow.core.designsystem.theme.GameTokens

@Composable
public fun DailyRoute(
    onPlayDaily: (dateUtc: String, isRanked: Boolean) -> Unit,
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
) {
    val colors = ArrowFlowTheme.colors
    DotGridBackground(modifier = modifier.fillMaxSize()) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .widthIn(max = GameTokens.Sizes.contentMaxWidth)
                    .align(Alignment.TopCenter)
                    .padding(horizontal = GameTokens.Spacing.dp16),
        ) {
            GameTopBar(title = stringResource(R.string.daily_title))

            if (!state.fromServer && !state.isLoading) {
                GameBanner(
                    message = stringResource(R.string.daily_offline_banner),
                    actionLabel = stringResource(R.string.daily_retry),
                    onActionClick = onRetryFetch,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
            }
            if (state.pendingCount > 0) {
                GameChip(
                    label = stringResource(R.string.daily_pending_upload, state.pendingCount),
                    selected = true,
                    onClick = onRetryFetch,
                    modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 8.dp),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
            ) {
                GameChip(
                    label = stringResource(R.string.daily_challenge_tab),
                    selected = state.selectedTab == DailyTab.TODAY,
                    onClick = { onSelectTab(DailyTab.TODAY) },
                )
                GameChip(
                    label = stringResource(R.string.daily_calendar_tab),
                    selected = state.selectedTab == DailyTab.CALENDAR,
                    onClick = { onSelectTab(DailyTab.CALENDAR) },
                )
            }

            if (state.isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = colors.ctaPrimary)
                }
            } else if (state.selectedTab == DailyTab.TODAY) {
                DailyTodayContent(
                    state = state,
                    onStartRankedAttempt = onStartRankedAttempt,
                    onPlayPractice = onPlayPractice,
                    modifier = Modifier.weight(1f),
                )
            } else {
                StreakCalendarContent(
                    state = state,
                    onWatchAdShield = onWatchAdShield,
                    onBuyShieldCoins = onBuyShieldCoins,
                    modifier = Modifier.weight(1f),
                )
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
    onStartRankedAttempt: () -> Unit,
    onPlayPractice: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ArrowFlowTheme.colors
    Column(
        modifier = modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        GameCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GameChip(label = "${state.dateUtc} • ${state.difficultyTag}", selected = true, onClick = {})
                    Text(
                        text = stringResource(R.string.daily_next_in, formatCountdown(state.msRemaining)),
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.textMuted,
                    )
                }

                ArrowBoard(
                    board = state.previewBoard,
                    onArrowTap = { if (!state.todayCompleted) onStartRankedAttempt() else onPlayPractice() },
                    modifier = Modifier.size(180.dp),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                ) {
                    StatChip(
                        label = stringResource(R.string.daily_streak_days, state.currentStreak),
                        value = "Best ${state.bestStreak}d",
                    )
                    StatChip(
                        label = stringResource(R.string.daily_par_moves, state.parMoves),
                        value = if (state.todayRank != null) "#${state.todayRank}" else "--",
                    )
                }

                if (state.todayCompleted && state.todayScore != null) {
                    DailyCompletedActions(
                        score = state.todayScore,
                        onPlayPractice = onPlayPractice,
                    )
                } else {
                    DailyAvailableActions(
                        fromServer = state.fromServer,
                        onStartRankedAttempt = onStartRankedAttempt,
                        onPlayPractice = onPlayPractice,
                    )
                }
                Text(
                    text = stringResource(R.string.daily_one_attempt_note),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textMuted,
                    textAlign = TextAlign.Center,
                )
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun DailyCompletedActions(
    score: Int,
    onPlayPractice: () -> Unit,
) {
    val colors = ArrowFlowTheme.colors
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(R.string.daily_completed_score, score),
            style = MaterialTheme.typography.titleLarge,
            color = colors.ctaPrimary,
        )
        GameButton(
            text = stringResource(R.string.daily_practice),
            onClick = onPlayPractice,
            leadingIcon = Icons.Rounded.PlayArrow,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun DailyAvailableActions(
    fromServer: Boolean,
    onStartRankedAttempt: () -> Unit,
    onPlayPractice: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        GameButton(
            text =
                stringResource(
                    if (fromServer) R.string.daily_start_ranked else R.string.daily_play_offline,
                ),
            onClick = onStartRankedAttempt,
            leadingIcon = Icons.Rounded.PlayArrow,
            modifier = Modifier.fillMaxWidth(),
        )
        GameTextButton(
            text = stringResource(R.string.daily_practice),
            onClick = onPlayPractice,
        )
    }
}

@Composable
private fun StreakCalendarContent(
    state: DailyUiState,
    onWatchAdShield: () -> Unit,
    onBuyShieldCoins: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ArrowFlowTheme.colors
    Column(
        modifier = modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.LocalFireDepartment,
            contentDescription = null,
            tint = colors.ctaReward,
            modifier = Modifier.size(48.dp),
        )
        Text(
            text = stringResource(R.string.daily_streak_days, state.currentStreak),
            style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold),
            color = colors.textPrimary,
        )
        Text(
            text = stringResource(R.string.daily_best_streak, state.bestStreak),
            style = MaterialTheme.typography.bodyLarge,
            color = colors.textMuted,
        )

        GameCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = state.monthLabel,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
                CalendarMonthGrid(days = state.calendarDays)
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(Icons.Rounded.Shield, contentDescription = null, tint = colors.ctaInfo)
            Text(
                text = stringResource(R.string.daily_streak_shields, state.streakShields),
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary,
            )
        }

        RewardButton(
            text = stringResource(R.string.daily_get_shield_ad),
            onClick = onWatchAdShield,
            modifier = Modifier.fillMaxWidth(),
        )
        GameButton(
            text =
                stringResource(
                    R.string.daily_buy_shield_coins,
                    EconomyRepository.STREAK_FREEZE_COIN_PRICE,
                ),
            onClick = onBuyShieldCoins,
            modifier = Modifier.fillMaxWidth(),
        )

        Text(
            text = stringResource(R.string.daily_milestones),
            style = MaterialTheme.typography.titleMedium,
            color = colors.textPrimary,
        )
        StreakMilestonesRow(
            claimedMilestones = state.claimedMilestones,
            bestStreak = state.bestStreak,
        )
        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun StreakMilestonesRow(
    claimedMilestones: Set<Int>,
    bestStreak: Int,
) {
    val colors = ArrowFlowTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        DailyChallengeRepository.MILESTONE_DAYS.forEach { day ->
            val achieved = day in claimedMilestones || bestStreak >= day
            Box(
                modifier =
                    Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(if (achieved) colors.ctaReward else colors.surfaceRaised)
                        .border(BorderStroke(1.5.dp, colors.boardBorder), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.daily_milestone_days, day),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (achieved) colors.onRewardButton else colors.textMuted,
                )
            }
        }
    }
}

@Composable
private fun CalendarMonthGrid(days: List<CalendarDayStatus>) {
    val colors = ArrowFlowTheme.colors
    val rows = days.chunked(7)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        rows.forEach { week ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                week.forEachIndexed { _, day ->
                    val dayNum =
                        day.dateUtc
                            .takeLast(2)
                            .toIntOrNull()
                            ?.toString() ?: ""
                    val bg =
                        when {
                            day.completed -> colors.ctaReward.copy(alpha = 0.25f)
                            day.isFreezeBridged -> colors.ctaInfo.copy(alpha = 0.25f)
                            else -> colors.surfaceRaised
                        }
                    val cellShape = RoundedCornerShape(GameTokens.Radius.sm)
                    Box(
                        modifier =
                            Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .clip(cellShape)
                                .background(bg)
                                .border(BorderStroke(1.dp, colors.boardBorder), cellShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = dayNum,
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.textPrimary,
                            )
                            if (day.completed) {
                                Icon(
                                    imageVector = Icons.Rounded.EmojiEvents,
                                    contentDescription = null,
                                    tint = colors.star,
                                    modifier = Modifier.size(12.dp),
                                )
                            } else if (day.isFreezeBridged) {
                                Icon(
                                    imageVector = Icons.Rounded.Shield,
                                    contentDescription = null,
                                    tint = colors.ctaInfo,
                                    modifier = Modifier.size(12.dp),
                                )
                            }
                        }
                    }
                }
                repeat(7 - week.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

private fun formatCountdown(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val hrs = totalSec / 3600L
    val mins = (totalSec % 3600L) / 60L
    val secs = totalSec % 60L
    return "%02d:%02d:%02d".format(hrs, mins, secs)
}
