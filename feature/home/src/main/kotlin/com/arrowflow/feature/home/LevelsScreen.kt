package com.arrowflow.feature.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arrowflow.core.designsystem.component.ArrowFlowIcon
import com.arrowflow.core.designsystem.component.ArrowFlowIconRes
import com.arrowflow.core.designsystem.component.CoinPill
import com.arrowflow.core.designsystem.component.PaperBackground
import com.arrowflow.core.designsystem.component.RoundIconButton
import com.arrowflow.core.designsystem.component.ScreenTitle
import com.arrowflow.core.designsystem.component.StarRating
import com.arrowflow.core.designsystem.component.StreakPill
import com.arrowflow.core.designsystem.theme.ArrowFlowTheme
import com.arrowflow.core.designsystem.theme.GameTokens

/**
 * Separate Levels screen opened from Home (UI-07, matching `levels.webp`).
 * Shows winding level nodes with stars, current node, boss nodes (crown + CHALLENGE), and milestone chests.
 */
@Composable
public fun LevelsRoute(
    onBack: () -> Unit,
    onPlayLevel: (Int) -> Unit,
    onOpenShop: () -> Unit,
    onOpenStreak: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LevelsScreen(
        state = state,
        onBack = onBack,
        onPlayLevel = { level ->
            val node = state.levelNodes.firstOrNull { it.levelIndex == level }
            if (node?.isBoss == true) {
                viewModel.showChallengeIntro(level)
            } else {
                onPlayLevel(level)
            }
        },
        onStartChallengeLevel = { lvl ->
            viewModel.dismissChallengeIntro()
            onPlayLevel(lvl)
        },
        onDismissChallengeIntro = viewModel::dismissChallengeIntro,
        onOpenShop = onOpenShop,
        onOpenStreak = onOpenStreak,
        onOpenSettings = onOpenSettings,
        modifier = modifier,
    )
}

@Composable
public fun LevelsScreen(
    state: HomeUiState,
    onBack: () -> Unit,
    onPlayLevel: (Int) -> Unit,
    onStartChallengeLevel: (Int) -> Unit,
    onDismissChallengeIntro: () -> Unit,
    onOpenShop: () -> Unit,
    onOpenStreak: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    PaperBackground(modifier = modifier.fillMaxSize()) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .widthIn(max = GameTokens.Sizes.contentMaxWidth)
                    .align(Alignment.TopCenter)
                    .padding(horizontal = GameTokens.Spacing.dp16, vertical = GameTokens.Spacing.dp12),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RoundIconButton(
                    iconRes = ArrowFlowIconRes.Back,
                    contentDescription = stringResource(R.string.home_back),
                    onClick = onBack,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CoinPill(
                        coins = state.coins,
                        contentDescription = stringResource(R.string.home_coins_desc, state.coins),
                        onAddClick = onOpenShop,
                    )
                    StreakPill(
                        streakDays = state.streakDays,
                        contentDescription = stringResource(R.string.home_streak_desc, state.streakDays),
                        onClick = onOpenStreak,
                    )
                }
                RoundIconButton(
                    iconRes = ArrowFlowIconRes.Settings,
                    contentDescription = stringResource(R.string.home_settings_desc),
                    onClick = onOpenSettings,
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            ScreenTitle(text = stringResource(R.string.home_levels_title))
            Spacer(modifier = Modifier.height(12.dp))

            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(GameTokens.Spacing.dp16),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                itemsIndexed(state.levelNodes, key = { _, item -> item.levelIndex }) { idx, node ->
                    val alignment =
                        when (idx % 3) {
                            0 -> Alignment.Center
                            1 -> Alignment.CenterStart
                            else -> Alignment.CenterEnd
                        }
                    val pathColor = ArrowFlowTheme.colors.boardBorder
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 36.dp),
                            contentAlignment = alignment,
                        ) {
                            LevelNodeBubble(
                                node = node,
                                onClick = { if (node.unlocked) onPlayLevel(node.levelIndex) },
                            )
                        }
                        if (idx < state.levelNodes.lastIndex) {
                            val startFrac = when (idx % 3) { 0 -> 0.5f; 1 -> 0.22f; else -> 0.78f }
                            val endFrac = when ((idx + 1) % 3) { 0 -> 0.5f; 1 -> 0.22f; else -> 0.78f }
                            Canvas(modifier = Modifier.fillMaxWidth().height(26.dp)) {
                                val path =
                                    Path().apply {
                                        moveTo(size.width * startFrac, 0f)
                                        quadraticTo(size.width * 0.5f, size.height * 0.5f, size.width * endFrac, size.height)
                                    }
                                drawPath(
                                    path = path,
                                    color = pathColor,
                                    style =
                                        Stroke(
                                            width = 5.dp.toPx(),
                                            cap = StrokeCap.Round,
                                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f)),
                                        ),
                                )
                            }
                        }
                    }
                }
            }
        }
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
private fun LevelNodeBubble(
    node: LevelNodeUi,
    onClick: () -> Unit,
) {
    val colors = ArrowFlowTheme.colors
    val bg =
        when {
            node.isCurrent -> colors.primaryButtonFill
            node.isBoss && node.unlocked -> colors.ctaReward
            node.unlocked -> colors.dangerCoral
            else -> colors.surfaceRaised
        }
    val fg =
        when {
            node.isCurrent -> colors.onPrimaryButton
            node.unlocked -> colors.onPrimaryButton
            else -> colors.textMuted
        }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (node.hasChest) {
            ArrowFlowIcon(
                resId = if (node.stars > 0) ArrowFlowIconRes.ChestOpen else ArrowFlowIconRes.ChestClosed,
                contentDescription = stringResource(R.string.home_chest_desc),
                size = 34.dp,
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (node.isBoss) {
                ArrowFlowIcon(
                    resId = ArrowFlowIconRes.Crown,
                    contentDescription = stringResource(R.string.home_challenge_tag),
                    size = 28.dp,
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
                        .size(if (node.isCurrent) 78.dp else 66.dp)
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        .clip(CircleShape)
                        .background(bg, CircleShape)
                        .border(BorderStroke(2.5.dp, colors.boardBorder), CircleShape)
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
                        ArrowFlowIcon(
                            resId = ArrowFlowIconRes.Lock,
                            contentDescription = null,
                            size = 16.dp,
                        )
                    } else if (node.isCurrent) {
                        ArrowFlowIcon(
                            resId = ArrowFlowIconRes.Play,
                            contentDescription = null,
                            size = 16.dp,
                        )
                    }
                }
            }
            if (node.isBoss) {
                Text(
                    text = stringResource(R.string.home_challenge_tag),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = colors.navInk,
                )
            }
        }
    }
}
