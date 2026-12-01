package com.arrowflow.core.designsystem.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.arrowflow.core.designsystem.theme.ArrowFlowTheme
import com.arrowflow.core.designsystem.theme.GameTokens

private const val DOT_GRID_SPACING_DP = 24f
private const val DOT_GRID_RADIUS_DP = 1.6f
private const val PROGRESS_TRACK_ALPHA = 0.15f
private const val HIGHLIGHT_ROW_ALPHA = 0.14f

@Composable
public fun DotGridBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = ArrowFlowTheme.colors
    Box(modifier = modifier.background(colors.bg)) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val step = DOT_GRID_SPACING_DP.dp.toPx()
            val radius = DOT_GRID_RADIUS_DP.dp.toPx()
            var y = step / 2f
            while (y < size.height) {
                var x = step / 2f
                while (x < size.width) {
                    drawCircle(color = colors.gridDot, radius = radius, center = Offset(x, y))
                    x += step
                }
                y += step
            }
        }
        content()
    }
}

@Composable
public fun GameButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isLoading: Boolean = false,
    leadingIcon: ImageVector? = null,
    contentDescription: String? = null,
) {
    CandyButton(
        text = text,
        onClick = onClick,
        modifier = modifier,
        variant = CandyButtonVariant.PRIMARY,
        enabled = enabled,
        isLoading = isLoading,
        leadingIcon = leadingIcon,
        contentDescription = contentDescription,
    )
}

@Composable
public fun RewardButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isLoading: Boolean = false,
    contentDescription: String? = null,
) {
    CandyButton(
        text = text,
        onClick = onClick,
        modifier = modifier,
        variant = CandyButtonVariant.REWARD,
        enabled = enabled,
        isLoading = isLoading,
        contentDescription = contentDescription,
    )
}

@Composable
public fun GameSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
    contentDescription: String? = null,
) {
    CandyButton(
        text = text,
        onClick = onClick,
        modifier = modifier,
        variant = CandyButtonVariant.SECONDARY,
        enabled = enabled,
        leadingIcon = leadingIcon,
        contentDescription = contentDescription,
    )
}

@Composable
public fun GameTextButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = ArrowFlowTheme.colors.ctaPrimary,
) {
    TextButton(
        onClick = onClick,
        modifier =
            modifier.defaultMinSize(
                minWidth = GameTokens.Sizes.minTouchTarget,
                minHeight = GameTokens.Sizes.minTouchTarget,
            ),
    ) {
        Text(
            text = text,
            color = color,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
public fun GameCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    GlassCard(modifier = modifier, onClick = onClick, content = content)
}

@Composable
public fun GamePopup(
    title: String,
    closeContentDescription: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    ArrowFlowDialog(
        title = title,
        closeContentDescription = closeContentDescription,
        onDismiss = onDismiss,
        modifier = modifier,
        content = content,
    )
}

@Composable
public fun GameTopBar(
    title: String,
    modifier: Modifier = Modifier,
    navigationIcon: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    ArrowFlowTopBar(
        title = title,
        modifier = modifier,
        navigationIcon = navigationIcon,
        actions = actions,
    )
}

@Composable
public fun GameTabBar(
    selectedTab: ArrowFlowNavTab,
    onSelectTab: (ArrowFlowNavTab) -> Unit,
    modifier: Modifier = Modifier,
    items: List<BottomNavTabItem> = ArrowFlowNavTab.primaryTabs.map { BottomNavTabItem(it) },
) {
    ArrowFlowBottomNav(
        selectedTab = selectedTab,
        onSelectTab = onSelectTab,
        modifier = modifier,
        items = items,
    )
}

@Composable
public fun GameChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ArrowFlowTheme.colors
    val shape = RoundedCornerShape(GameTokens.Radius.pill)
    val bg = if (selected) colors.ctaPrimary else colors.surface
    val fg = if (selected) colors.onPrimaryButton else colors.textMuted
    val border = if (selected) colors.ctaPrimary else colors.boardBorder

    Box(
        modifier =
            modifier
                .defaultMinSize(
                    minWidth = GameTokens.Sizes.minTouchTarget,
                    minHeight = GameTokens.Sizes.chipHeight,
                ).clip(shape)
                .background(bg, shape)
                .border(BorderStroke(1.5.dp, border), shape)
                .clickable(role = Role.Tab, onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = fg,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
public fun GameProgress(
    progress: Float,
    modifier: Modifier = Modifier,
    fillColor: Color = ArrowFlowTheme.colors.ctaPrimary,
) {
    val colors = ArrowFlowTheme.colors
    val shape = RoundedCornerShape(GameTokens.Radius.pill)
    val clamped = progress.coerceIn(0f, 1f)

    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .height(GameTokens.Sizes.progressBarHeight)
                .clip(shape)
                .background(colors.textPrimary.copy(alpha = PROGRESS_TRACK_ALPHA), shape)
                .border(BorderStroke(1.dp, colors.boardBorder), shape),
    ) {
        if (clamped > 0f) {
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth(clamped)
                        .height(GameTokens.Sizes.progressBarHeight)
                        .clip(shape)
                        .background(fillColor, shape),
            )
        }
    }
}

@Composable
public fun GameRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    highlighted: Boolean = false,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    val colors = ArrowFlowTheme.colors
    val shape = RoundedCornerShape(GameTokens.Radius.md)
    val bg = if (highlighted) colors.ctaPrimary.copy(alpha = HIGHLIGHT_ROW_ALPHA) else colors.surface
    val border = if (highlighted) colors.ctaPrimary else colors.boardBorder

    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = GameTokens.Sizes.listRowHeight)
                .clip(shape)
                .background(bg, shape)
                .border(BorderStroke(1.dp, border), shape)
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (leading != null) {
            leading()
        }
        androidx.compose.foundation.layout.Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = colors.textPrimary,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    color = colors.textMuted,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (trailing != null) {
            trailing()
        }
    }
}

