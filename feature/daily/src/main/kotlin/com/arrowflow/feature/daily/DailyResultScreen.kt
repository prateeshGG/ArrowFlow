package com.arrowflow.feature.daily

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arrowflow.core.designsystem.component.ArrowFlowIcon
import com.arrowflow.core.designsystem.component.ArrowFlowIconRes
import com.arrowflow.core.designsystem.component.GameButton
import com.arrowflow.core.designsystem.component.GameCard
import com.arrowflow.core.designsystem.component.GameRow
import com.arrowflow.core.designsystem.component.GameSecondaryButton
import com.arrowflow.core.designsystem.component.GameTextButton
import com.arrowflow.core.designsystem.component.PaperBackground
import com.arrowflow.core.designsystem.component.ScreenTitle
import com.arrowflow.core.designsystem.theme.ArrowFlowTheme
import com.arrowflow.core.designsystem.theme.DisplayFontFamily
import com.arrowflow.core.designsystem.theme.GameTokens

/**
 * Full Daily Challenge Complete result screen (UI-08, matching `daily challenge complete.webp`).
 */
@Composable
public fun DailyResultRoute(
    onOpenLeaderboard: () -> Unit,
    onBackHome: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: DailyViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    DailyResultScreen(
        state = state,
        onOpenLeaderboard = onOpenLeaderboard,
        onBackHome = onBackHome,
        modifier = modifier,
    )
}

@Composable
public fun DailyResultScreen(
    state: DailyUiState,
    onOpenLeaderboard: () -> Unit,
    onBackHome: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ArrowFlowTheme.colors
    val context = LocalContext.current
    val score = state.todayScore ?: 0
    val rank = state.todayRank
    val shareMessage =
        stringResource(R.string.daily_result_share_text, state.dateUtc, score, state.currentStreak)

    PaperBackground(modifier = modifier.fillMaxSize()) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .widthIn(max = GameTokens.Sizes.contentMaxWidth)
                    .align(Alignment.TopCenter)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = GameTokens.Spacing.dp16, vertical = GameTokens.Spacing.dp24),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ArrowFlowIcon(resId = ArrowFlowIconRes.StarFull, contentDescription = null, size = 24.dp)
                Text(
                    text = stringResource(R.string.daily_title).uppercase(),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.navInk,
                )
                ArrowFlowIcon(resId = ArrowFlowIconRes.StarFull, contentDescription = null, size = 24.dp)
            }
            ScreenTitle(text = stringResource(R.string.daily_result_complete_header))

            GameCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = score.toString(),
                        style =
                            MaterialTheme.typography.displayLarge.copy(
                                fontFamily = DisplayFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 44.sp,
                            ),
                        color = colors.navSelected,
                    )
                    Text(
                        text = stringResource(R.string.daily_result_your_score),
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.textMuted,
                    )
                    if (rank != null) {
                        Box(
                            modifier =
                                Modifier
                                    .clip(RoundedCornerShape(GameTokens.Radius.pill))
                                    .background(colors.primaryButtonFill.copy(alpha = 0.2f))
                                    .border(
                                        BorderStroke(1.5.dp, colors.primaryButtonFill),
                                        RoundedCornerShape(GameTokens.Radius.pill),
                                    ).padding(horizontal = 16.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.daily_rank_badge, rank),
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.navSelected,
                            )
                        }
                    }
                    Row(
                        modifier =
                            Modifier
                                .clip(RoundedCornerShape(GameTokens.Radius.pill))
                                .background(colors.offlineBannerBg)
                                .border(
                                    BorderStroke(1.5.dp, colors.offlineBannerBorder),
                                    RoundedCornerShape(GameTokens.Radius.pill),
                                ).padding(horizontal = 14.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ArrowFlowIcon(resId = ArrowFlowIconRes.Flame, contentDescription = null, size = 18.dp)
                        Text(
                            text = stringResource(R.string.daily_streak_days, state.currentStreak),
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.offlineBannerText,
                        )
                        if (state.streakShields > 0) {
                            ArrowFlowIcon(resId = ArrowFlowIconRes.Shield, contentDescription = null, size = 18.dp)
                        }
                    }
                }
            }

            GameCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    ResultStatColumn(
                        label = stringResource(R.string.daily_result_par),
                        value = "${state.parMoves}",
                        iconRes = ArrowFlowIconRes.CheckCircle,
                    )
                    ResultStatColumn(
                        label = stringResource(R.string.daily_my_streak),
                        value = "${state.currentStreak}d",
                        iconRes = ArrowFlowIconRes.Flame,
                    )
                    ResultStatColumn(
                        label = stringResource(R.string.daily_result_shields_short),
                        value = "${state.streakShields}",
                        iconRes = ArrowFlowIconRes.Shield,
                    )
                }
            }

            GameCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.daily_result_mini_leaderboard),
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.navInk,
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    )
                    GameRow(
                        title = stringResource(R.string.daily_result_you),
                        subtitle = if (rank != null) stringResource(R.string.daily_rank_badge, rank) else state.dateUtc,
                        highlighted = true,
                        leading = {
                            ArrowFlowIcon(resId = ArrowFlowIconRes.Avatar, contentDescription = null, size = 28.dp)
                        },
                        trailing = {
                            Text(
                                text = score.toString(),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = colors.navSelected,
                            )
                        },
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                GameButton(
                    text = stringResource(R.string.daily_result_share),
                    onClick = {
                        val intent =
                            Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, shareMessage)
                            }
                        runCatching { context.startActivity(Intent.createChooser(intent, shareMessage)) }
                    },
                    leadingIconRes = ArrowFlowIconRes.Share,
                    modifier = Modifier.weight(1f),
                )
                GameSecondaryButton(
                    text = stringResource(R.string.daily_result_view_leaderboard),
                    onClick = onOpenLeaderboard,
                    leadingIconRes = ArrowFlowIconRes.Podium,
                    modifier = Modifier.weight(1f),
                )
            }

            GameTextButton(
                text = stringResource(R.string.daily_result_back_home),
                onClick = onBackHome,
                color = colors.navInk,
            )
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun ResultStatColumn(
    label: String,
    value: String,
    iconRes: Int,
) {
    val colors = ArrowFlowTheme.colors
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textMuted,
            textAlign = TextAlign.Center,
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ArrowFlowIcon(resId = iconRes, contentDescription = null, size = 18.dp)
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = colors.navInk,
            )
        }
    }
}
