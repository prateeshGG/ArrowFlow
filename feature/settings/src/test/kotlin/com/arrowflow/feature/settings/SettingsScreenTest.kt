package com.arrowflow.feature.settings

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.arrowflow.core.designsystem.theme.ArrowFlowTheme
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SettingsScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun settingsRendersTogglesAndLanguageSwitcher() {
        var langSelected: String? = null
        composeRule.setContent {
            ArrowFlowTheme {
                SettingsScreen(
                    state = SettingsUiState(),
                    onBack = {},
                    onToggleSound = {},
                    onToggleHaptics = {},
                    onToggleReducedMotion = {},
                    onToggleColorblind = {},
                    onToggleBatterySaver = {},
                    onToggleScreenReaderHints = {},
                    onToggleNotifications = {},
                    onSelectLanguage = { langSelected = it },
                    onSelectTheme = {},
                    onOpenModal = {},
                    onRestorePurchases = {},
                    onSaveProfile = { _, _, _ -> },
                    onConfirmDelete = {},
                )
            }
        }

        composeRule.onNodeWithText("Settings").assertIsDisplayed()
        composeRule.onNodeWithText("Sound").assertIsDisplayed()
        composeRule.onNodeWithText("हिन्दी (Hindi)").performScrollTo().performClick()

        assertThat(langSelected).isEqualTo("hi")
    }
}
