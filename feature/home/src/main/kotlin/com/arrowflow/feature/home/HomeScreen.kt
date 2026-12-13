package com.arrowflow.feature.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arrowflow.core.designsystem.component.ArrowBoard
import com.arrowflow.core.designsystem.component.ArrowFlowIcon
import com.arrowflow.core.designsystem.component.ArrowFlowIconRes
import com.arrowflow.core.designsystem.component.ArrowFlowWordmark
import com.arrowflow.core.designsystem.component.CoinPill
import com.arrowflow.core.designsystem.component.GameButton
import com.arrowflow.core.designsystem.component.GameCard
import com.arrowflow.core.designsystem.component.PaperBackground
import com.arrowflow.core.designsystem.component.RoundIconButton
import com.arrowflow.core.designsystem.component.StreakPill
import com.arrowflow.core.designsystem.theme.ArrowFlowTheme
import com.arrowflow.core.designsystem.theme.GameTokens
import com.arrowflow.core.levelgen.SawtoothCurve

@Composable
public fun HomeRoute(
    onPlayLevel: (Int) -> Unit,
    onOpenDaily: () -> Unit,
    onOpenLeaderboard: () -> Unit,
    onOpenShop: () -> Unit,
    onOpenThemes: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenLevels: () -> Unit = {},
    onOpenStreak: () -> Unit = onOpenDaily,
    onOpenProfile: () -> Unit = onOpenSettings,
    onOpenMissions: () -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    HomeScreen(
        state = state,
        onPlayLevel = { level ->
            if (SawtoothCurve.isBossLevel(level)) {
                viewModel.showChallengeIntro(level)
            } else {
                onPlayLevel(level)
            }
        },
        onOpenDaily = onOpenDaily,
        onOpenLeaderboard = onOpenLeaderboard,
        onOpenShop = onOpenShop,
        onOpenThemes = onOpenThemes,
        onOpenSettings = onOpenSettings,
        onToggleLevelMap = { show -> if (show) onOpenLevels() else viewModel.toggleLevelMap(false) },
        onOpenLevels = onOpenLevels,
        onOpenStreak = onOpenStreak,
        onOpenProfile = onOpenProfile,
        onOpenMissions = onOpenMissions,
        onOpenDailyRewards = { viewModel.setDailyRewardsVisible(true) },
        onDismissDailyRewards = { viewModel.setDailyRewardsVisible(false) },
        onClaimDailyReward = viewModel::claimDailyReward,
        onStartChallengeLevel = { lvl ->
            viewModel.dismissChallengeIntro()
            onPlayLevel(lvl)
        },
        onDismissChallengeIntro = viewModel::dismissChallengeIntro,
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
    onOpenLevels: () -> Unit = { onToggleLevelMap(true) },
    onOpenStreak: () -> Unit = onOpenDaily,
    onOpenProfile: () -> Unit = onOpenSettings,
    onOpenMissions: () -> Unit = {},
    onOpenDailyRewards: () -> Unit = {},
    onDismissDailyRewards: () -> Unit = {},
    onClaimDailyReward: (Boolean) -> Unit = {},
    onStartChallengeLevel: (Int) -> Unit = onPlayLevel,
    onDismissChallengeIntro: () -> Unit = {},
) {
    PaperBackground(modifier = modifier.fillMaxSize()) {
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
                onOpenShop = onOpenShop,
                onOpenStreak = onOpenStreak,
                onOpenProfile = onOpenProfile,
                onOpenSettings = onOpenSettings,
            )
            HomeDashboardContent(
                state = state,
                onPlayLevel = onPlayLevel,
                onOpenDaily = onOpenDaily,
                onOpenLeaderboard = onOpenLeaderboard,
                onOpenThemes = onOpenThemes,
                onOpenLevels = onOpenLevels,
                onOpenMissions = onOpenMissions,
                onOpenDailyRewards = onOpenDailyRewards,
                modifier = Modifier.weight(1f),
            )
            if (state.showBanner) {
                AdaptiveBannerPlaceholder()
            }
        }
    }

    if (state.showDailyRewards) {
        DailyRewardsPopup(
            currentDay = state.dailyRewardDay,
            claimedToday = state.dailyRewardClaimedToday,
            streakDays = state.streakDays,
            onClaim = { onClaimDailyReward(false) },
            onClaimDouble = { onClaimDailyReward(true) },
            onDismiss = onDismissDailyRewards,
        )
    }

    state.challengeLevelPopup?.let { bossLevel ->
        ChallengeLevelPopup(
            levelIndex = bossLevel,
            previewBoard = state.heroBoard,
            onStart = { onStartChallengeLevel(bossLevel) },
            onDismiss = onDismissChallengeIntro,
        )
    }
}

