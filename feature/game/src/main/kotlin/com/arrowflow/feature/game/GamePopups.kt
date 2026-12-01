package com.arrowflow.feature.game

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.arrowflow.core.designsystem.component.ArrowFlowSheet
import com.arrowflow.core.designsystem.component.CandyButton
import com.arrowflow.core.designsystem.component.CandyButtonVariant
import com.arrowflow.core.designsystem.component.GameButton
import com.arrowflow.core.designsystem.component.GamePopup
import com.arrowflow.core.designsystem.component.GameSecondaryButton
import com.arrowflow.core.designsystem.component.GameTextButton
import com.arrowflow.core.designsystem.component.GameToggle
import com.arrowflow.core.designsystem.component.HeartsRow
import com.arrowflow.core.designsystem.component.RewardButton
import com.arrowflow.core.designsystem.component.StarRating
import com.arrowflow.core.designsystem.component.StatChip
import com.arrowflow.core.designsystem.component.StreakPill
import com.arrowflow.core.designsystem.theme.ArrowFlowTheme
import com.arrowflow.core.designsystem.theme.GameTokens

@Composable
internal fun PausePopup(
    state: GameUiState,
    onResume: () -> Unit,
    onRestart: () -> Unit,
    onHome: () -> Unit,
    onToggleSound: (Boolean) -> Unit,
    onToggleHaptics: (Boolean) -> Unit,
) {
    val colors = ArrowFlowTheme.colors
    GamePopup(
        title = stringResource(R.string.game_paused_title),
        closeContentDescription = stringResource(R.string.game_close),
        onDismiss = onResume,
    ) {
        GameButton(
            text = stringResource(R.string.game_resume),
            onClick = onResume,
            leadingIcon = Icons.Rounded.PlayArrow,
            modifier = Modifier.fillMaxWidth(),
        )
        CandyButton(
            text = stringResource(R.string.game_restart),
            onClick = onRestart,
            variant = CandyButtonVariant.DANGER,
            leadingIcon = Icons.Rounded.Refresh,
            modifier = Modifier.fillMaxWidth(),
        )
        GameSecondaryButton(
            text = stringResource(R.string.game_home),
            onClick = onHome,
            leadingIcon = Icons.Rounded.Home,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Rounded.VolumeUp, contentDescription = null, tint = colors.ctaPrimary)
                GameToggle(
                    checked = state.soundEnabled,
                    onCheckedChange = onToggleSound,
                    contentDescription = stringResource(R.string.game_sound),
                )
                Text(stringResource(R.string.game_sound), style = MaterialTheme.typography.bodyMedium)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Rounded.Vibration, contentDescription = null, tint = colors.ctaPrimary)
                GameToggle(
                    checked = state.hapticsEnabled,
                    onCheckedChange = onToggleHaptics,
                    contentDescription = stringResource(R.string.game_haptics),
                )
                Text(stringResource(R.string.game_haptics), style = MaterialTheme.typography.bodyMedium)
            }
        }
        Text(
            text = stringResource(R.string.game_paused_footer, state.levelIndex, state.lives),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textMuted,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
    }
}

@Composable
internal fun WinPopup(
    state: GameUiState,
    onNextLevel: () -> Unit,
    onWatchDoubleCoins: () -> Unit,
    onReplay: () -> Unit,
    onChallengeFriend: () -> Unit,
    onBackToDaily: () -> Unit,
) {
    val colors = ArrowFlowTheme.colors
    GamePopup(
        title =
            stringResource(
                if (state.isDaily) R.string.game_daily_complete_title else R.string.game_complete_title,
            ),
        closeContentDescription = stringResource(R.string.game_close),
        onDismiss = if (state.isDaily) onBackToDaily else onNextLevel,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            StarRating(
                earnedStars = state.earnedStars,
                contentDescription = "${state.earnedStars} stars",
            )
            WinRewardSummary(state = state)
            WinActionButtons(
                state = state,
                onNextLevel = onNextLevel,
                onWatchDoubleCoins = onWatchDoubleCoins,
                onReplay = onReplay,
                onChallengeFriend = onChallengeFriend,
                onBackToDaily = onBackToDaily,
            )
        }
    }
}

@Composable
private fun WinRewardSummary(state: GameUiState) {
    val colors = ArrowFlowTheme.colors
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.Rounded.MonetizationOn, contentDescription = null, tint = colors.ctaReward)
            Text(
                text = stringResource(R.string.game_coins_earned, state.earnedCoins),
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = colors.textPrimary,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (state.mistakes == 0) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = colors.ctaPrimary)
                Text(stringResource(R.string.game_perfect_clear), style = MaterialTheme.typography.bodyLarge)
            } else {
                Text(
                    text = stringResource(R.string.game_mistakes_count, state.mistakes),
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.textMuted,
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatChip(label = stringResource(R.string.game_time_label, formatTime(state.elapsedMs)), value = "")
            if (state.streakDays > 0) {
                StreakPill(
                    streakDays = state.streakDays,
                    contentDescription = "${state.streakDays} streak",
                )
            }
        }
        if (state.isDaily && state.dailyScore != null) {
            Text(
                text = stringResource(R.string.game_daily_score_label, state.dailyScore),
                style = MaterialTheme.typography.titleLarge,
                color = colors.ctaPrimary,
            )
        }
    }
}

