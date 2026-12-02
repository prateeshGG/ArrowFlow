package com.arrowflow.feature.settings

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arrowflow.core.data.local.settings.ColorblindMode
import com.arrowflow.core.designsystem.component.ArrowFlowIcon
import com.arrowflow.core.designsystem.component.ArrowFlowIconRes
import com.arrowflow.core.designsystem.component.CandyButton
import com.arrowflow.core.designsystem.component.CandyButtonVariant
import com.arrowflow.core.designsystem.component.GameButton
import com.arrowflow.core.designsystem.component.GameCard
import com.arrowflow.core.designsystem.component.GameChip
import com.arrowflow.core.designsystem.component.GamePopup
import com.arrowflow.core.designsystem.component.GameSecondaryButton
import com.arrowflow.core.designsystem.component.GameToast
import com.arrowflow.core.designsystem.component.GameToggle
import com.arrowflow.core.designsystem.component.GameTopBar
import com.arrowflow.core.designsystem.component.PaperBackground
import com.arrowflow.core.designsystem.component.RoundIconButton
import com.arrowflow.core.designsystem.theme.ArrowFlowTheme
import com.arrowflow.core.designsystem.theme.ArrowFlowThemeCatalog
import com.arrowflow.core.designsystem.theme.ArrowFlowThemeId
import com.arrowflow.core.designsystem.theme.GameTokens

@Composable
public fun SettingsRoute(
    onBack: () -> Unit,
    onLanguageChange: (String) -> Unit,
    onDeleteAccount: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    SettingsScreen(
        state = state,
        onBack = onBack,
        onToggleSound = viewModel::setSound,
        onToggleHaptics = viewModel::setHaptics,
        onToggleReducedMotion = viewModel::setReducedMotion,
        onToggleColorblind = viewModel::setColorblind,
        onToggleBatterySaver = viewModel::setBatterySaver,
        onToggleScreenReaderHints = viewModel::setScreenReaderHints,
        onToggleNotifications = viewModel::setNotifications,
        onSelectLanguage = { tag ->
            viewModel.setLanguage(tag)
            onLanguageChange(tag)
        },
        onSelectTheme = viewModel::setTheme,
        onOpenModal = viewModel::openModal,
        onRestorePurchases = viewModel::restorePurchases,
        onSaveProfile = viewModel::saveProfile,
        onConfirmDelete = { viewModel.confirmDeleteAccount(onDeleteAccount) },
        onSelectAnimationSpeed = viewModel::setAnimationSpeed,
        modifier = modifier,
    )
}

@Composable
public fun SettingsScreen(
    state: SettingsUiState,
    onBack: () -> Unit,
    onToggleSound: (Boolean) -> Unit,
    onToggleHaptics: (Boolean) -> Unit,
    onToggleReducedMotion: (Boolean) -> Unit,
    onToggleColorblind: (Boolean) -> Unit,
    onToggleBatterySaver: (Boolean) -> Unit,
    onToggleScreenReaderHints: (Boolean) -> Unit,
    onToggleNotifications: (Boolean) -> Unit,
    onSelectLanguage: (String) -> Unit,
    onSelectTheme: (String) -> Unit,
    onOpenModal: (SettingsModal) -> Unit,
    onRestorePurchases: () -> Unit,
    onSaveProfile: (String, String, Int) -> Unit,
    onConfirmDelete: () -> Unit,
    modifier: Modifier = Modifier,
    onSelectAnimationSpeed: (Float) -> Unit = {},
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
                title = stringResource(R.string.settings_title),
                navigationIcon = {
                    RoundIconButton(
                        iconRes = ArrowFlowIconRes.Back,
                        contentDescription = stringResource(R.string.settings_back),
                        onClick = onBack,
                    )
                },
            )

            Column(
                modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                GameCard(modifier = Modifier.fillMaxWidth()) {
                    SettingsTogglesSection(
                        state = state,
                        onToggleSound = onToggleSound,
                        onToggleHaptics = onToggleHaptics,
                        onToggleReducedMotion = onToggleReducedMotion,
                        onToggleColorblind = onToggleColorblind,
                        onToggleBatterySaver = onToggleBatterySaver,
                        onToggleScreenReaderHints = onToggleScreenReaderHints,
                        onToggleNotifications = onToggleNotifications,
                    )
                }

                GameCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        AnimationSpeedRow(
                            currentSpeed = state.settings.animationSpeed,
                            onSelectSpeed = onSelectAnimationSpeed,
                        )
                        SettingsDivider()
                        LanguageSelectorRow(
                            currentLang = state.settings.language,
                            onSelectLanguage = onSelectLanguage,
                        )
                        SettingsDivider()
                        ThemeSwatchRow(
                            currentThemeId = state.settings.themeId,
                            onSelectTheme = onSelectTheme,
                        )
                    }
                }

                GameCard(modifier = Modifier.fillMaxWidth()) {
                    SettingsAccountAndLegalSection(
                        state = state,
                        onOpenModal = onOpenModal,
                        onRestorePurchases = onRestorePurchases,
                    )
                }

                Text(
                    text = stringResource(R.string.settings_version_footer),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textMuted,
                    modifier = Modifier.align(Alignment.CenterHorizontally).padding(vertical = 8.dp),
                )
                Spacer(modifier = Modifier.height(12.dp))
            }
        }

        state.toastKey?.let { key ->
            SettingsToast(
                toastKey = key,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 24.dp),
            )
        }
    }

    RenderSettingsModal(
        state = state,
        onDismiss = { onOpenModal(SettingsModal.NONE) },
        onSaveProfile = onSaveProfile,
        onConfirmDelete = onConfirmDelete,
    )
}

