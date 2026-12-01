package com.arrowflow.feature.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.arrowflow.core.designsystem.component.ArrowBoard
import com.arrowflow.core.designsystem.component.ArrowBoardUiModel
import com.arrowflow.core.designsystem.component.ArrowFlowIcon
import com.arrowflow.core.designsystem.component.ArrowFlowIconRes
import com.arrowflow.core.designsystem.component.GameButton
import com.arrowflow.core.designsystem.component.GamePopup
import com.arrowflow.core.designsystem.component.GameTextButton
import com.arrowflow.core.designsystem.component.RewardButton
import com.arrowflow.core.designsystem.theme.ArrowFlowTheme
import com.arrowflow.core.designsystem.theme.GameTokens

/**
 * 7-day Daily Rewards popup (UI-12, matching `daily rewards.webp`).
 */
@Composable
public fun DailyRewardsPopup(
    currentDay: Int,
    claimedToday: Boolean,
    streakDays: Int,
    onClaim: () -> Unit,
    onClaimDouble: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = ArrowFlowTheme.colors
    GamePopup(
        title = stringResource(R.string.daily_rewards_title),
        closeContentDescription = stringResource(R.string.home_close),
        onDismiss = onDismiss,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ArrowFlowIcon(resId = ArrowFlowIconRes.Flame, contentDescription = null, size = 20.dp)
                Text(
                    text = stringResource(R.string.home_streak_desc, streakDays),
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textMuted,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                for (day in 1..4) {
                    RewardDayTile(
                        day = day,
                        isPast = day < currentDay || (day == currentDay && claimedToday),
                        isToday = day == currentDay && !claimedToday,
                        iconRes = rewardIconForDay(day),
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                for (day in 5..7) {
                    RewardDayTile(
                        day = day,
                        isPast = day < currentDay || (day == currentDay && claimedToday),
                        isToday = day == currentDay && !claimedToday,
                        iconRes = rewardIconForDay(day),
                        isGrandPrize = day == 7,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            GameButton(
                text =
                    if (claimedToday) {
                        stringResource(R.string.daily_rewards_claimed)
                    } else {
                        stringResource(R.string.daily_rewards_claim)
                    },
                onClick = onClaim,
                enabled = !claimedToday,
                modifier = Modifier.fillMaxWidth(),
            )
            if (!claimedToday) {
                RewardButton(
                    text = stringResource(R.string.daily_rewards_claim_double),
                    onClick = onClaimDouble,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun RewardDayTile(
    day: Int,
    isPast: Boolean,
    isToday: Boolean,
    iconRes: Int,
    isGrandPrize: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val colors = ArrowFlowTheme.colors
    val shape = RoundedCornerShape(GameTokens.Radius.md)
    val bg =
        when {
            isToday -> colors.primaryButtonFill.copy(alpha = 0.16f)
            isGrandPrize -> colors.ctaReward.copy(alpha = 0.20f)
            isPast -> colors.surfaceRaised
            else -> colors.surface
        }
    val borderColor =
        when {
            isToday -> colors.primaryButtonFill
            isGrandPrize -> colors.ctaReward
            else -> colors.boardBorder
        }
    Column(
        modifier =
            modifier
                .clip(shape)
                .background(bg, shape)
                .border(BorderStroke(if (isToday) 2.dp else 1.5.dp, borderColor), shape)
                .padding(vertical = 8.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = stringResource(R.string.daily_rewards_day_n, day),
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = if (isToday) colors.navSelected else colors.textMuted,
        )
        ArrowFlowIcon(
            resId = if (isPast) ArrowFlowIconRes.CheckCircle else iconRes,
            contentDescription = null,
            size = 28.dp,
        )
    }
}

private fun rewardIconForDay(day: Int): Int =
    when (day) {
        1 -> ArrowFlowIconRes.Coin
        2 -> ArrowFlowIconRes.Hint
        3 -> ArrowFlowIconRes.Undo
        4 -> ArrowFlowIconRes.CoinPile
        5 -> ArrowFlowIconRes.Shield
        6 -> ArrowFlowIconRes.Hint
        else -> ArrowFlowIconRes.Gift
    }

/**
 * Challenge Level intro popup for every 10th level (UI-13, matching `challenge level.webp`).
 */
@Composable
public fun ChallengeLevelPopup(
    levelIndex: Int,
    previewBoard: ArrowBoardUiModel,
    onStart: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = ArrowFlowTheme.colors
    GamePopup(
        title = stringResource(R.string.challenge_level_title, levelIndex),
        closeContentDescription = stringResource(R.string.home_close),
        onDismiss = onDismiss,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ArrowFlowIcon(resId = ArrowFlowIconRes.Crown, contentDescription = null, size = 44.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(3) {
                    ArrowFlowIcon(resId = ArrowFlowIconRes.Flame, contentDescription = null, size = 20.dp)
                }
            }
            Box(
                modifier =
                    Modifier
                        .clip(RoundedCornerShape(GameTokens.Radius.md))
                        .background(colors.boardPanel)
                        .border(BorderStroke(2.dp, colors.boardBorder), RoundedCornerShape(GameTokens.Radius.md))
                        .padding(6.dp),
            ) {
                ArrowBoard(
                    board = previewBoard,
                    onArrowTap = { onStart() },
                    modifier = Modifier.size(144.dp),
                )
            }
            Text(
                text = stringResource(R.string.challenge_level_big_board),
                style = MaterialTheme.typography.titleSmall,
                color = colors.navInk,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.challenge_level_reward),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textMuted,
                textAlign = TextAlign.Center,
            )
            GameButton(
                text = stringResource(R.string.challenge_level_start),
                onClick = onStart,
                leadingIconRes = ArrowFlowIconRes.Play,
                modifier = Modifier.fillMaxWidth(),
            )
            GameTextButton(
                text = stringResource(R.string.challenge_level_not_now),
                onClick = onDismiss,
                color = colors.textMuted,
            )
        }
    }
}
