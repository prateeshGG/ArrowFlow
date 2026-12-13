package com.arrowflow.feature.game

import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.style.TextDecoration
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.arrowflow.core.designsystem.component.drawSoundGlyph
import com.arrowflow.core.designsystem.component.drawRestartGlyph
import com.arrowflow.core.designsystem.component.drawPlayGlyph
import com.arrowflow.core.designsystem.component.drawMusicGlyph
import com.arrowflow.core.designsystem.component.drawHomeGlyph
import com.arrowflow.core.designsystem.component.drawHapticsGlyph
import com.arrowflow.core.designsystem.component.ReferenceTone
import com.arrowflow.core.designsystem.component.ReferenceToggle
import com.arrowflow.core.designsystem.component.ReferenceTitle
import com.arrowflow.core.designsystem.component.ReferencePopupSpec
import com.arrowflow.core.designsystem.component.ReferenceDialog
import com.arrowflow.core.designsystem.component.ReferenceButton
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.arrowflow.core.designsystem.component.ArrowBoard
import com.arrowflow.core.designsystem.component.ArrowFlowIcon
import com.arrowflow.core.designsystem.component.ArrowFlowIconRes
import com.arrowflow.core.designsystem.component.ArrowFlowSheet
import com.arrowflow.core.designsystem.component.CandyButton
import com.arrowflow.core.designsystem.component.CandyButtonVariant
import com.arrowflow.core.designsystem.component.GameButton
import com.arrowflow.core.designsystem.component.GamePopup
import com.arrowflow.core.designsystem.component.GameSecondaryButton
import com.arrowflow.core.designsystem.component.GameTextButton
import com.arrowflow.core.designsystem.component.HeartsRow
import com.arrowflow.core.designsystem.component.RewardButton
import com.arrowflow.core.designsystem.component.StarRating
import com.arrowflow.core.designsystem.component.StatChip
import com.arrowflow.core.designsystem.component.StreakPill
import com.arrowflow.core.designsystem.theme.ArrowFlowTheme
import com.arrowflow.core.designsystem.theme.BodyFontFamily
import com.arrowflow.core.designsystem.theme.GameTokens

@Composable
internal fun PausePopup(
    state: GameUiState,
    onResume: () -> Unit,
    onRestart: () -> Unit,
    onHome: () -> Unit,
    onToggleSound: (Boolean) -> Unit,
    onToggleHaptics: (Boolean) -> Unit,
    onToggleMusic: (Boolean) -> Unit = {},
) {
    val on = stringResource(R.string.game_toggle_on)
    val off = stringResource(R.string.game_toggle_off)
    ReferenceDialog(onDismiss = onResume) {
        Spacer(modifier = Modifier.height(PAUSE_TOP_GAP))
        ReferenceTitle(text = stringResource(R.string.game_paused_title).uppercase())
        Spacer(modifier = Modifier.height(PAUSE_TITLE_GAP))
        Column(verticalArrangement = Arrangement.spacedBy(PAUSE_BUTTON_GAP)) {
            ReferenceButton(
                text = stringResource(R.string.game_resume),
                onClick = onResume,
                tone = ReferenceTone.Teal,
                icon = { drawPlayGlyph(it) },
            )
            ReferenceButton(
                text = stringResource(R.string.game_restart),
                onClick = onRestart,
                tone = ReferenceTone.Coral,
                icon = { drawRestartGlyph(it) },
            )
            ReferenceButton(
                text = stringResource(R.string.game_home),
                onClick = onHome,
                tone = ReferenceTone.Periwinkle,
                icon = { drawHomeGlyph(it) },
            )
        }
        Spacer(modifier = Modifier.height(PAUSE_BUTTONS_TO_TOGGLES))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            ReferenceToggle(
                label = stringResource(R.string.game_sound),
                enabled = state.soundEnabled,
                stateOn = on,
                stateOff = off,
                onClick = { onToggleSound(!state.soundEnabled) },
                icon = { enabled, outline -> drawSoundGlyph(enabled, outline) },
            )
            ReferenceToggle(
                label = stringResource(R.string.game_music),
                enabled = state.musicEnabled,
                stateOn = on,
                stateOff = off,
                onClick = { onToggleMusic(!state.musicEnabled) },
                icon = { enabled, outline -> drawMusicGlyph(enabled, outline) },
            )
            ReferenceToggle(
                label = stringResource(R.string.game_haptics),
                enabled = state.hapticsEnabled,
                stateOn = on,
                stateOff = off,
                onClick = { onToggleHaptics(!state.hapticsEnabled) },
                icon = { enabled, outline -> drawHapticsGlyph(enabled, outline) },
            )
        }
        Spacer(modifier = Modifier.height(PAUSE_TOGGLES_TO_FOOTER))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy((-2).dp),
        ) {
            Text(
                text = stringResource(R.string.game_paused_footer, state.levelIndex, state.lives),
                style =
                    androidx.compose.ui.text.TextStyle(
                        fontFamily = com.arrowflow.core.designsystem.theme.DisplayFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 15.5.sp,
                        color = ReferencePopupSpec.Ink,
                    ),
            )
            Spacer(modifier = Modifier.width(7.dp))
            repeat(state.lives.coerceIn(0, MAX_FOOTER_HEARTS)) {
                ArrowFlowIcon(resId = ArrowFlowIconRes.HeartFull, contentDescription = null, size = 16.dp)
            }
        }
        Spacer(modifier = Modifier.height(PAUSE_BOTTOM_GAP))
    }
}

