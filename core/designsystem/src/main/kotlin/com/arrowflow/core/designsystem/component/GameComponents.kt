package com.arrowflow.core.designsystem.component

import androidx.annotation.DrawableRes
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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arrowflow.core.designsystem.theme.ArrowFlowTheme
import com.arrowflow.core.designsystem.theme.DisplayFontFamily
import com.arrowflow.core.designsystem.theme.GameTokens

private const val DOT_GRID_SPACING_DP = 24f
private const val DOT_GRID_RADIUS_DP = 1.5f
private const val PROGRESS_TRACK_ALPHA = 0.15f
private const val PROGRESS_FILL_MS = 500
private val LABELLED_BAR_HEIGHT = 24.dp
private const val HIGHLIGHT_ROW_ALPHA = 0.14f

/**
 * Canonical dotted paper background (UI Alignment §3):
 * Draws dots on a 24dp grid (radius 1.5dp, theme `gridDot` color) cached via `drawWithCache`
 * so it never allocates or costs frames during recomposition.
 */
@Composable
public fun PaperBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = ArrowFlowTheme.colors
    val dotColor = colors.gridDot
    val bgColor = colors.bg
    Box(
        modifier =
            modifier
                .background(bgColor)
                .drawWithCache {
                    val step = DOT_GRID_SPACING_DP.dp.toPx()
                    val radius = DOT_GRID_RADIUS_DP.dp.toPx()
                    var cachedSize = Size.Zero
                    var points = emptyList<Offset>()
                    onDrawBehind {
                        if (size != cachedSize) {
                            cachedSize = size
                            val maxWidth = size.width
                            val maxHeight = size.height
                            points =
                                buildList {
                                    var y = step / 2f
                                    while (y < maxHeight) {
                                        var x = step / 2f
                                        while (x < maxWidth) {
                                            add(Offset(x, y))
                                            x += step
                                        }
                                        y += step
                                    }
                                }
                        }
                        for (pt in points) {
                            drawCircle(color = dotColor, radius = radius, center = pt)
                        }
                    }
                },
        content = content,
    )
}

/**
 * Backwards-compatible alias for [PaperBackground].
 */
@Composable
public fun DotGridBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    PaperBackground(modifier = modifier, content = content)
}

/**
 * Centered Fredoka Bold 32sp screen title (UI Alignment §4).
 */
@Composable
public fun ScreenTitle(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        color = ArrowFlowTheme.colors.navInk,
        style =
            MaterialTheme.typography.displayMedium.copy(
                fontFamily = DisplayFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 32.sp,
                lineHeight = 38.sp,
            ),
        textAlign = TextAlign.Center,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

/**
 * Full-width amber offline banner matching `daily challenge offline.png` (UI Alignment §4):
 * 48dp tall, amber `#FECB79`, brown text `#6B3F0B` 16sp, one line.
 */
@Composable
public fun OfflineBanner(
    message: String,
    modifier: Modifier = Modifier,
) {
    val colors = ArrowFlowTheme.colors
    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = GameTokens.Sizes.bannerHeight)
                    .background(colors.offlineBannerBg)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = message,
                color = colors.offlineBannerText,
                style =
                    MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.5.sp,
                        lineHeight = 18.sp,
                    ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(colors.offlineBannerBorder),
        )
    }
}

/**
 * Pending upload pill chip matching `daily challenge offline.png` (UI Alignment §4):
 * 36dp pill, 2dp amber outline, light amber fill, upload icon + text.
 */
