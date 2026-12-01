package com.arrowflow.feature.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arrowflow.core.designsystem.component.ArrowBoard
import com.arrowflow.core.designsystem.component.ArrowFlowWordmark
import com.arrowflow.core.designsystem.component.CoinPill
import com.arrowflow.core.designsystem.component.DotGridBackground
import com.arrowflow.core.designsystem.component.GameButton
import com.arrowflow.core.designsystem.component.GameCard
import com.arrowflow.core.designsystem.component.GameChip
import com.arrowflow.core.designsystem.component.LevelPill
import com.arrowflow.core.designsystem.component.RoundIconButton
import com.arrowflow.core.designsystem.component.StarRating
import com.arrowflow.core.designsystem.component.StreakPill
import com.arrowflow.core.designsystem.theme.ArrowFlowTheme
import com.arrowflow.core.designsystem.theme.GameTokens
import com.arrowflow.core.levelgen.DifficultyBand

@Composable
public fun HomeRoute(
    onPlayLevel: (Int) -> Unit,
    onOpenDaily: () -> Unit,
    onOpenLeaderboard: () -> Unit,
    onOpenShop: () -> Unit,
    onOpenThemes: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    HomeScreen(
        state = state,
        onPlayLevel = onPlayLevel,
        onOpenDaily = onOpenDaily,
        onOpenLeaderboard = onOpenLeaderboard,
        onOpenShop = onOpenShop,
        onOpenThemes = onOpenThemes,
        onOpenSettings = onOpenSettings,
        onToggleLevelMap = viewModel::toggleLevelMap,
        modifier = modifier,
    )
}

@Composable
public fun HomeScreen(
    state: HomeUiState,
    onPlayLevel: (Int) -> Unit,
    onOpenDaily: () -> Unit,
    onOpenLeaderboard: () -> Unit,
    onOpenShop: () -> Unit,
    onOpenThemes: () -> Unit,
    onOpenSettings: () -> Unit,
    onToggleLevelMap: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    DotGridBackground(modifier = modifier.fillMaxSize()) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .widthIn(max = GameTokens.Sizes.contentMaxWidth)
                    .align(Alignment.TopCenter)
                    .padding(horizontal = GameTokens.Spacing.dp16, vertical = GameTokens.Spacing.dp12),
        ) {
            HomeTopStatusRow(
                coins = state.coins,
                streakDays = state.streakDays,
                showingMap = state.showingLevelMap,
                onOpenShop = onOpenShop,
                onOpenDaily = onOpenDaily,
                onOpenSettings = onOpenSettings,
                onBackFromMap = { onToggleLevelMap(false) },
            )
            if (state.showingLevelMap) {
                LevelMapContent(
                    nodes = state.levelNodes,
                    onPlayLevel = onPlayLevel,
                    modifier = Modifier.weight(1f),
                )
            } else {
                HomeDashboardContent(
                    state = state,
                    onPlayLevel = onPlayLevel,
                    onOpenDaily = onOpenDaily,
                    onOpenLeaderboard = onOpenLeaderboard,
                    onOpenThemes = onOpenThemes,
                    onOpenLevelMap = { onToggleLevelMap(true) },
                    modifier = Modifier.weight(1f),
                )
            }
            if (state.showBanner) {
                AdaptiveBannerPlaceholder()
            }
        }
    }
}

@Composable
private fun HomeTopStatusRow(
    coins: Int,
    streakDays: Int,
    showingMap: Boolean,
    onOpenShop: () -> Unit,
    onOpenDaily: () -> Unit,
    onOpenSettings: () -> Unit,
    onBackFromMap: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showingMap) {
            RoundIconButton(
                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = stringResource(R.string.home_back),
                onClick = onBackFromMap,
            )
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(GameTokens.Spacing.dp8)) {
                CoinPill(
                    coins = coins,
                    contentDescription = stringResource(R.string.home_coins_desc, coins),
                    onAddClick = onOpenShop,
                )
                StreakPill(
                    streakDays = streakDays,
                    contentDescription = stringResource(R.string.home_streak_desc, streakDays),
                    onClick = onOpenDaily,
                )
            }
        }
        RoundIconButton(
            icon = Icons.Rounded.Settings,
            contentDescription = stringResource(R.string.home_settings_desc),
            onClick = onOpenSettings,
        )
    }
}