private val PAUSE_TOP_GAP = 17.5.dp
private val PAUSE_TITLE_GAP = 12.dp
private val PAUSE_BUTTON_GAP = 7.3.dp
private val PAUSE_BUTTONS_TO_TOGGLES = 15.7.dp
private val PAUSE_TOGGLES_TO_FOOTER = 25.4.dp
private val PAUSE_BOTTOM_GAP = 21.1.dp

private const val MAX_FOOTER_HEARTS = 5

@Composable
internal fun WinPopup(
    state: GameUiState,
    onNextLevel: () -> Unit,
    onWatchDoubleCoins: () -> Unit,
    onReplay: () -> Unit,
    onChallengeFriend: () -> Unit,
    onBackToDaily: () -> Unit,
) {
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
                arched = true,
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
        val motion = ArrowFlowTheme.motion
        var coinTarget by remember(state.earnedCoins) { mutableIntStateOf(if (motion.reducedMotion) state.earnedCoins else 0) }
        LaunchedEffect(state.earnedCoins) { coinTarget = state.earnedCoins }
        val animatedCoins by animateIntAsState(
            targetValue = coinTarget,
            animationSpec = tween(durationMillis = motion.scaledDuration(GameTokens.Motion.COUNT_UP_MS)),
            label = "coinCountUp",
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ArrowFlowIcon(resId = ArrowFlowIconRes.Coin, contentDescription = null, size = 28.dp)
            Text(
                text = stringResource(R.string.game_coins_earned, animatedCoins),
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                color = colors.navInk,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (state.mistakes == 0) {
                ArrowFlowIcon(resId = ArrowFlowIconRes.CheckCircle, contentDescription = null, size = 22.dp)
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
                color = colors.navSelected,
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
            BumpIllustration(modifier = Modifier.padding(vertical = 4.dp))
            Text(
                text = stringResource(R.string.game_so_close, state.remainingArrows),
                style = MaterialTheme.typography.titleMedium,
                color = colors.navInk,
                textAlign = TextAlign.Center,
            )
            GameButton(
                text = stringResource(R.string.game_watch_ad_heart),
                onClick = onWatchAdHeart,
                leadingIconRes = ArrowFlowIconRes.PlayReward,
                modifier = Modifier.fillMaxWidth(),
            )
            CandyButton(
                text = stringResource(R.string.game_use_coins_heart, state.extraLifeCoinPrice),
                onClick = onUseCoinsHeart,
                variant = CandyButtonVariant.REWARD,
                leadingIconRes = ArrowFlowIconRes.Coin,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                text = stringResource(R.string.game_try_again),
                style = MaterialTheme.typography.titleSmall,
                color = colors.textMuted,
                textDecoration = TextDecoration.Underline,
                modifier =
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable(onClick = onTryAgain)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
            )
            Text(
                text = stringResource(R.string.game_tip_hint),
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = BodyFontFamily),
                color = colors.textMuted,
                textAlign = TextAlign.Center,
                modifier =
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color(0xFFE3F0EE))
                        .padding(horizontal = 12.dp, vertical = 4.dp),
            )
        }
    }
}

