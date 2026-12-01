package com.arrowflow.core.designsystem.component

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.arrowflow.core.designsystem.theme.ArrowFlowTheme
import com.arrowflow.core.designsystem.theme.DisplayFontFamily
import com.arrowflow.core.designsystem.theme.GameTokens

@Composable
public fun GlassCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = ArrowFlowTheme.colors
    val cardShape = ArrowFlowTheme.shapes.card
    val cardColors =
        CardDefaults.cardColors(
            containerColor = colors.surface,
            contentColor = colors.textPrimary,
        )
    val cardElevation = CardDefaults.cardElevation(defaultElevation = GameTokens.Elevation.level1)
    val border = BorderStroke(2.dp, colors.boardBorder)

    if (onClick != null) {
        Card(
            onClick = onClick,
            shape = cardShape,
            colors = cardColors,
            elevation = cardElevation,
            border = border,
            modifier =
                modifier.defaultMinSize(
                    minWidth = MinTouchTargetSize,
                    minHeight = MinTouchTargetSize,
                ),
            content = content,
        )
    } else {
        Card(
            shape = cardShape,
            colors = cardColors,
            elevation = cardElevation,
            border = border,
            modifier = modifier,
            content = content,
        )
    }
}

/**
 * Top-level destinations in [ArrowFlowBottomNav] / [GameTabBar].
 * Canonical 4 tabs: HOME, DAILY, LEADERBOARD (Ranks), SHOP (UI Alignment §1.1).
 */
public enum class ArrowFlowNavTab(
    public val defaultLabel: String,
    @DrawableRes public val iconRes: Int,
    @DrawableRes public val selectedIconRes: Int,
) {
    HOME("Home", ArrowFlowIconRes.NavHome, ArrowFlowIconRes.NavHomeSelected),
    DAILY("Daily", ArrowFlowIconRes.NavDaily, ArrowFlowIconRes.NavDailySelected),
    LEADERBOARD("Ranks", ArrowFlowIconRes.NavRanks, ArrowFlowIconRes.NavRanksSelected),
    SHOP("Shop", ArrowFlowIconRes.NavShop, ArrowFlowIconRes.NavShopSelected),
    SETTINGS("Settings", ArrowFlowIconRes.Settings, ArrowFlowIconRes.Settings),
    ;

    public companion object {
        /** Primary 4 bottom tabs matching the canonical offline reference screen. */
        public val primaryTabs: List<ArrowFlowNavTab> = listOf(HOME, DAILY, LEADERBOARD, SHOP)
    }
}

public data class BottomNavTabItem(
    public val tab: ArrowFlowNavTab,
    public val label: String = tab.defaultLabel,
    public val contentDescription: String = label,
    public val showBadge: Boolean = false,
)

/**
 * Canonical ArrowFlow bottom navigation bar (UI Alignment §1.1–1.3):
 * - 4 tabs (Home, Daily, Ranks, Shop), no fifth tab
 * - Flat bg (#FBF7F2), no elevation/shadow, 2dp top border (#D9CBC2)
 * - 72dp height + bottom system inset
 * - 32dp untinted illustrated icons (normal vs selected), 1.08x scale over 120ms when selected
 * - No indicator pill/block/underline
 * - Fredoka SemiBold 14sp label 4dp below icon
 * - Optional 10dp red badge dot at icon top-right
 */
