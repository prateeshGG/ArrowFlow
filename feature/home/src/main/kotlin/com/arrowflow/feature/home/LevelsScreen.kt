package com.arrowflow.feature.home

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.drawWithContent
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
import androidx.compose.foundation.layout.offset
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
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
 * Renders a continuous winding S-road connecting stars, current node, boss crown nodes, and milestone chests.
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
    val colorsBg = ArrowFlowTheme.colors.bg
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

            Spacer(modifier = Modifier.height(6.dp))
            ScreenTitle(text = stringResource(R.string.home_levels_title))
            Spacer(modifier = Modifier.height(8.dp))

            LazyColumn(
                modifier =
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .drawWithContent {
                            drawContent()
                            // Fade the top edge so rows scroll away softly under the header.
                            val fade = 28.dp.toPx()
                            drawRect(
                                brush = Brush.verticalGradient(listOf(colorsBg, Color.Transparent), startY = 0f, endY = fade),
                                size = Size(size.width, fade),
                            )
                        },
                verticalArrangement = Arrangement.spacedBy(0.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                itemsIndexed(state.levelNodes, key = { _, item -> item.levelIndex }) { idx, node ->
                    val curFrac = pathFractionForIndex(idx)
                    val nextNode = state.levelNodes.getOrNull(idx + 1)
                    val nextFrac = if (nextNode != null) pathFractionForIndex(idx + 1) else null
                    val prevNode = state.levelNodes.getOrNull(idx - 1)
                    val prevFrac = if (prevNode != null) pathFractionForIndex(idx - 1) else null

                    LevelPathRow(
                        node = node,
                        centerFrac = curFrac,
                        prevFrac = prevFrac,
                        nextFrac = nextFrac,
                        nextUnlocked = nextNode?.unlocked == true,
                        onPlayLevel = { if (node.unlocked) onPlayLevel(node.levelIndex) },
                    )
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

private fun pathFractionForIndex(idx: Int): Float =
    when (idx % 4) {
        0 -> 0.50f
        1 -> 0.24f
        2 -> 0.50f
        else -> 0.76f
    }

@Composable
private fun LevelPathRow(
    node: LevelNodeUi,
    centerFrac: Float,
    prevFrac: Float?,
    nextFrac: Float?,
    nextUnlocked: Boolean,
    onPlayLevel: () -> Unit,
) {
    val colors = ArrowFlowTheme.colors
    val roadBorderColor = colors.boardBorder
    val roadFillColor = if (node.unlocked && nextUnlocked) colors.primaryButtonFill.copy(alpha = 0.55f) else colors.surfaceRaised

    Box(
        modifier = Modifier.fillMaxWidth().height(126.dp),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width * centerFrac
            val cy = size.height * 0.52f
            val roadPath = Path()
            if (prevFrac != null) {
                val px = size.width * ((prevFrac + centerFrac) / 2f)
                roadPath.moveTo(px, 0f)
                roadPath.quadraticTo(cx, cy * 0.35f, cx, cy)
            }
            if (nextFrac != null) {
                val nx = size.width * ((centerFrac + nextFrac) / 2f)
                roadPath.moveTo(cx, cy)
                roadPath.quadraticTo(cx, size.height - (size.height - cy) * 0.35f, nx, size.height)
            }
            drawPath(
                path = roadPath,
                color = roadBorderColor,
                style = Stroke(width = 16.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
            drawPath(
                path = roadPath,
                color = roadFillColor,
                style = Stroke(width = 11.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }

        val alignment =
            when {
                centerFrac < 0.35f -> Alignment.CenterStart
                centerFrac > 0.65f -> Alignment.CenterEnd
                else -> Alignment.Center
            }
        val horizontalPad = if (alignment == Alignment.Center) 0.dp else 44.dp

        Box(
            modifier = Modifier.fillMaxSize().padding(horizontal = horizontalPad),
            contentAlignment = alignment,
        ) {
            Box(contentAlignment = Alignment.Center) {
                LevelNodeBubble(node = node, onClick = onPlayLevel)
                if (node.hasChest) {
                    val chestOffsetX = if (centerFrac < 0.5f) 56.dp else (-56).dp
                    ArrowFlowIcon(
                        resId = if (node.stars > 0) ArrowFlowIconRes.ChestOpen else ArrowFlowIconRes.ChestClosed,
                        contentDescription = stringResource(R.string.home_chest_desc),
                        size = 34.dp,
                        modifier = Modifier.offset(x = chestOffsetX),
                    )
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
            node.isCurrent -> colors.primaryButtonFill
            node.isBoss && node.unlocked -> colors.ctaReward
            node.unlocked -> colors.dangerCoral
            else -> colors.surfaceRaised
        }
    val borderColor =
        when {
            node.isCurrent -> colors.primaryButtonLip
            node.unlocked -> colors.dangerCoralLip
            else -> colors.boardBorder
        }
    val fg =
        when {
            node.isCurrent -> colors.onPrimaryButton
            node.unlocked -> colors.onPrimaryButton
            else -> colors.textMuted
        }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        if (node.isBoss) {
            ArrowFlowIcon(
                resId = ArrowFlowIconRes.Crown,
                contentDescription = stringResource(R.string.home_challenge_tag),
                size = 26.dp,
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
                    .border(BorderStroke(3.dp, borderColor), CircleShape)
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
                        size = 15.dp,
                    )
                } else if (node.isCurrent) {
                    ArrowFlowIcon(
                        resId = ArrowFlowIconRes.Play,
                        contentDescription = null,
                        size = 15.dp,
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