@Composable
public fun PendingUploadChip(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ArrowFlowTheme.colors
    val shape = RoundedCornerShape(GameTokens.Radius.pill)
    Row(
        modifier =
            modifier
                .defaultMinSize(minHeight = GameTokens.Sizes.chipHeight)
                .clip(shape)
                .background(colors.offlineBannerBg, shape)
                .border(BorderStroke(2.dp, colors.offlineBannerBorder), shape)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ArrowFlowIcon(
            resId = ArrowFlowIconRes.UploadPending,
            contentDescription = null,
            size = 18.dp,
        )
        Text(
            text = label,
            color = colors.offlineBannerText,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Canonical empty/offline state matching `daily challenge offline.png` (UI Alignment §4):
 * 120dp illustrated icon, one line in `#816360` 18sp SemiBold, coral retry button below.
 */
@Composable
public fun GameEmptyState(
    message: String,
    @DrawableRes iconRes: Int = ArrowFlowIconRes.CloudOff,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val colors = ArrowFlowTheme.colors
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ArrowFlowIcon(
            resId = iconRes,
            contentDescription = null,
            size = GameTokens.Sizes.emptyStateIconSize,
        )
        Text(
            text = message,
            color = colors.emptyStateText,
            style =
                MaterialTheme.typography.titleMedium.copy(
                    fontFamily = DisplayFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 18.sp,
                ),
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (actionLabel != null && onActionClick != null) {
            CandyButton(
                text = actionLabel,
                onClick = onActionClick,
                variant = CandyButtonVariant.DANGER,
                modifier = Modifier.width(156.dp),
            )
        }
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
    @DrawableRes leadingIconRes: Int? = null,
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
        leadingIconRes = leadingIconRes,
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
        leadingIconRes = ArrowFlowIconRes.PlayReward,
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
    @DrawableRes leadingIconRes: Int? = null,
    contentDescription: String? = null,
) {
    CandyButton(
        text = text,
        onClick = onClick,
        modifier = modifier,
        variant = CandyButtonVariant.SECONDARY,
        enabled = enabled,
        leadingIcon = leadingIcon,
        leadingIconRes = leadingIconRes,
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
    showCloseButton: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    ArrowFlowDialog(
        title = title,
        closeContentDescription = closeContentDescription,
        onDismiss = onDismiss,
        modifier = modifier,
        showCloseButton = showCloseButton,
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
    val bg = if (selected) colors.primaryButtonFill else colors.surface
    val fg = if (selected) colors.onPrimaryButton else colors.navInk
    val border = if (selected) colors.primaryButtonLip else colors.boardBorder

    Box(
        modifier =
            modifier
                .defaultMinSize(
                    minWidth = GameTokens.Sizes.minTouchTarget,
                    minHeight = GameTokens.Sizes.chipHeight,
                ).clip(shape)
                .background(bg, shape)
                .border(BorderStroke(2.dp, border), shape)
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
    fillColor: Color = ArrowFlowTheme.colors.primaryButtonFill,
    label: String? = null,
) {
    val colors = ArrowFlowTheme.colors
    val shape = RoundedCornerShape(GameTokens.Radius.pill)
    val target = progress.coerceIn(0f, 1f)
    // Fill eases in (500 ms, count-up pacing from the design system) unless reduced motion is on.
    val animated by androidx.compose.animation.core.animateFloatAsState(
        targetValue = target,
        animationSpec = tween(if (ArrowFlowTheme.motion.reducedMotion) 0 else PROGRESS_FILL_MS),
        label = "progressFill",
    )
    val clamped = animated.coerceIn(0f, 1f)
    val barHeight = if (label != null) LABELLED_BAR_HEIGHT else GameTokens.Sizes.progressBarHeight

    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .height(barHeight)
                .clip(shape)
                .background(colors.textPrimary.copy(alpha = PROGRESS_TRACK_ALPHA), shape)
                .border(BorderStroke(1.5.dp, colors.boardBorder), shape),
        contentAlignment = Alignment.Center,
    ) {
        if (clamped > 0f) {
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth(clamped)
                        .height(barHeight)
                        .align(Alignment.CenterStart)
                        .clip(shape)
                        .background(fillColor, shape),
            )
        }
        if (label != null) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = colors.textPrimary,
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
    val bg = if (highlighted) colors.primaryButtonFill.copy(alpha = HIGHLIGHT_ROW_ALPHA) else colors.surface
    val border = if (highlighted) colors.primaryButtonFill else colors.boardBorder

    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = GameTokens.Sizes.listRowHeight)
                .clip(shape)
                .background(bg, shape)
                .border(BorderStroke(1.5.dp, border), shape)
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (leading != null) {
            leading()
        }
        Column(modifier = Modifier.weight(1f)) {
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
    activeColor: Color = ArrowFlowTheme.colors.primaryButtonFill,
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
    icon: ImageVector? = null,
    @DrawableRes iconRes: Int = ArrowFlowIconRes.Warning,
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
                .background(colors.offlineBannerBg, shape)
                .border(BorderStroke(2.dp, colors.offlineBannerBorder), shape)
                .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.offlineBannerText,
                modifier = Modifier.size(20.dp),
            )
        } else {
            ArrowFlowIcon(
                resId = iconRes,
                contentDescription = null,
                size = 22.dp,
            )
        }
        Text(
            text = message,
            color = colors.offlineBannerText,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
            modifier = Modifier.weight(1f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (actionLabel != null && onActionClick != null) {
            GameTextButton(text = actionLabel, onClick = onActionClick, color = colors.navSelected)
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
            // Reference wordmark is a deep blue; blend the info blue toward the ink so it adapts per theme.
            color = androidx.compose.ui.graphics.lerp(colors.ctaInfo, colors.textPrimary, 0.45f),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Canvas(modifier = Modifier.size(28.dp)) {
            val accent = palette.arrowTokens.getOrNull(2)?.fill ?: colors.dangerCoral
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