@Composable
private fun WinActionButtons(
    state: GameUiState,
    onNextLevel: () -> Unit,
    onWatchDoubleCoins: () -> Unit,
    onReplay: () -> Unit,
    onChallengeFriend: () -> Unit,
    onBackToDaily: () -> Unit,
) {
    val colors = ArrowFlowTheme.colors
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (state.isDaily) {
            GameButton(
                text = stringResource(R.string.game_back_to_daily),
                onClick = onBackToDaily,
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            GameButton(
                text = stringResource(R.string.game_next_level),
                onClick = onNextLevel,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (!state.doubleCoinsClaimed) {
            RewardButton(
                text = stringResource(R.string.game_watch_ad_double),
                onClick = onWatchDoubleCoins,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            GameTextButton(text = stringResource(R.string.game_replay), onClick = onReplay)
            GameTextButton(text = stringResource(R.string.game_challenge_friend), onClick = onChallengeFriend)
        }
        if (state.showResultBanner) {
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(RoundedCornerShape(GameTokens.Radius.sm))
                        .background(colors.surfaceRaised)
                        .border(BorderStroke(1.dp, colors.boardBorder), RoundedCornerShape(GameTokens.Radius.sm)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.game_banner_result_slot),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textMuted,
                )
            }
        }
    }
}

@Composable
internal fun OutOfHeartsPopup(
    state: GameUiState,
    onWatchAdHeart: () -> Unit,
    onUseCoinsHeart: () -> Unit,
    onTryAgain: () -> Unit,
) {
    val colors = ArrowFlowTheme.colors
    GamePopup(
        title = stringResource(R.string.game_out_of_hearts),
        closeContentDescription = stringResource(R.string.game_close),
        onDismiss = onTryAgain,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            HeartsRow(lives = 0, contentDescription = "0 hearts", maxLives = state.maxLives)
            Icon(
                imageVector = Icons.Rounded.FavoriteBorder,
                contentDescription = null,
                tint = colors.danger,
                modifier = Modifier.size(44.dp),
            )
            Text(
                text = stringResource(R.string.game_so_close, state.remainingArrows),
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary,
                textAlign = TextAlign.Center,
            )
            GameButton(
                text = stringResource(R.string.game_watch_ad_heart),
                onClick = onWatchAdHeart,
                leadingIcon = Icons.Rounded.PlayArrow,
                modifier = Modifier.fillMaxWidth(),
            )
            RewardButton(
                text = stringResource(R.string.game_use_coins_heart, state.extraLifeCoinPrice),
                onClick = onUseCoinsHeart,
                modifier = Modifier.fillMaxWidth(),
            )
            GameTextButton(
                text = stringResource(R.string.game_try_again),
                onClick = onTryAgain,
                color = colors.textMuted,
            )
            Text(
                text = stringResource(R.string.game_tip_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textMuted,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
internal fun NeedBoosterSheet(
    isHint: Boolean,
    coinPrice: Int,
    onWatchAd: () -> Unit,
    onUseCoins: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = ArrowFlowTheme.colors
    ArrowFlowSheet(
        title = stringResource(if (isHint) R.string.game_need_hint_title else R.string.game_need_undo_title),
        closeContentDescription = stringResource(R.string.game_close),
        onDismiss = onDismiss,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = if (isHint) Icons.Rounded.Lightbulb else Icons.Rounded.Undo,
                contentDescription = null,
                tint = colors.ctaReward,
                modifier = Modifier.size(44.dp),
            )
            Text(
                text = stringResource(if (isHint) R.string.game_no_hints_left else R.string.game_no_undos_left),
                style = MaterialTheme.typography.bodyLarge,
                color = colors.textMuted,
            )
            GameButton(
                text = stringResource(if (isHint) R.string.game_watch_ad_hint else R.string.game_watch_ad_undo),
                onClick = onWatchAd,
                leadingIcon = Icons.Rounded.PlayArrow,
                modifier = Modifier.fillMaxWidth(),
            )
            RewardButton(
                text =
                    stringResource(
                        if (isHint) R.string.game_use_coins_hint else R.string.game_use_coins_undo,
                        coinPrice,
                    ),
                onClick = onUseCoins,
                modifier = Modifier.fillMaxWidth(),
            )
            GameTextButton(
                text = stringResource(R.string.game_maybe_later),
                onClick = onDismiss,
                color = colors.textMuted,
            )
            Text(
                text = stringResource(R.string.game_hint_tip),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textMuted,
            )
        }
    }
}

@Composable
internal fun ChallengeFriendPopup(
    state: GameUiState,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val formatted = formatTime(state.elapsedMs)
    val shareText = stringResource(R.string.game_share_message, state.levelIndex, formatted)
    GamePopup(
        title = stringResource(R.string.game_challenge_friend),
        closeContentDescription = stringResource(R.string.game_close),
        onDismiss = onDismiss,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            StarRating(earnedStars = state.earnedStars, contentDescription = "${state.earnedStars} stars")
            Text(
                text = shareText,
                style = MaterialTheme.typography.bodyLarge,
                color = ArrowFlowTheme.colors.textPrimary,
                textAlign = TextAlign.Center,
            )
            GameButton(
                text = stringResource(R.string.game_challenge_friend),
                onClick = {
                    val intent =
                        Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, shareText)
                        }
                    runCatching { context.startActivity(Intent.createChooser(intent, shareText)) }
                    onDismiss()
                },
                leadingIcon = Icons.Rounded.Share,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

private fun formatTime(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return "%d:%02d".format(mins, secs)
}
