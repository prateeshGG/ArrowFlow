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
import com.arrowflow.core.designsystem.component.ArrowFlowIcon
import com.arrowflow.core.designsystem.component.ArrowFlowIconRes
import com.arrowflow.core.designsystem.component.GameButton
import com.arrowflow.core.designsystem.component.GameCard
import com.arrowflow.core.designsystem.component.GameToast
import com.arrowflow.core.designsystem.component.GameTopBar
import com.arrowflow.core.designsystem.component.PaperBackground
import com.arrowflow.core.designsystem.component.RewardButton
import com.arrowflow.core.designsystem.component.RoundIconButton
import com.arrowflow.core.designsystem.theme.ArrowFlowTheme
import com.arrowflow.core.designsystem.theme.GameTokens
import java.time.LocalDate

private val WEEKDAY_HEADERS = listOf("S", "M", "T", "W", "T", "F", "S")

@Composable
public fun StreakRoute(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: DailyViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    StreakScreen(
        state = state,
        onBack = onBack,
        onWatchAdShield = viewModel::onWatchAdForShield,
        onBuyShieldCoins = viewModel::onBuyShieldWithCoins,
        modifier = modifier,
    )
}

@Composable
public fun StreakScreen(
    state: DailyUiState,
    onBack: () -> Unit,
    onWatchAdShield: () -> Unit,
    onBuyShieldCoins: () -> Unit,
    modifier: Modifier = Modifier,
) {
    PaperBackground(modifier = modifier.fillMaxSize()) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .widthIn(max = GameTokens.Sizes.contentMaxWidth)
                    .align(Alignment.TopCenter)
                    .padding(horizontal = GameTokens.Spacing.dp16),
        ) {
            GameTopBar(
                title = stringResource(R.string.daily_my_streak),
                navigationIcon = {
                    RoundIconButton(
                        iconRes = ArrowFlowIconRes.Back,
                        contentDescription = stringResource(R.string.daily_back),
                        onClick = onBack,
                    )
                },
            )
            StreakCalendarContent(
                state = state,
                onWatchAdShield = onWatchAdShield,
                onBuyShieldCoins = onBuyShieldCoins,
                modifier = Modifier.weight(1f),
            )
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
internal fun StreakCalendarContent(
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
        ArrowFlowIcon(
            resId = ArrowFlowIconRes.Flame,
            contentDescription = null,
            size = 64.dp,
        )
        Text(
            text = stringResource(R.string.daily_streak_days, state.currentStreak),
            style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
            color = colors.navInk,
        )
        Text(
            text = stringResource(R.string.daily_best_streak, state.bestStreak),
            style = MaterialTheme.typography.bodyLarge,
            color = colors.textMuted,
        )

        GameCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = state.monthLabel,
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.navInk,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    WEEKDAY_HEADERS.forEach { dayLetter ->
                        Text(
                            text = dayLetter,
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.textMuted,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                CalendarMonthGrid(days = state.calendarDays)
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ArrowFlowIcon(resId = ArrowFlowIconRes.Shield, contentDescription = null, size = 26.dp)
            Text(
                text = stringResource(R.string.daily_streak_shields, state.streakShields),
                style = MaterialTheme.typography.titleMedium,
                color = colors.navInk,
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
            leadingIconRes = ArrowFlowIconRes.Coin,
            modifier = Modifier.fillMaxWidth(),
        )

        Text(
            text = stringResource(R.string.daily_milestones),
            style = MaterialTheme.typography.titleMedium,
            color = colors.navInk,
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
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(
                    modifier =
                        Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(if (achieved) colors.ctaReward else colors.surfaceRaised)
                            .border(BorderStroke(2.dp, colors.boardBorder), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    ArrowFlowIcon(
                        resId = if (achieved) ArrowFlowIconRes.StarFull else ArrowFlowIconRes.Lock,
                        contentDescription = null,
                        size = 24.dp,
                    )
                }
                Text(
                    text = stringResource(R.string.daily_milestone_days, day),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (achieved) colors.navInk else colors.textMuted,
                )
            }
        }
    }
}

@Composable
private fun CalendarMonthGrid(days: List<CalendarDayStatus>) {
    val colors = ArrowFlowTheme.colors
    val leadingBlanks =
        days.firstOrNull()?.dateUtc?.let { first ->
            runCatching { LocalDate.parse(first).dayOfWeek.value % 7 }.getOrDefault(0)
        } ?: 0
    val paddedCells: List<CalendarDayStatus?> = List(leadingBlanks) { null } + days
    val rows = paddedCells.chunked(7)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        rows.forEach { week ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                week.forEach { day ->
                    if (day == null) {
                        Spacer(modifier = Modifier.weight(1f).aspectRatio(1f))
                    } else {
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
                                    ArrowFlowIcon(
                                        resId = ArrowFlowIconRes.NavRanks,
                                        contentDescription = null,
                                        size = 14.dp,
                                    )
                                } else if (day.isFreezeBridged) {
                                    ArrowFlowIcon(
                                        resId = ArrowFlowIconRes.Shield,
                                        contentDescription = null,
                                        size = 14.dp,
                                    )
                                }
                            }
                        }
                    }
                }
                repeat(7 - week.size) {
                    Spacer(modifier = Modifier.weight(1f).aspectRatio(1f))
                }
            }
        }
    }
}
