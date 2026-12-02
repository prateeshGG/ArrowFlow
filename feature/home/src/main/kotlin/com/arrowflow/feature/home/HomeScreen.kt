package com.arrowflow.feature.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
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
import com.arrowflow.core.designsystem.component.GameChip
import com.arrowflow.core.designsystem.component.LevelPill
import com.arrowflow.core.designsystem.component.PaperBackground
import com.arrowflow.core.designsystem.component.RoundIconButton
import com.arrowflow.core.designsystem.component.StreakPill
import com.arrowflow.core.designsystem.theme.ArrowFlowTheme
import com.arrowflow.core.designsystem.theme.GameTokens
import com.arrowflow.core.levelgen.DifficultyBand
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
            modifier = Modifier.size(204.dp),
        )

        GameButton(
            text = stringResource(R.string.home_play),
            onClick = { onPlayLevel(state.currentLevel) },
            leadingIconRes = ArrowFlowIconRes.Play,
            modifier = Modifier.widthIn(max = 280.dp).fillMaxWidth(),
        )

        LevelPill(
            label = "${stringResource(R.string.home_level_n, state.currentLevel)} • ${bandLabel(state.currentBand)}",
            highlighted = true,
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(GameTokens.Spacing.dp12),
        ) {
            QuickShortcutCard(
                title = stringResource(R.string.home_daily_challenge),
                iconRes = ArrowFlowIconRes.NavDaily,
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

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GameChip(
                label = stringResource(R.string.home_levels_map),
                selected = false,
                onClick = onOpenLevels,
                modifier = Modifier.weight(1f),
            )
            GameChip(
                label = stringResource(R.string.home_missions),
                selected = false,
                onClick = onOpenMissions,
                modifier = Modifier.weight(1f),
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GameChip(
                label = stringResource(R.string.home_daily_rewards),
                selected = !state.dailyRewardClaimedToday,
                onClick = onOpenDailyRewards,
                modifier = Modifier.weight(1f),
            )
            GameChip(
                label = stringResource(R.string.home_themes),
                selected = false,
                onClick = onOpenThemes,
                modifier = Modifier.weight(1f),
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
) {
    // Icon above the label, centered, as in the Home reference.
    GameCard(modifier = modifier, onClick = onClick) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ArrowFlowIcon(resId = iconRes, contentDescription = null, size = 32.dp)
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = ArrowFlowTheme.colors.navInk,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                maxLines = 2,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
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