@Composable
private fun SettingsDivider() {
    HorizontalDivider(
        color = ArrowFlowTheme.colors.boardBorder.copy(alpha = 0.55f),
        modifier = Modifier.padding(horizontal = 16.dp),
    )
}

@Composable
private fun SettingsFlatRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    titleColor: Color = ArrowFlowTheme.colors.navInk,
    iconRes: Int? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    val colors = ArrowFlowTheme.colors
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 56.dp)
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (iconRes != null) {
            ArrowFlowIcon(resId = iconRes, contentDescription = null, size = 24.dp)
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = titleColor,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    color = colors.textMuted,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (trailing != null) {
            trailing()
        }
    }
}

@Composable
private fun SettingsTogglesSection(
    state: SettingsUiState,
    onToggleSound: (Boolean) -> Unit,
    onToggleHaptics: (Boolean) -> Unit,
    onToggleReducedMotion: (Boolean) -> Unit,
    onToggleColorblind: (Boolean) -> Unit,
    onToggleBatterySaver: (Boolean) -> Unit,
    onToggleScreenReaderHints: (Boolean) -> Unit,
    onToggleNotifications: (Boolean) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        SettingsToggleRow(
            title = stringResource(R.string.settings_sound),
            iconRes = ArrowFlowIconRes.Sound,
            checked = state.settings.soundEnabled,
            onCheckedChange = onToggleSound,
        )
        SettingsDivider()
        SettingsToggleRow(
            title = stringResource(R.string.settings_haptics),
            iconRes = ArrowFlowIconRes.Haptics,
            checked = state.settings.hapticsEnabled,
            onCheckedChange = onToggleHaptics,
        )
        SettingsDivider()
        SettingsToggleRow(
            title = stringResource(R.string.settings_reduced_motion),
            iconRes = ArrowFlowIconRes.Settings,
            checked = state.settings.reducedMotion,
            onCheckedChange = onToggleReducedMotion,
        )
        SettingsDivider()
        SettingsToggleRow(
            title = stringResource(R.string.settings_colorblind),
            iconRes = ArrowFlowIconRes.Palette,
            checked = state.settings.colorblindMode == ColorblindMode.COLORBLIND,
            onCheckedChange = onToggleColorblind,
        )
        SettingsDivider()
        SettingsToggleRow(
            title = stringResource(R.string.settings_battery_saver),
            iconRes = ArrowFlowIconRes.OfflineBolt,
            checked = state.settings.batterySaverMode,
            onCheckedChange = onToggleBatterySaver,
        )
        SettingsDivider()
        SettingsToggleRow(
            title = stringResource(R.string.settings_screen_reader_hints),
            iconRes = ArrowFlowIconRes.Hint,
            checked = state.settings.screenReaderHints,
            onCheckedChange = onToggleScreenReaderHints,
        )
        SettingsDivider()
        SettingsToggleRow(
            title = stringResource(R.string.settings_notifications),
            iconRes = ArrowFlowIconRes.Bell,
            checked = state.settings.notificationsOptIn,
            onCheckedChange = onToggleNotifications,
        )
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    iconRes: Int,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    SettingsFlatRow(
        title = title,
        iconRes = iconRes,
        trailing = {
            GameToggle(
                checked = checked,
                onCheckedChange = onCheckedChange,
                contentDescription = title,
            )
        },
        onClick = { onCheckedChange(!checked) },
    )
}