@Composable
public fun GameToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier,
    activeColor: Color = ArrowFlowTheme.colors.ctaPrimary,
) {
    val colors = ArrowFlowTheme.colors
    val motion = ArrowFlowTheme.motion
    val trackColor by animateColorAsState(
        targetValue = if (checked) activeColor else colors.boardBorder,
        animationSpec = tween(durationMillis = motion.scaledDuration(GameTokens.Motion.MICRO_MS)),
        label = "toggleTrack",
    )

    Box(
        modifier =
            modifier
                .defaultMinSize(
                    minWidth = GameTokens.Sizes.minTouchTarget,
                    minHeight = GameTokens.Sizes.minTouchTarget,
                ).clickable(role = Role.Switch) { onCheckedChange(!checked) }
                .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier =
                Modifier
                    .width(GameTokens.Sizes.toggleWidth)
                    .height(GameTokens.Sizes.toggleHeight)
                    .clip(RoundedCornerShape(GameTokens.Radius.pill))
                    .background(trackColor),
            contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart,
        ) {
            Box(
                modifier =
                    Modifier
                        .padding(horizontal = 3.dp)
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(Color.White),
            )
        }
    }
}

@Composable
public fun GameBanner(
    message: String,
    modifier: Modifier = Modifier,
    icon: ImageVector = Icons.Rounded.WarningAmber,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null,
) {
    val colors = ArrowFlowTheme.colors
    val shape = RoundedCornerShape(GameTokens.Radius.md)
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = GameTokens.Sizes.bannerHeight)
                .clip(shape)
                .background(colors.bannerBg, shape)
                .border(BorderStroke(1.dp, colors.ctaReward), shape)
                .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.onRewardButton,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = message,
            color = colors.onRewardButton,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (actionLabel != null && onActionClick != null) {
            GameTextButton(text = actionLabel, onClick = onActionClick, color = colors.ctaPrimary)
        }
    }
}

@Composable
public fun GameToast(
    message: String,
    modifier: Modifier = Modifier,
) {
    val colors = ArrowFlowTheme.colors
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(GameTokens.Radius.pill),
        color = colors.textPrimary,
        contentColor = colors.surface,
        shadowElevation = GameTokens.Elevation.level2,
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
        )
    }
}

@Composable
public fun ArrowFlowWordmark(
    title: String,
    modifier: Modifier = Modifier,
) {
    val colors = ArrowFlowTheme.colors
    val palette = ArrowFlowTheme.palette
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.Bold),
            color = colors.textPrimary,
        )
        Spacer(modifier = Modifier.width(6.dp))
        Canvas(modifier = Modifier.size(28.dp)) {
            val accent = palette.arrowTokens.getOrNull(2)?.fill ?: colors.danger
            val stroke = size.minDimension * 0.20f
            val path =
                Path().apply {
                    moveTo(size.width * 0.15f, size.height * 0.72f)
                    quadraticTo(size.width * 0.45f, size.height * 0.20f, size.width * 0.78f, size.height * 0.35f)
                }
            drawPath(path, accent, style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
            val head =
                Path().apply {
                    moveTo(size.width * 0.92f, size.height * 0.42f)
                    lineTo(size.width * 0.68f, size.height * 0.18f)
                    lineTo(size.width * 0.64f, size.height * 0.56f)
                    close()
                }
            drawPath(head, accent)
        }
    }
}
