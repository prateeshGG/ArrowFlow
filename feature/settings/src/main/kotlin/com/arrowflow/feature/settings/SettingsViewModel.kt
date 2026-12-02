package com.arrowflow.feature.settings

import androidx.compose.runtime.Immutable
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.arrowflow.core.billing.BillingManager
import com.arrowflow.core.billing.RestoreOutcome
import com.arrowflow.core.common.result.AppResult
import com.arrowflow.core.data.local.settings.ColorblindMode
import com.arrowflow.core.data.local.settings.UserSettings
import com.arrowflow.core.data.local.settings.UserSettingsRepository
import com.arrowflow.core.data.repository.DailyChallengeRepository
import com.arrowflow.core.data.repository.ProfileRepository
import com.arrowflow.core.data.repository.ProgressRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import javax.inject.Inject

public enum class SettingsModal {
    NONE,
    PROFILE,
    SUPPORT,
    LICENSES,
    PRIVACY,
    TERMS,
    DELETE_CONFIRM,
}

@Immutable
public data class SettingsUiState(
    public val settings: UserSettings = UserSettings(),
    public val displayName: String = "Player",
    public val countryCode: String = "IN",
    public val avatarId: Int = 0,
    public val levelsCompleted: Int = 0,
    public val totalStars: Int = 0,
    public val bestStreak: Int = 0,
    public val modal: SettingsModal = SettingsModal.NONE,
    public val toastKey: String? = null,
)

@HiltViewModel
public class SettingsViewModel
    @Inject
    constructor(
        private val userSettingsRepository: UserSettingsRepository,
        private val profileRepository: ProfileRepository,
        private val progressRepository: ProgressRepository,
        private val dailyChallengeRepository: DailyChallengeRepository,
        private val billingManager: BillingManager,
    ) : ViewModel() {
        private val mutableState = MutableStateFlow(SettingsUiState())
        public val uiState: StateFlow<SettingsUiState> = mutableState.asStateFlow()

        init {
            observeSettings()
        }

        private fun observeSettings() {
            viewModelScope.launch {
                combine(
                    userSettingsRepository.settings,
                    profileRepository.observeProfile(),
                    progressRepository.observeProgress(),
                    dailyChallengeRepository.observeStreak(),
                ) { settings, profile, progress, streak ->
                    SettingsUiState(
                        settings = settings,
                        displayName = profile?.displayName ?: "Player",
                        countryCode = profile?.country ?: "IN",
                        avatarId = profile?.avatarId ?: 0,
                        levelsCompleted = progress.size,
                        totalStars = progress.sumOf { it.bestStars },
                        bestStreak = streak.bestStreak,
                        modal = mutableState.value.modal,
                        toastKey = mutableState.value.toastKey,
                    )
                }.collectLatest { next ->
                    mutableState.value = next
                }
            }
        }

        public fun setSound(enabled: Boolean) {
            viewModelScope.launch { userSettingsRepository.setSoundEnabled(enabled) }
        }

        public fun setHaptics(enabled: Boolean) {
            viewModelScope.launch { userSettingsRepository.setHapticsEnabled(enabled) }
        }

        public fun setReducedMotion(enabled: Boolean) {
            viewModelScope.launch { userSettingsRepository.setReducedMotion(enabled) }
        }

        public fun setAnimationSpeed(speed: Float) {
            viewModelScope.launch { userSettingsRepository.setAnimationSpeed(speed) }
        }

        public fun setColorblind(enabled: Boolean) {
            viewModelScope.launch {
                userSettingsRepository.setColorblindMode(
                    if (enabled) ColorblindMode.COLORBLIND else ColorblindMode.DEFAULT,
                )
            }
        }

        public fun setBatterySaver(enabled: Boolean) {
            viewModelScope.launch { userSettingsRepository.setBatterySaverMode(enabled) }
        }

        public fun setScreenReaderHints(enabled: Boolean) {
            viewModelScope.launch { userSettingsRepository.setScreenReaderHints(enabled) }
        }

        public fun setNotifications(enabled: Boolean) {
            viewModelScope.launch { userSettingsRepository.setNotificationsOptIn(enabled) }
        }

        public fun setLanguage(langTag: String) {
            viewModelScope.launch {
                userSettingsRepository.setLanguage(langTag)
                LocaleListCompat.forLanguageTags(langTag.ifBlank { "en" })
            }
        }

        public fun setTheme(themeId: String) {
            viewModelScope.launch {
                userSettingsRepository.setThemeId(themeId)
                progressRepository.updateEntitlements(selectedTheme = themeId)
            }
        }

        public fun openModal(modal: SettingsModal) {
            mutableState.value = mutableState.value.copy(modal = modal)
        }

        public fun restorePurchases() {
            viewModelScope.launch {
                if (billingManager.restorePurchases() is RestoreOutcome.Restored) {
                    showToast("restored")
                }
            }
        }

        public fun saveProfile(
            displayName: String,
            countryCode: String,
            avatarId: Int,
        ) {
            viewModelScope.launch {
                when (profileRepository.updateProfile(displayName, avatarId, countryCode)) {
                    is AppResult.Success -> {
                        mutableState.value = mutableState.value.copy(modal = SettingsModal.NONE)
                        showToast("saved")
                    }
                    is AppResult.Error -> showToast("invalid_name")
                }
            }
        }

        public fun confirmDeleteAccount(onDeleted: () -> Unit) {
            viewModelScope.launch {
                profileRepository.deleteAccount()
                userSettingsRepository.clearAll()
                mutableState.value = mutableState.value.copy(modal = SettingsModal.NONE)
                showToast("deleted")
                onDeleted()
            }
        }

        private fun showToast(key: String) {
            mutableState.value = mutableState.value.copy(toastKey = key)
            viewModelScope.launch {
                delay(TOAST_DURATION_MS)
                mutableState.value = mutableState.value.copy(toastKey = null)
            }
        }
    }

private const val TOAST_DURATION_MS = 2_000L
