package com.arrowflow.core.designsystem.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Leaderboard
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.arrowflow.core.designsystem.theme.ArrowFlowTheme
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
    val border = BorderStroke(1.5.dp, colors.boardBorder)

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
 */
public enum class ArrowFlowNavTab(
    public val defaultLabel: String,
    public val icon: ImageVector,
) {
    HOME("Home", Icons.Rounded.Home),
    DAILY("Daily", Icons.Rounded.CalendarToday),
    LEADERBOARD("Ranks", Icons.Rounded.Leaderboard),
    SHOP("Shop", Icons.Rounded.Storefront),
    SETTINGS("Settings", Icons.Rounded.Settings),
    ;

    public companion object {
        /** Primary 4 bottom tabs matching the ArrowFlow reference screens. */
        public val primaryTabs: List<ArrowFlowNavTab> = listOf(HOME, DAILY, LEADERBOARD, SHOP)
    }
}

public data class BottomNavTabItem(
    public val tab: ArrowFlowNavTab,
    public val label: String = tab.defaultLabel,
    public val contentDescription: String = label,
)

@Composable
public fun ArrowFlowBottomNav(
    selectedTab: ArrowFlowNavTab,
    onSelectTab: (ArrowFlowNavTab) -> Unit,
    modifier: Modifier = Modifier,
    items: List<BottomNavTabItem> = ArrowFlowNavTab.primaryTabs.map { BottomNavTabItem(it) },
) {
    val colors = ArrowFlowTheme.colors
    NavigationBar(
        modifier =
            modifier
                .defaultMinSize(minHeight = GameTokens.Sizes.bottomTabBarHeight)
                .border(BorderStroke(1.dp, colors.boardBorder)),
        containerColor = colors.surface,
        contentColor = colors.textPrimary,
    ) {
        items.forEach { item ->
            val selected = item.tab == selectedTab
            NavigationBarItem(
                selected = selected,
                onClick = { onSelectTab(item.tab) },
                modifier =
                    Modifier
                        .defaultMinSize(minWidth = MinTouchTargetSize, minHeight = MinTouchTargetSize)
                        .semantics { contentDescription = item.contentDescription },
                icon = {
                    Icon(
                        imageVector = item.tab.icon,
                        contentDescription = null,
                        modifier = Modifier.size(GameTokens.Sizes.iconDefault),
                    )
                },
                label = {
                    Text(
                        text = item.label,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                colors =
                    NavigationBarItemDefaults.colors(
                        selectedIconColor = colors.onPrimaryButton,
                        selectedTextColor = colors.ctaPrimary,
                        indicatorColor = colors.ctaPrimary,
                        unselectedIconColor = colors.textMuted,
                        unselectedTextColor = colors.textMuted,
                    ),
            )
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
                border = BorderStroke(1.5.dp, colors.boardBorder),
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
                border = BorderStroke(1.5.dp, colors.boardBorder),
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
            color = colors.textMuted,
            modifier = Modifier.weight(1f),
        )
        RoundIconButton(
            icon = Icons.Rounded.Close,
            contentDescription = closeContentDescription,
            onClick = onDismiss,
            containerColor = colors.surfaceRaised,
        )
    }
}