@Composable
public fun ArrowFlowBottomNav(
    selectedTab: ArrowFlowNavTab,
    onSelectTab: (ArrowFlowNavTab) -> Unit,
    modifier: Modifier = Modifier,
    items: List<BottomNavTabItem> = ArrowFlowNavTab.primaryTabs.map { BottomNavTabItem(it) },
) {
    val colors = ArrowFlowTheme.colors
    val motion = ArrowFlowTheme.motion
    val haptic = LocalHapticFeedback.current
    val navItems = items.filter { it.tab != ArrowFlowNavTab.SETTINGS }

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .background(colors.bg)
                .windowInsetsPadding(WindowInsets.navigationBars),
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(colors.boardBorder),
        )
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(GameTokens.Sizes.bottomTabBarHeight)
                    .selectableGroup(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            navItems.forEach { item ->
                val isSelected = item.tab == selectedTab
                val targetScale =
                    if (isSelected && !motion.reducedMotion) GameTokens.Motion.NAV_SELECT_SCALE else 1f
                val iconScale by animateFloatAsState(
                    targetValue = targetScale,
                    animationSpec = tween(durationMillis = motion.scaledDuration(GameTokens.Motion.NAV_SELECT_MS)),
                    label = "navIconScale",
                )
                Column(
                    modifier =
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .defaultMinSize(
                                minWidth = MinTouchTargetSize,
                                minHeight = GameTokens.Sizes.bottomTabBarHeight,
                            ).selectable(
                                selected = isSelected,
                                onClick = {
                                    if (!isSelected) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    onSelectTab(item.tab)
                                },
                                role = Role.Tab,
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ).semantics {
                                contentDescription = item.contentDescription
                                selected = isSelected
                            },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Box(contentAlignment = Alignment.TopEnd) {
                        ArrowFlowIcon(
                            resId = if (isSelected) item.tab.selectedIconRes else item.tab.iconRes,
                            contentDescription = null,
                            size = GameTokens.Sizes.navIconSize,
                            modifier = Modifier.scale(iconScale),
                        )
                        if (item.showBadge) {
                            Box(
                                modifier =
                                    Modifier
                                        .offset(x = 3.dp, y = (-2).dp)
                                        .size(GameTokens.Sizes.navBadgeDotSize)
                                        .clip(CircleShape)
                                        .background(colors.badgeRed),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = item.label,
                        color = if (isSelected) colors.navSelected else colors.navInk,
                        style =
                            MaterialTheme.typography.titleSmall.copy(
                                fontFamily = DisplayFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp,
                                lineHeight = 18.sp,
                            ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
public fun ArrowFlowDialog(
    title: String,
    closeContentDescription: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = ArrowFlowTheme.colors
    val dialogShape = ArrowFlowTheme.shapes.dialog

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .background(colors.scrim)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onDismiss,
                        ),
            )
            Surface(
                modifier =
                    Modifier
                        .widthIn(max = GameTokens.Sizes.popupMaxWidth)
                        .fillMaxWidth()
                        .padding(horizontal = GameTokens.Spacing.dp24, vertical = GameTokens.Spacing.dp24)
                        .pointerInput(Unit) { detectTapGestures {} },
                shape = dialogShape,
                color = colors.surface,
                contentColor = colors.textPrimary,
                shadowElevation = GameTokens.Elevation.level3,
                border = BorderStroke(2.dp, colors.boardBorder),
            ) {
                PopupHeaderContent(
                    title = title,
                    closeContentDescription = closeContentDescription,
                    onDismiss = onDismiss,
                    content = content,
                )
            }
        }
    }
}

@Composable
public fun ArrowFlowSheet(
    title: String,
    closeContentDescription: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = ArrowFlowTheme.colors
    val sheetShape = ArrowFlowTheme.shapes.sheet

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = modifier.fillMaxSize(),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .background(colors.scrim)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onDismiss,
                        ),
            )
            Surface(
                modifier = Modifier.widthIn(max = GameTokens.Sizes.contentMaxWidth).fillMaxWidth(),
                shape = sheetShape,
                color = colors.surface,
                contentColor = colors.textPrimary,
                shadowElevation = GameTokens.Elevation.level3,
                border = BorderStroke(2.dp, colors.boardBorder),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier =
                            Modifier
                                .align(Alignment.CenterHorizontally)
                                .width(40.dp)
                                .height(4.dp)
                                .clip(RoundedCornerShape(GameTokens.Radius.pill))
                                .background(colors.boardBorder),
                    )
                    PopupHeaderRow(
                        title = title,
                        closeContentDescription = closeContentDescription,
                        onDismiss = onDismiss,
                    )
                    content()
                }
            }
        }
    }
}

@Composable
private fun PopupHeaderContent(
    title: String,
    closeContentDescription: String,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = Modifier.padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PopupHeaderRow(
            title = title,
            closeContentDescription = closeContentDescription,
            onDismiss = onDismiss,
        )
        content()
    }
}

@Composable
private fun PopupHeaderRow(
    title: String,
    closeContentDescription: String,
    onDismiss: () -> Unit,
) {
    val colors = ArrowFlowTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = colors.navInk,
            modifier = Modifier.weight(1f),
        )
        RoundIconButton(
            iconRes = ArrowFlowIconRes.Close,
            contentDescription = closeContentDescription,
            onClick = onDismiss,
            containerColor = colors.surfaceRaised,
        )
    }
}
