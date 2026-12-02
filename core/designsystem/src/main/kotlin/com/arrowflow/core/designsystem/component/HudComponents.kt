package com.arrowflow.core.designsystem.component

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arrowflow.core.designsystem.theme.ArrowFlowTheme
import com.arrowflow.core.designsystem.theme.DisplayFontFamily
import com.arrowflow.core.designsystem.theme.GameTokens

private const val HEART_BREAK_FLASH_SCALE = 1.15f
private const val STAR_POP_DURATION_MS = 200
private const val STAR_POP_STEP_DELAY_MS = 150
private const val DEFAULT_MAX_LIVES = 3
private const val DEFAULT_TOTAL_STARS = 3

/**
 * Centered top bar (56dp, no redundant status-bar inset) matching UI Alignment §4.
 */
@Composable
public fun ArrowFlowTopBar(
    title: String,
    modifier: Modifier = Modifier,
    navigationIcon: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val colors = ArrowFlowTheme.colors
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = GameTokens.Sizes.topBarHeight)
                .padding(vertical = 6.dp),
    ) {
        if (navigationIcon != null) {
            Box(modifier = Modifier.align(Alignment.CenterStart)) {
                navigationIcon()
            }
        }
        Text(
            text = title,
            color = colors.navInk,
            style =
                MaterialTheme.typography.headlineMedium.copy(
                    fontFamily = DisplayFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 26.sp,
                ),
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.Center).padding(horizontal = 64.dp),
        )
        Row(
            modifier = Modifier.align(Alignment.CenterEnd),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            content = actions,
        )
    }
}

@Composable
public fun LevelPill(
    label: String,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
) {
    val colors = ArrowFlowTheme.colors
    val pillShape = RoundedCornerShape(GameTokens.Radius.pill)
    val borderColor = if (highlighted) colors.primaryButtonFill else colors.boardBorder

    Row(
        modifier =
            modifier
                .clip(pillShape)
                .background(colors.surface, pillShape)
                .border(BorderStroke(2.dp, borderColor), pillShape)
                .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            color = colors.navInk,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
public fun HeartsRow(
    lives: Int,
    contentDescription: String,
    modifier: Modifier = Modifier,
    maxLives: Int = DEFAULT_MAX_LIVES,
    breakingIndex: Int? = null,
) {
    val motion = ArrowFlowTheme.motion

    Row(
        modifier =
            modifier.semantics(mergeDescendants = true) {
                this.contentDescription = contentDescription
            },
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (index in 0 until maxLives) {
            val isFilled = index < lives
            val isBreaking = breakingIndex == index && !motion.reducedMotion
            val scale by animateFloatAsState(
                targetValue = if (isBreaking) HEART_BREAK_FLASH_SCALE else 1f,
                animationSpec =
                    tween(
                        durationMillis =
                            if (motion.reducedMotion) GameTokens.Motion.HEART_LOSS_MS / 2 else 140,
                    ),
                label = "heartScale",
            )
            ArrowFlowIcon(
                resId = if (isFilled) ArrowFlowIconRes.HeartFull else ArrowFlowIconRes.HeartEmpty,
                contentDescription = null,
                size = GameTokens.Sizes.iconDefault,
                modifier = Modifier.scale(scale),
            )
        }
    }
}

@Composable
public fun CoinPill(
    coins: Int,
    contentDescription: String,
    modifier: Modifier = Modifier,
    onAddClick: (() -> Unit)? = null,
) {
    val colors = ArrowFlowTheme.colors
    val pillShape = RoundedCornerShape(GameTokens.Radius.pill)

    Row(
        modifier =
            modifier
                .defaultMinSize(minWidth = MinTouchTargetSize, minHeight = MinTouchTargetSize)
                .clip(pillShape)
                .background(colors.surface, pillShape)
                .border(BorderStroke(2.dp, colors.boardBorder), pillShape)
                .then(
                    if (onAddClick != null) {
                        Modifier.clickable(role = Role.Button, onClick = onAddClick)
                    } else {
                        Modifier
                    },
                ).semantics(mergeDescendants = true) {
                    this.contentDescription = contentDescription
                }.padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ArrowFlowIcon(
            resId = ArrowFlowIconRes.Coin,
            contentDescription = null,
            size = 22.dp,
        )
        Text(
            text = coins.toString(),
            color = colors.navInk,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
        )
        if (onAddClick != null) {
            Text(
                text = "+",
                color = colors.primaryButtonFill,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            )
        }
    }
}

@Composable
public fun StreakPill(
    streakDays: Int,
    contentDescription: String,
    modifier: Modifier = Modifier,
    atRisk: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val colors = ArrowFlowTheme.colors
    val pillShape = RoundedCornerShape(GameTokens.Radius.pill)

    Row(
        modifier =
            modifier
                .defaultMinSize(minWidth = MinTouchTargetSize, minHeight = MinTouchTargetSize)
                .clip(pillShape)
                .background(colors.surface, pillShape)
                .border(BorderStroke(2.dp, colors.boardBorder), pillShape)
                .then(
                    if (onClick != null) {
                        Modifier.clickable(role = Role.Button, onClick = onClick)
                    } else {
                        Modifier
                    },
                ).semantics(mergeDescendants = true) {
                    this.contentDescription = contentDescription
                }.padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ArrowFlowIcon(
            resId = ArrowFlowIconRes.Flame,
            contentDescription = null,
            size = 22.dp,
            modifier = Modifier.alpha(if (atRisk) 0.45f else 1f),
        )
        Text(
            text = streakDays.toString(),
            color = colors.navInk,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
        )
    }
}

@Composable
public fun StarRating(
    earnedStars: Int,
    contentDescription: String,
    modifier: Modifier = Modifier,
    totalStars: Int = DEFAULT_TOTAL_STARS,
    arched: Boolean = false,
) {
    val motion = ArrowFlowTheme.motion

    Row(
        modifier =
            modifier.semantics(mergeDescendants = true) {
                this.contentDescription = contentDescription
            },
        horizontalArrangement = Arrangement.spacedBy(if (arched) 10.dp else 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (index in 0 until totalStars) {
            val isEarned = index < earnedStars
            val isCenter = arched && totalStars == 3 && index == 1
            val scale by animateFloatAsState(
                targetValue = if (isEarned) (if (isCenter) 1.18f else 1.04f) else 0.88f,
                animationSpec =
                    tween(
                        durationMillis =
                            if (motion.reducedMotion) STAR_POP_DURATION_MS / 2 else STAR_POP_DURATION_MS,
                        delayMillis = if (motion.reducedMotion) 0 else index * STAR_POP_STEP_DELAY_MS,
                    ),
                label = "starPop",
            )
            ArrowFlowIcon(
                resId = if (isEarned) ArrowFlowIconRes.StarFull else ArrowFlowIconRes.StarEmpty,
                contentDescription = null,
                size = if (arched) (if (isCenter) 52.dp else 42.dp) else 32.dp,
                modifier =
                    Modifier
                        .padding(bottom = if (isCenter) 14.dp else 0.dp)
                        .scale(scale),
            )
        }
    }
}

@Composable
public fun StatChip(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    val colors = ArrowFlowTheme.colors
    val shape = ArrowFlowTheme.shapes.chip

    Column(
        modifier =
            modifier
                .clip(shape)
                .background(colors.surfaceRaised, shape)
                .border(BorderStroke(1.5.dp, colors.boardBorder), shape)
                .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = label,
            color = colors.textMuted,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (value.isNotEmpty()) {
            Text(
                text = value,
                color = colors.navInk,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
