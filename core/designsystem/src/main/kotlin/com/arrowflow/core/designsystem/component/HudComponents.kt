package com.arrowflow.core.designsystem.component

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.arrowflow.core.designsystem.theme.ArrowFlowTheme
import com.arrowflow.core.designsystem.theme.GameTokens

private const val HEART_BREAK_FLASH_SCALE = 1.15f
private const val STAR_POP_DURATION_MS = 200
private const val STAR_POP_STEP_DELAY_MS = 150
private const val DEFAULT_MAX_LIVES = 3
private const val DEFAULT_TOTAL_STARS = 3

@OptIn(ExperimentalMaterial3Api::class)
@Composable
public fun ArrowFlowTopBar(
    title: String,
    modifier: Modifier = Modifier,
    navigationIcon: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val colors = ArrowFlowTheme.colors
    TopAppBar(
        title = {
            Text(
                text = title,
                color = colors.textMuted,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        modifier = modifier.defaultMinSize(minHeight = GameTokens.Sizes.topBarHeight),
        navigationIcon = {
            if (navigationIcon != null) {
                navigationIcon()
            }
        },
        actions = actions,
        colors =
            TopAppBarDefaults.topAppBarColors(
                containerColor = Color.Transparent,
                titleContentColor = colors.textMuted,
            ),
    )
}

@Composable
public fun LevelPill(
    label: String,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
) {
    val colors = ArrowFlowTheme.colors
    val pillShape = RoundedCornerShape(GameTokens.Radius.pill)
    val borderColor = if (highlighted) colors.ctaPrimary else colors.boardBorder

    Row(
        modifier =
            modifier
                .clip(pillShape)
                .background(colors.surface, pillShape)
                .border(BorderStroke(1.5.dp, borderColor), pillShape)
                .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            color = colors.textPrimary,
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
    val colors = ArrowFlowTheme.colors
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
            Icon(
                imageVector = if (isFilled) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                contentDescription = null,
                tint =
                    if (isFilled || breakingIndex == index) {
                        colors.danger
                    } else {
                        colors.textPrimary.copy(alpha = 0.30f)
                    },
                modifier = Modifier.size(GameTokens.Sizes.iconDefault).scale(scale),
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
                .border(BorderStroke(1.5.dp, colors.boardBorder), pillShape)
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
        Icon(
            imageVector = Icons.Rounded.MonetizationOn,
            contentDescription = null,
            tint = colors.ctaReward,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = coins.toString(),
            color = colors.textPrimary,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
        )
        if (onAddClick != null) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = null,
                tint = colors.ctaPrimary,
                modifier = Modifier.size(18.dp),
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
                .border(BorderStroke(1.5.dp, colors.boardBorder), pillShape)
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
        Icon(
            imageVector = Icons.Rounded.LocalFireDepartment,
            contentDescription = null,
            tint = if (atRisk) colors.textMuted.copy(alpha = 0.5f) else colors.ctaReward,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = streakDays.toString(),
            color = colors.textPrimary,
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
) {
    val colors = ArrowFlowTheme.colors
    val motion = ArrowFlowTheme.motion

    Row(
        modifier =
            modifier.semantics(mergeDescendants = true) {
                this.contentDescription = contentDescription
            },
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (index in 0 until totalStars) {
            val isEarned = index < earnedStars
            val scale by animateFloatAsState(
                targetValue = if (isEarned) 1f else 0.92f,
                animationSpec =
                    tween(
                        durationMillis =
                            if (motion.reducedMotion) STAR_POP_DURATION_MS / 2 else STAR_POP_DURATION_MS,
                        delayMillis = if (motion.reducedMotion) 0 else index * STAR_POP_STEP_DELAY_MS,
                    ),
                label = "starPop",
            )
            Icon(
                imageVector = if (isEarned) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                contentDescription = null,
                tint = if (isEarned) colors.star else colors.textMuted.copy(alpha = 0.45f),
                modifier = Modifier.size(32.dp).scale(scale),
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
                .border(BorderStroke(1.dp, colors.boardBorder), shape)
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
        Text(
            text = value,
            color = colors.textPrimary,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