/** Two arrows colliding with a red spark, as in the Out of Hearts reference. */
@Composable
private fun BumpIllustration(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(width = 200.dp, height = 56.dp)) {
        val cy = size.height / 2f
        val stroke = 14.dp.toPx()
        val head = 22.dp.toPx()
        drawBumpArrow(
            start = Offset(size.width * 0.04f, cy),
            end = Offset(size.width * 0.50f, cy),
            color = Color(0xFFFF7E67),
            stroke = stroke,
            head = head,
        )
        drawBumpArrow(
            start = Offset(size.width * 0.96f, cy),
            end = Offset(size.width * 0.54f, cy),
            color = Color(0xFF6F7694),
            stroke = stroke,
            head = head,
        )
        val spark = Color(0xFFFF5A5F)
        val sx = size.width * 0.52f
        for (angle in listOf(-60.0, 0.0, 60.0)) {
            val rad = Math.toRadians(angle)
            val dx = kotlin.math.cos(rad).toFloat()
            val dy = kotlin.math.sin(rad).toFloat()
            drawLine(
                color = spark,
                start = Offset(sx + dx * 22.dp.toPx(), cy + dy * 22.dp.toPx() - 6.dp.toPx()),
                end = Offset(sx + dx * 32.dp.toPx(), cy + dy * 32.dp.toPx() - 6.dp.toPx()),
                strokeWidth = 3.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }
    }
}

private fun DrawScope.drawBumpArrow(start: Offset, end: Offset, color: Color, stroke: Float, head: Float) {
    drawLine(color = color, start = start, end = end, strokeWidth = stroke, cap = StrokeCap.Round)
    val delta = end - start
    val length = delta.getDistance()
    if (length == 0f) return
    val u = delta / length
    val n = Offset(-u.y, u.x)
    val tip = end + u * (head * 0.5f)
    val base = end - u * (head * 0.5f)
    val path =
        Path().apply {
            moveTo(tip.x, tip.y)
            lineTo(base.x + n.x * head * 0.6f, base.y + n.y * head * 0.6f)
            lineTo(base.x - n.x * head * 0.6f, base.y - n.y * head * 0.6f)
            close()
        }
    drawPath(path, color)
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
            ArrowFlowIcon(
                resId = if (isHint) ArrowFlowIconRes.Hint else ArrowFlowIconRes.Undo,
                contentDescription = null,
                size = 48.dp,
            )
            Text(
                text = stringResource(if (isHint) R.string.game_no_hints_left else R.string.game_no_undos_left),
                style = MaterialTheme.typography.bodyLarge,
                color = colors.textMuted,
            )
            GameButton(
                text = stringResource(if (isHint) R.string.game_watch_ad_hint else R.string.game_watch_ad_undo),
                onClick = onWatchAd,
                leadingIconRes = ArrowFlowIconRes.PlayReward,
                modifier = Modifier.fillMaxWidth(),
            )
            CandyButton(
                text =
                    stringResource(
                        if (isHint) R.string.game_use_coins_hint else R.string.game_use_coins_undo,
                        coinPrice,
                    ),
                onClick = onUseCoins,
                variant = CandyButtonVariant.REWARD,
                leadingIconRes = ArrowFlowIconRes.Coin,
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
    val shareText =
        if (state.isDaily) {
            stringResource(R.string.game_share_daily_message, formatted)
        } else {
            stringResource(R.string.game_share_message, state.levelIndex, formatted)
        }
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
            StarRating(earnedStars = state.earnedStars, contentDescription = "${state.earnedStars} stars", arched = true)
            Text(
                text = shareText,
                style = MaterialTheme.typography.bodyLarge,
                color = ArrowFlowTheme.colors.textPrimary,
                textAlign = TextAlign.Center,
            )
            ArrowBoard(
                board = state.initialBoard.takeIf { it.arrows.isNotEmpty() } ?: state.board,
                onArrowTap = {},
                modifier = Modifier.size(144.dp),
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
                leadingIconRes = ArrowFlowIconRes.Share,
                modifier = Modifier.fillMaxWidth(),
            )
            GameSecondaryButton(
                text = stringResource(R.string.game_copy_link),
                onClick = {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cm?.setPrimaryClip(ClipData.newPlainText("arrowflow_challenge", shareText))
                    onDismiss()
                },
                leadingIconRes = ArrowFlowIconRes.CopyLink,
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
