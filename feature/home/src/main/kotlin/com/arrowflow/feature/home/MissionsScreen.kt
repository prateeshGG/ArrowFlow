package com.arrowflow.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arrowflow.core.designsystem.component.ArrowFlowIcon
import com.arrowflow.core.designsystem.component.ArrowFlowIconRes
import com.arrowflow.core.designsystem.component.GameButton
import com.arrowflow.core.designsystem.component.GameCard
import com.arrowflow.core.designsystem.component.GameProgress
import com.arrowflow.core.designsystem.component.GameTopBar
import com.arrowflow.core.designsystem.component.PaperBackground
import com.arrowflow.core.designsystem.component.RoundIconButton
import com.arrowflow.core.designsystem.theme.ArrowFlowTheme
import com.arrowflow.core.designsystem.theme.GameTokens

/**
 * Missions screen with 3 daily missions, claim flow, bonus chest, and reset timer (UI-10, matching `missions.webp`).
 */
@Composable
public fun MissionsRoute(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    MissionsScreen(
        state = state,
        onBack = onBack,
        onClaimMission = viewModel::claimMission,
        onClaimBonusChest = viewModel::claimBonusChest,
        modifier = modifier,
    )
}

@Composable
public fun MissionsScreen(
    state: HomeUiState,
    onBack: () -> Unit,
    onClaimMission: (String) -> Unit,
    onClaimBonusChest: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ArrowFlowTheme.colors
    val claimedCount = state.missions.count { it.claimed }
    val totalMissions = state.missions.size.coerceAtLeast(1)
    val bonusReady = claimedCount == state.missions.size && state.missions.isNotEmpty() && !state.bonusChestClaimed

    PaperBackground(modifier = modifier.fillMaxSize()) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .widthIn(max = GameTokens.Sizes.contentMaxWidth)
                    .align(Alignment.TopCenter)
                    .padding(horizontal = GameTokens.Spacing.dp16),
        ) {
            GameTopBar(
                title = stringResource(R.string.home_missions),
                navigationIcon = {
                    RoundIconButton(
                        iconRes = ArrowFlowIconRes.Back,
                        contentDescription = stringResource(R.string.home_back),
                        onClick = onBack,
                    )
                },
            )
            Column(
                modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.missions_resets_in, formatResetTimer(state.msUntilMissionReset)),
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textMuted,
                )

                state.missions.forEach { mission ->
                    MissionCard(
                        mission = mission,
                        onClaim = { onClaimMission(mission.id) },
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
                GameCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            ArrowFlowIcon(
                                resId = if (state.bonusChestClaimed) ArrowFlowIconRes.ChestOpen else ArrowFlowIconRes.ChestClosed,
                                contentDescription = null,
                                size = 36.dp,
                            )
                            Text(
                                text = stringResource(R.string.missions_bonus_chest),
                                style = MaterialTheme.typography.titleLarge,
                                color = colors.navInk,
                            )
                        }
                        BonusChestTrack(claimed = claimedCount, total = totalMissions)
                        GameButton(
                            text =
                                when {
                                    state.bonusChestClaimed -> stringResource(R.string.missions_claimed)
                                    bonusReady -> stringResource(R.string.missions_claim_chest)
                                    else -> stringResource(R.string.missions_chest_progress, claimedCount, totalMissions)
                                },
                            onClick = onClaimBonusChest,
                            enabled = bonusReady,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun MissionCard(
    mission: MissionUi,
    onClaim: () -> Unit,
) {
    val colors = ArrowFlowTheme.colors
    val title =
        when (mission.titleKey) {
            "clear_5_levels" -> stringResource(R.string.missions_clear_5)
            "perfect_clear" -> stringResource(R.string.missions_perfect_clear)
            else -> stringResource(R.string.missions_finish_daily)
        }
    GameCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.navInk,
                )
                GameProgress(
                    progress = mission.progress.toFloat() / mission.target.coerceAtLeast(1).toFloat(),
                    label = "${mission.progress}/${mission.target}",
                )
            }
            Box(
                modifier =
                    Modifier
                        .width(88.dp)
                        .then(
                            if (!mission.claimed && !mission.completed) {
                                Modifier
                                    .background(colors.surfaceRaised, androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
                                    .padding(vertical = 10.dp)
                            } else {
                                Modifier
                            },
                        ),
                contentAlignment = Alignment.Center,
            ) {
            if (mission.claimed) {
                ArrowFlowIcon(
                    resId = ArrowFlowIconRes.CheckCircle,
                    contentDescription = stringResource(R.string.missions_claimed),
                    size = 32.dp,
                )
            } else if (mission.completed) {
                GameButton(
                    text = stringResource(R.string.missions_claim),
                    onClick = onClaim,
                )
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    ArrowFlowIcon(
                        resId = if (mission.rewardIsHint) ArrowFlowIconRes.Hint else ArrowFlowIconRes.Coin,
                        contentDescription = null,
                        size = 28.dp,
                    )
                    Text(
                        text = "+${mission.rewardAmount}",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = colors.navInk,
                    )
                }
            }
            }
        }
    }
}

@Composable
private fun BonusChestTrack(
    claimed: Int,
    total: Int,
) {
    Box(modifier = Modifier.fillMaxWidth().height(44.dp), contentAlignment = Alignment.Center) {
        GameProgress(
            progress = claimed.toFloat() / total.coerceAtLeast(1).toFloat(),
            modifier = Modifier.padding(horizontal = 14.dp),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Three milestone chests along the track; each opens once that many missions are claimed.
            for (step in 1..3) {
                val reached = claimed * 3 >= step * total
                ArrowFlowIcon(
                    resId = if (reached) ArrowFlowIconRes.ChestOpen else ArrowFlowIconRes.ChestClosed,
                    contentDescription = null,
                    size = 40.dp,
                )
            }
        }
    }
}

private fun formatResetTimer(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val hrs = totalSec / 3600L
    val mins = (totalSec % 3600L) / 60L
    val secs = totalSec % 60L
    return "%02d:%02d:%02d".format(hrs, mins, secs)
}
