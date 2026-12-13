package com.arrowflow.feature.settings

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arrowflow.core.designsystem.component.ArrowFlowIcon
import com.arrowflow.core.designsystem.component.ArrowFlowIconRes
import com.arrowflow.core.designsystem.component.GameButton
import com.arrowflow.core.designsystem.component.GameCard
import com.arrowflow.core.designsystem.component.GameChip
import com.arrowflow.core.designsystem.component.GamePopup
import com.arrowflow.core.designsystem.component.GameSecondaryButton
import com.arrowflow.core.designsystem.component.GameTextButton
import com.arrowflow.core.designsystem.component.GameTopBar
import com.arrowflow.core.designsystem.component.PaperBackground
import com.arrowflow.core.designsystem.component.RoundIconButton
import com.arrowflow.core.designsystem.theme.ArrowFlowTheme
import com.arrowflow.core.designsystem.theme.GameTokens

/**
 * Full Profile screen opened from the Home avatar button (UI-11, matching `profile.webp`).
 */
@Composable
public fun ProfileRoute(
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showEditModal by remember { mutableStateOf(false) }
    var showSaveProgressPopup by remember { mutableStateOf(false) }

    ProfileScreen(
        state = state,
        onBack = onBack,
        onOpenSettings = onOpenSettings,
        onEditProfile = { showEditModal = true },
        onOpenSignIn = { showSaveProgressPopup = true },
        modifier = modifier,
    )

    if (showEditModal) {
        var nameInput by remember(state.displayName) { mutableStateOf(state.displayName) }
        var countryInput by remember(state.countryCode) { mutableStateOf(state.countryCode) }
        GamePopup(
            title = stringResource(R.string.settings_profile_title),
            closeContentDescription = stringResource(R.string.settings_close),
            onDismiss = { showEditModal = false },
        ) {
            OutlinedTextField(
                value = nameInput,
                onValueChange = { nameInput = it },
                label = { Text(stringResource(R.string.settings_display_name)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = countryInput,
                onValueChange = { countryInput = it },
                label = { Text(stringResource(R.string.settings_country)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            GameButton(
                text = stringResource(R.string.settings_save),
                onClick = {
                    viewModel.saveProfile(nameInput, countryInput, state.avatarId)
                    showEditModal = false
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    if (showSaveProgressPopup) {
        SaveProgressPopup(
            onContinueWithGoogle = { showSaveProgressPopup = false },
            onDismiss = { showSaveProgressPopup = false },
        )
    }
}

@Composable
public fun ProfileScreen(
    state: SettingsUiState,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    onEditProfile: () -> Unit,
    onOpenSignIn: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ArrowFlowTheme.colors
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
                title = stringResource(R.string.settings_profile_title),
                navigationIcon = {
                    RoundIconButton(
                        iconRes = ArrowFlowIconRes.Back,
                        contentDescription = stringResource(R.string.settings_back),
                        onClick = onBack,
                    )
                },
                actions = {
                    RoundIconButton(
                        iconRes = ArrowFlowIconRes.Settings,
                        contentDescription = stringResource(R.string.settings_title),
                        onClick = onOpenSettings,
                    )
                },
            )

            Column(
                modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Box(
                        modifier =
                            Modifier
                                .size(96.dp)
                                .clip(CircleShape)
                                .background(colors.surface)
                                .border(BorderStroke(2.dp, colors.boardBorder), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        ArrowFlowIcon(resId = ArrowFlowIconRes.Avatar, contentDescription = null, size = 72.dp)
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "${state.displayName.ifBlank { stringResource(R.string.profile_guest_name) }} ${countryFlag(state.countryCode)}",
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                            color = colors.navInk,
                        )
                        GameChip(
                            label = stringResource(R.string.profile_edit),
                            selected = false,
                            onClick = onEditProfile,
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.profile_stats_heading),
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.navInk,
                    modifier = Modifier.align(Alignment.Start),
                )

                // 3 columns x 2 rows of solid stat tiles (matches profile reference).
                // Perfect clears, best daily rank and time played are not tracked yet: shown as a dash.
                val statTiles =
                    listOf(
                        StatTileData(state.levelsCompleted.toString(), stringResource(R.string.profile_stat_levels), ArrowFlowIconRes.Podium, Color(0xFF7CC4B5)),
                        StatTileData(state.totalStars.toString(), stringResource(R.string.profile_stat_stars), ArrowFlowIconRes.StarFull, Color(0xFFFFD36B)),
                        StatTileData(state.bestStreak.toString(), stringResource(R.string.profile_stat_streak), ArrowFlowIconRes.Flame, Color(0xFFFFA24D)),
                        StatTileData("—", stringResource(R.string.profile_stat_perfect), ArrowFlowIconRes.Crown, Color(0xFFB99BE8)),
                        StatTileData("—", stringResource(R.string.profile_stat_rank), ArrowFlowIconRes.Medal, Color(0xFF7FB2EE)),
                        StatTileData("—", stringResource(R.string.profile_stat_time), ArrowFlowIconRes.Clock, Color(0xFFFF8A78)),
                    )
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    statTiles.chunked(3).forEach { rowTiles ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            rowTiles.forEach { tile ->
                                ProfileStatTile(
                                    value = tile.value,
                                    label = tile.label,
                                    iconRes = tile.iconRes,
                                    tintBg = tile.color,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }

                Text(
                    text = stringResource(R.string.profile_achievements_heading),
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.navInk,
                    modifier = Modifier.align(Alignment.Start),
                )

                GameCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        AchievementBadge(unlocked = state.levelsCompleted >= 1, iconRes = ArrowFlowIconRes.Medal)
                        AchievementBadge(unlocked = state.totalStars >= 10, iconRes = ArrowFlowIconRes.StarFull)
                        AchievementBadge(unlocked = state.bestStreak >= 3, iconRes = ArrowFlowIconRes.Flame)
                        AchievementBadge(unlocked = state.levelsCompleted >= 10, iconRes = ArrowFlowIconRes.Crown)
                        AchievementBadge(unlocked = state.bestStreak >= 14, iconRes = ArrowFlowIconRes.Shield)
                        AchievementBadge(unlocked = state.levelsCompleted >= 25, iconRes = ArrowFlowIconRes.Podium)
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
            }

            // Sign-in band pinned above the content (profile reference).
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .background(colors.boardBorder.copy(alpha = 0.35f))
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.save_progress_title),
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.navInk,
                )
                GameSecondaryButton(
                    text = stringResource(R.string.save_progress_google_cta),
                    onClick = onOpenSignIn,
                    leadingIconRes = ArrowFlowIconRes.UploadPending,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/** Turns a two-letter country code (e.g. "IN") into its flag emoji; empty if the code is not two letters. */
private fun countryFlag(code: String): String {
    val letters = code.trim().uppercase()
    if (letters.length != 2 || !letters.all { it in 'A'..'Z' }) return ""
    return letters.map { String(Character.toChars(0x1F1E6 + (it - 'A'))) }.joinToString("")
}

private data class StatTileData(
    val value: String,
    val label: String,
    val iconRes: Int,
    val color: Color,
)

@Composable
private fun ProfileStatTile(
    value: String,
    label: String,
    iconRes: Int,
    tintBg: Color,
    modifier: Modifier = Modifier,
) {
    val colors = ArrowFlowTheme.colors
    val shape = RoundedCornerShape(GameTokens.Radius.md)
    Column(
        modifier =
            modifier
                .clip(shape)
                .background(tintBg, shape)
                .border(BorderStroke(2.dp, androidx.compose.ui.graphics.lerp(tintBg, Color.Black, 0.35f)), shape)
                .padding(vertical = 12.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        ArrowFlowIcon(resId = iconRes, contentDescription = null, size = 26.dp)
        Text(
            text = value,
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
            color = colors.navInk,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = colors.navInk,
            textAlign = TextAlign.Center,
            maxLines = 2,
        )
    }
}

@Composable
private fun AchievementBadge(
    unlocked: Boolean,
    iconRes: Int,
) {
    val colors = ArrowFlowTheme.colors
    Box(
        modifier =
            Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(if (unlocked) colors.ctaReward.copy(alpha = 0.25f) else colors.surfaceRaised)
                .border(BorderStroke(2.dp, colors.boardBorder), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        ArrowFlowIcon(
            resId = if (unlocked) iconRes else ArrowFlowIconRes.Lock,
            contentDescription = null,
            size = 24.dp,
        )
    }
}

/**
 * Optional, non-forced Save Your Progress sign-in popup (UI-14, matching `save your progress log in.webp`).
 */
@Composable
public fun SaveProgressPopup(
    onContinueWithGoogle: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = ArrowFlowTheme.colors
    GamePopup(
        title = stringResource(R.string.save_progress_title),
        closeContentDescription = stringResource(R.string.settings_close),
        onDismiss = onDismiss,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ArrowFlowIcon(resId = ArrowFlowIconRes.UploadPending, contentDescription = null, size = 64.dp)
            Text(
                text = stringResource(R.string.save_progress_body),
                style = MaterialTheme.typography.bodyLarge,
                color = colors.textMuted,
                textAlign = TextAlign.Center,
            )
            GameSecondaryButton(
                text = stringResource(R.string.save_progress_google_cta),
                onClick = onContinueWithGoogle,
                leadingIconRes = ArrowFlowIconRes.UploadPending,
                modifier = Modifier.fillMaxWidth(),
            )
            GameTextButton(
                text = stringResource(R.string.save_progress_not_now),
                onClick = onDismiss,
                color = colors.textMuted,
            )
            Text(
                text = stringResource(R.string.save_progress_footer),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textMuted,
                textAlign = TextAlign.Center,
            )
        }
    }
}