@Composable
private fun HomeTopStatusRow(
    coins: Int,
    streakDays: Int,
    onOpenShop: () -> Unit,
    onOpenStreak: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(GameTokens.Spacing.dp8)) {
            CoinPill(
                coins = coins,
                contentDescription = stringResource(R.string.home_coins_desc, coins),
                onAddClick = onOpenShop,
            )
            StreakPill(
                streakDays = streakDays,
                contentDescription = stringResource(R.string.home_streak_desc, streakDays),
                onClick = onOpenStreak,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(GameTokens.Spacing.dp8)) {
            RoundIconButton(
                iconRes = ArrowFlowIconRes.Avatar,
                contentDescription = stringResource(R.string.home_profile_desc),
                onClick = onOpenProfile,
            )
            RoundIconButton(
                iconRes = ArrowFlowIconRes.Settings,
                contentDescription = stringResource(R.string.home_settings_desc),
                onClick = onOpenSettings,
            )
        }
    }
}

@Composable
private fun HomeDashboardContent(
    state: HomeUiState,
    onPlayLevel: (Int) -> Unit,
    onOpenDaily: () -> Unit,
    onOpenLeaderboard: () -> Unit,
    onOpenThemes: () -> Unit,
    onOpenLevels: () -> Unit,
    onOpenMissions: () -> Unit,
    onOpenDailyRewards: () -> Unit,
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
            modifier = Modifier.size(228.dp),
        )

        // Reference: one big PLAY pill (no icon), a muted "Level N" line under it, then two shortcut cards.
        GameButton(
            text = stringResource(R.string.home_play),
            onClick = { onPlayLevel(state.currentLevel) },
            modifier = Modifier.widthIn(max = 280.dp).fillMaxWidth(),
        )

        Text(
            text = stringResource(R.string.home_level_n, state.currentLevel),
            style = MaterialTheme.typography.titleMedium,
            color = colors.textMuted,
            modifier =
                Modifier
                    .clip(RoundedCornerShape(GameTokens.Radius.pill))
                    .clickable(role = Role.Button, onClick = onOpenLevels)
                    .padding(horizontal = 16.dp, vertical = 6.dp),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(GameTokens.Spacing.dp12),
        ) {
            QuickShortcutCard(
                title = stringResource(R.string.home_daily_challenge),
                iconRes = ArrowFlowIconRes.NavDaily,
                showBadge = !state.dailyCompletedToday,
                onClick = onOpenDaily,
                modifier = Modifier.weight(1f),
            )
            QuickShortcutCard(
                title = stringResource(R.string.home_leaderboard),
                iconRes = ArrowFlowIconRes.NavRanks,
                onClick = onOpenLeaderboard,
                modifier = Modifier.weight(1f),
            )
        }

        // Secondary entries that the reference does not draw: kept small so Home still reads like the reference.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HomeMiniEntry(
                label = stringResource(R.string.home_missions),
                iconRes = ArrowFlowIconRes.Missions,
                onClick = onOpenMissions,
            )
            HomeMiniEntry(
                label = stringResource(R.string.home_daily_rewards),
                iconRes = ArrowFlowIconRes.Gift,
                showBadge = !state.dailyRewardClaimedToday,
                onClick = onOpenDailyRewards,
            )
            HomeMiniEntry(
                label = stringResource(R.string.home_themes),
                iconRes = ArrowFlowIconRes.Palette,
                onClick = onOpenThemes,
            )
        }
    }
}

@Composable
private fun QuickShortcutCard(
    title: String,
    iconRes: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showBadge: Boolean = false,
) {
    val colors = ArrowFlowTheme.colors
    GameCard(modifier = modifier, onClick = onClick) {
        Box(modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 72.dp).padding(12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = colors.navInk,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.Center).padding(horizontal = 4.dp, vertical = 8.dp),
            )
            Box(modifier = Modifier.align(Alignment.TopEnd)) {
                ArrowFlowIcon(resId = iconRes, contentDescription = null, size = 28.dp)
                if (showBadge) {
                    Box(
                        modifier =
                            Modifier
                                .align(Alignment.TopEnd)
                                .offset(x = 4.dp, y = (-4).dp)
                                .size(GameTokens.Sizes.navBadgeDotSize)
                                .clip(CircleShape)
                                .background(colors.badgeRed),
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeMiniEntry(
    label: String,
    iconRes: Int,
    onClick: () -> Unit,
    showBadge: Boolean = false,
) {
    val colors = ArrowFlowTheme.colors
    Column(
        modifier =
            Modifier
                .defaultMinSize(minWidth = GameTokens.Sizes.minTouchTarget, minHeight = GameTokens.Sizes.minTouchTarget)
                .clip(RoundedCornerShape(GameTokens.Radius.md))
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Box {
            ArrowFlowIcon(resId = iconRes, contentDescription = null, size = 28.dp)
            if (showBadge) {
                Box(
                    modifier =
                        Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = 4.dp, y = (-2).dp)
                            .size(GameTokens.Sizes.navBadgeDotSize)
                            .clip(CircleShape)
                            .background(colors.badgeRed),
                )
            }
        }
        Text(text = label, style = MaterialTheme.typography.labelMedium, color = colors.navInk, maxLines = 1)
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
