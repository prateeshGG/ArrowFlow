package com.arrowflow.core.designsystem.component

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.arrowflow.core.designsystem.theme.ArrowFlowTheme

private val RoundButtonSize = 52.dp
private val BadgeMinSize = 22.dp
private const val LIP_DARKEN_RATIO = 0.22f
private const val DISABLED_ICON_ALPHA = 0.40f

@Composable
public fun RoundIconButton(
    @DrawableRes iconRes: Int,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    containerColor: Color = ArrowFlowTheme.colors.surface,
    badgeCount: Int? = null,
    badgeColor: Color = ArrowFlowTheme.colors.dangerCoral,
) {
    RoundIconButtonShell(
        contentDescription = contentDescription,
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        containerColor = containerColor,
        badgeCount = badgeCount,
        badgeColor = badgeColor,
    ) {
        ArrowFlowIcon(
            resId = iconRes,
            contentDescription = null,
            size = 26.dp,
        )
    }
}

@Composable
public fun RoundIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color = ArrowFlowTheme.colors.textPrimary,
    containerColor: Color = ArrowFlowTheme.colors.surface,
    badgeCount: Int? = null,
    badgeColor: Color = ArrowFlowTheme.colors.dangerCoral,
) {
    RoundIconButtonShell(
        contentDescription = contentDescription,
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        containerColor = containerColor,
        badgeCount = badgeCount,
        badgeColor = badgeColor,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(24.dp),
        )
    }
}

@Composable
private fun RoundIconButtonShell(
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier,
    enabled: Boolean,
    containerColor: Color,
    badgeCount: Int?,
    badgeColor: Color,
    iconContent: @Composable () -> Unit,
) {
    val colors = ArrowFlowTheme.colors
    val motion = ArrowFlowTheme.motion
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val lipColor = lerp(containerColor, Color.Black, LIP_DARKEN_RATIO)
    val pressOffset = if (isPressed && enabled && !motion.reducedMotion) 2.dp else 0.dp

    Box(
        modifier =
            modifier
                .defaultMinSize(minWidth = RoundButtonSize, minHeight = RoundButtonSize)
                .alpha(if (enabled) 1f else DISABLED_ICON_ALPHA)
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    enabled = enabled,
                    role = Role.Button,
                    onClick = onClick,
                ).semantics(mergeDescendants = true) {
                    this.contentDescription = contentDescription
                },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier =
                Modifier
                    .size(RoundButtonSize)
                    .clip(CircleShape)
                    .background(lipColor, CircleShape)
                    .padding(bottom = if (isPressed && !motion.reducedMotion) 1.dp else 3.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier =
                    Modifier
                        .size(RoundButtonSize)
                        .offset(y = pressOffset)
                        .clip(CircleShape)
                        .background(containerColor, CircleShape)
                        .border(BorderStroke(2.dp, colors.boardBorder), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                iconContent()
            }
        }

        if (badgeCount != null && badgeCount > 0) {
            Box(
                modifier =
                    Modifier
                        .align(Alignment.TopEnd)
                        .defaultMinSize(minWidth = BadgeMinSize, minHeight = BadgeMinSize)
                        .clip(CircleShape)
                        .background(badgeColor, CircleShape)
                        .padding(horizontal = 6.dp, vertical = 1.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = badgeCount.toString(),
                    color = colors.onPrimaryButton,
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
    }
}