@Composable
private fun AnimationSpeedRow(
    currentSpeed: Float,
    onSelectSpeed: (Float) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ArrowFlowIcon(resId = ArrowFlowIconRes.Skip, contentDescription = null, size = 24.dp)
            Text(
                text = stringResource(R.string.settings_animation_speed),
                style = MaterialTheme.typography.titleMedium,
                color = ArrowFlowTheme.colors.navInk,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            GameChip(
                label = "0.5x",
                selected = currentSpeed <= 0.75f,
                onClick = { onSelectSpeed(0.5f) },
                modifier = Modifier.weight(1f),
            )
            GameChip(
                label = "1x",
                selected = currentSpeed in 0.76f..1.25f,
                onClick = { onSelectSpeed(1.0f) },
                modifier = Modifier.weight(1f),
            )
            GameChip(
                label = "1.5x",
                selected = currentSpeed > 1.25f,
                onClick = { onSelectSpeed(1.5f) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun LanguageSelectorRow(
    currentLang: String,
    onSelectLanguage: (String) -> Unit,
) {
    val activeHindi = currentLang.startsWith("hi")
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ArrowFlowIcon(resId = ArrowFlowIconRes.Globe, contentDescription = null, size = 24.dp)
            Text(
                text = stringResource(R.string.settings_language),
                style = MaterialTheme.typography.titleMedium,
                color = ArrowFlowTheme.colors.navInk,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            GameChip(
                label = stringResource(R.string.settings_language_english),
                selected = !activeHindi,
                onClick = { onSelectLanguage("en") },
                modifier = Modifier.weight(1f),
            )
            GameChip(
                label = stringResource(R.string.settings_language_hindi),
                selected = activeHindi,
                onClick = { onSelectLanguage("hi") },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun ThemeSwatchRow(
    currentThemeId: String,
    onSelectTheme: (String) -> Unit,
) {
    val active = ArrowFlowThemeId.fromId(currentThemeId)
    SettingsFlatRow(
        title = stringResource(R.string.settings_theme),
        iconRes = ArrowFlowIconRes.Palette,
        trailing = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ArrowFlowThemeId.entries.forEach { theme ->
                    val swatch = ArrowFlowThemeCatalog.tokensFor(theme)
                    val isSelected = theme == active
                    Box(
                        modifier =
                            Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(swatch.ctaPrimary)
                                .border(
                                    BorderStroke(if (isSelected) 3.dp else 1.5.dp, swatch.textPrimary),
                                    CircleShape,
                                ).clickable { onSelectTheme(theme.id) },
                    )
                }
            }
        },
    )
}

@Composable
private fun SettingsAccountAndLegalSection(
    state: SettingsUiState,
    onOpenModal: (SettingsModal) -> Unit,
    onRestorePurchases: () -> Unit,
) {
    val colors = ArrowFlowTheme.colors
    Column(modifier = Modifier.fillMaxWidth()) {
        SettingsFlatRow(
            title = stringResource(R.string.settings_profile),
            subtitle = "${state.displayName} • ${state.countryCode}",
            iconRes = ArrowFlowIconRes.Avatar,
            onClick = { onOpenModal(SettingsModal.PROFILE) },
        )
        SettingsDivider()
        SettingsFlatRow(
            title = stringResource(R.string.settings_restore_purchases),
            iconRes = ArrowFlowIconRes.Retry,
            onClick = onRestorePurchases,
        )
        SettingsDivider()
        SettingsFlatRow(
            title = stringResource(R.string.settings_support),
            onClick = { onOpenModal(SettingsModal.SUPPORT) },
        )
        SettingsDivider()
        SettingsFlatRow(
            title = stringResource(R.string.settings_licenses),
            onClick = { onOpenModal(SettingsModal.LICENSES) },
        )
        SettingsDivider()
        SettingsFlatRow(
            title = stringResource(R.string.settings_privacy),
            onClick = { onOpenModal(SettingsModal.PRIVACY) },
        )
        SettingsDivider()
        SettingsFlatRow(
            title = stringResource(R.string.settings_terms),
            onClick = { onOpenModal(SettingsModal.TERMS) },
        )
        SettingsDivider()
        SettingsFlatRow(
            title = stringResource(R.string.settings_delete_account),
            titleColor = colors.dangerCoralLip,
            onClick = { onOpenModal(SettingsModal.DELETE_CONFIRM) },
        )
    }
}

@Composable
private fun SettingsToast(
    toastKey: String,
    modifier: Modifier = Modifier,
) {
    val msg =
        when (toastKey) {
            "saved" -> stringResource(R.string.settings_toast_saved)
            "restored" -> stringResource(R.string.settings_toast_restored)
            "deleted" -> stringResource(R.string.settings_toast_deleted)
            else -> stringResource(R.string.settings_toast_invalid_name)
        }
    GameToast(message = msg, modifier = modifier)
}

@Composable
private fun RenderSettingsModal(
    state: SettingsUiState,
    onDismiss: () -> Unit,
    onSaveProfile: (String, String, Int) -> Unit,
    onConfirmDelete: () -> Unit,
) {
    val closeDesc = stringResource(R.string.settings_close)
    when (state.modal) {
        SettingsModal.NONE -> Unit
        SettingsModal.PROFILE ->
            ProfileModal(
                state = state,
                closeDesc = closeDesc,
                onDismiss = onDismiss,
                onSaveProfile = onSaveProfile,
            )
        SettingsModal.SUPPORT ->
            InfoModal(
                title = stringResource(R.string.settings_support),
                body = "${stringResource(
                    R.string.settings_faq_body,
                )}\n\n${stringResource(R.string.settings_support_email)}",
                closeDesc = closeDesc,
                onDismiss = onDismiss,
            )
        SettingsModal.LICENSES ->
            InfoModal(
                title = stringResource(R.string.settings_licenses),
                body = stringResource(R.string.settings_licenses_body),
                closeDesc = closeDesc,
                onDismiss = onDismiss,
            )
        SettingsModal.PRIVACY ->
            InfoModal(
                title = stringResource(R.string.settings_privacy),
                body = stringResource(R.string.settings_privacy_body),
                closeDesc = closeDesc,
                onDismiss = onDismiss,
            )
        SettingsModal.TERMS ->
            InfoModal(
                title = stringResource(R.string.settings_terms),
                body = stringResource(R.string.settings_terms_body),
                closeDesc = closeDesc,
                onDismiss = onDismiss,
            )
        SettingsModal.DELETE_CONFIRM ->
            GamePopup(
                title = stringResource(R.string.settings_delete_confirm_title),
                closeContentDescription = closeDesc,
                onDismiss = onDismiss,
            ) {
                Text(
                    text = stringResource(R.string.settings_delete_confirm_body),
                    style = MaterialTheme.typography.bodyLarge,
                    color = ArrowFlowTheme.colors.textMuted,
                )
                CandyButton(
                    text = stringResource(R.string.settings_delete_confirm_action),
                    onClick = onConfirmDelete,
                    variant = CandyButtonVariant.DANGER,
                    modifier = Modifier.fillMaxWidth(),
                )
                GameSecondaryButton(
                    text = stringResource(R.string.settings_cancel),
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
    }
}

@Composable
private fun ProfileModal(
    state: SettingsUiState,
    closeDesc: String,
    onDismiss: () -> Unit,
    onSaveProfile: (String, String, Int) -> Unit,
) {
    var nameInput by remember(state.displayName) { mutableStateOf(state.displayName) }
    var countryInput by remember(state.countryCode) { mutableStateOf(state.countryCode) }
    GamePopup(
        title = stringResource(R.string.settings_profile_title),
        closeContentDescription = closeDesc,
        onDismiss = onDismiss,
    ) {
        Text(
            text =
                "${stringResource(R.string.settings_stats_levels, state.levelsCompleted)} • " +
                    "${stringResource(R.string.settings_stats_stars, state.totalStars)} • " +
                    stringResource(R.string.settings_stats_streak, state.bestStreak),
            style = MaterialTheme.typography.bodyMedium,
            color = ArrowFlowTheme.colors.textMuted,
        )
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
            onClick = { onSaveProfile(nameInput, countryInput, state.avatarId) },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun InfoModal(
    title: String,
    body: String,
    closeDesc: String,
    onDismiss: () -> Unit,
) {
    GamePopup(
        title = title,
        closeContentDescription = closeDesc,
        onDismiss = onDismiss,
    ) {
        Text(
            text = body,
            style = MaterialTheme.typography.bodyLarge,
            color = ArrowFlowTheme.colors.textMuted,
        )
    }
}