@Composable
private fun HomeDashboardContent(
    state: HomeUiState,
    onPlayLevel: (Int) -> Unit,
    onOpenDaily: () -> Unit,
    onOpenLeaderboard: () -> Unit,
    onOpenThemes: () -> Unit,
    onOpenLevelMap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ArrowFlowTheme.colors
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(vertical = GameTokens.Spacing.dp16),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(GameTokens.Spacing.dp16),
    ) {
        ArrowFlowWordmark(title = "ArrowFlow")
        ArrowBoard(
            board = state.heroBoard,
            onArrowTap = { onPlayLevel(state.currentLevel) },
            modifier = Modifier.size(196.dp),
        )
        LevelPill(
            label = "${stringResource(R.string.home_level_n, state.currentLevel)} • ${bandLabel(state.currentBand)}",
            highlighted = true,
        )
        GameButton(
            text = stringResource(R.string.home_play),
            onClick = { onPlayLevel(state.currentLevel) },
            modifier = Modifier.widthIn(max = 280.dp).fillMaxWidth(),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(GameTokens.Spacing.dp12),
        ) {
            QuickShortcutCard(
                title = stringResource(R.string.home_daily_challenge),
                icon = Icons.Rounded.CalendarToday,
                iconTint = colors.ctaPrimary,
                onClick = onOpenDaily,
                modifier = Modifier.weight(1f),
            )
            QuickShortcutCard(
                title = stringResource(R.string.home_leaderboard),
                icon = Icons.Rounded.EmojiEvents,
                iconTint = colors.ctaReward,
                onClick = onOpenLeaderboard,
                modifier = Modifier.weight(1f),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GameChip(
                label = stringResource(R.string.home_levels_map),
                selected = false,
                onClick = onOpenLevelMap,
            )
            Spacer(modifier = Modifier.size(GameTokens.Spacing.dp12))
            GameChip(
                label = stringResource(R.string.home_themes),
                selected = false,
                onClick = onOpenThemes,
            )
        }
    }
}

@Composable
private fun QuickShortcutCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconTint: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    GameCard(modifier = modifier, onClick = onClick) {
        Row(
            modifier = Modifier.padding(GameTokens.Spacing.dp16),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = iconTint)
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = ArrowFlowTheme.colors.textPrimary,
            )
        }
    }
}

@Composable
private fun LevelMapContent(
    nodes: List<LevelNodeUi>,
    onPlayLevel: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ArrowFlowTheme.colors
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.home_levels_title),
            style = MaterialTheme.typography.headlineMedium,
            color = colors.textMuted,
            modifier = Modifier.align(Alignment.CenterHorizontally).padding(vertical = 8.dp),
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(GameTokens.Spacing.dp16),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            itemsIndexed(nodes, key = { _, item -> item.levelIndex }) { idx, node ->
                val alignment =
                    when (idx % 3) {
                        0 -> Alignment.Center
                        1 -> Alignment.CenterStart
                        else -> Alignment.CenterEnd
                    }
                Box(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 40.dp),
                    contentAlignment = alignment,
                ) {
                    LevelNodeBubble(node = node, onClick = { if (node.unlocked) onPlayLevel(node.levelIndex) })
                }
            }
        }
    }
}

@Composable
private fun LevelNodeBubble(
    node: LevelNodeUi,
    onClick: () -> Unit,
) {
    val colors = ArrowFlowTheme.colors
    val bg =
        when {
            node.isCurrent -> colors.ctaPrimary
            node.unlocked -> colors.ctaReward
            else -> colors.surfaceRaised
        }
    val fg =
        when {
            node.isCurrent -> colors.onPrimaryButton
            node.unlocked -> colors.onRewardButton
            else -> colors.textMuted
        }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        if (node.isBoss) {
            Icon(
                imageVector = Icons.Rounded.WorkspacePremium,
                contentDescription = stringResource(R.string.home_challenge_tag),
                tint = colors.star,
                modifier = Modifier.size(24.dp),
            )
        } else if (node.stars > 0) {
            StarRating(
                earnedStars = node.stars,
                contentDescription = stringResource(R.string.home_stars_desc, node.stars),
            )
        }
        Box(
            modifier =
                Modifier
                    .size(if (node.isCurrent) 76.dp else 64.dp)
                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    .clip(CircleShape)
                    .background(bg, CircleShape)
                    .border(BorderStroke(2.dp, colors.boardBorder), CircleShape)
                    .clickable(enabled = node.unlocked, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = node.levelIndex.toString(),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = fg,
                )
                if (!node.unlocked) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = fg,
                        modifier = Modifier.size(14.dp),
                    )
                } else if (node.isCurrent) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = fg,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
        if (node.isBoss) {
            Text(
                text = stringResource(R.string.home_challenge_tag),
                style = MaterialTheme.typography.labelSmall,
                color = colors.textMuted,
            )
        }
    }
}

@Composable
private fun AdaptiveBannerPlaceholder() {
    val colors = ArrowFlowTheme.colors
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
            text = stringResource(R.string.home_ad_banner_label),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textMuted,
        )
    }
}

@Composable
private fun bandLabel(band: DifficultyBand): String =
    when (band) {
        DifficultyBand.TUTORIAL -> stringResource(R.string.home_band_tutorial)
        DifficultyBand.EASY -> stringResource(R.string.home_band_easy)
        DifficultyBand.MEDIUM -> stringResource(R.string.home_band_medium)
        DifficultyBand.HARD -> stringResource(R.string.home_band_hard)
        DifficultyBand.EXPERT -> stringResource(R.string.home_band_expert)
    }
