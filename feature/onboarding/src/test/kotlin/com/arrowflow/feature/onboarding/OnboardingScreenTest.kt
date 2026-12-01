package com.arrowflow.feature.onboarding

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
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
class OnboardingScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun ageAndConsentScreenEnablesContinueAfterAgeSelection() {
        var selected: AgeBracket? = null
        var accepted = false
        var uiState by mutableStateOf(OnboardingUiState(stage = OnboardingStage.AGE_AND_CONSENT))

        composeRule.setContent {
            ArrowFlowTheme {
                OnboardingScreen(
                    state = uiState,
                    onSelectAge = {
                        selected = it
                        uiState = uiState.copy(selectedAge = it)
                    },
                    onAcceptConsent = { accepted = true },
                    onDeclineConsent = {},
                    onOpenManageConsent = {},
                    onOpenLegal = {},
                    onTapTutorialArrow = {},
                )
            }
        }

        composeRule.onNodeWithText("Before we start").assertIsDisplayed()
        composeRule.onNodeWithText("Accept and continue").performScrollTo().assertIsNotEnabled()
        composeRule.onNodeWithText("13 to 17").performScrollTo().performClick()
        composeRule
            .onNodeWithText("Accept and continue")
            .performScrollTo()
            .assertIsEnabled()
            .performClick()

        assertThat(selected).isEqualTo(AgeBracket.AGE_13_TO_17)
        assertThat(accepted).isTrue()
    }

    @Test
    fun tutorialPlayDisplaysStepProgressCoachStringsAndSkipButton() {
        var skipped = false
        var uiState by mutableStateOf(
            OnboardingUiState(
                stage = OnboardingStage.TUTORIAL_PLAY,
                tutorialLevelIndex = 1,
                tutorialTotalCount = 3,
                lives = 3,
            ),
        )

        composeRule.setContent {
            ArrowFlowTheme {
                OnboardingScreen(
                    state = uiState,
                    onSelectAge = {},
                    onAcceptConsent = {},
                    onDeclineConsent = {},
                    onOpenManageConsent = {},
                    onOpenLegal = {},
                    onTapTutorialArrow = {},
                    onSkipTutorials = { skipped = true },
                )
            }
        }

        composeRule.onNodeWithText("Tutorial 1 of 3").assertIsDisplayed()
        composeRule.onNodeWithText("Tap an arrow to slide it out!").assertIsDisplayed()
        composeRule.onNodeWithText("Skip").performClick()
        assertThat(skipped).isTrue()

        composeRule.runOnUiThread { uiState = uiState.copy(tutorialLevelIndex = 2) }
        composeRule.onNodeWithText("Tutorial 2 of 3").assertIsDisplayed()
        composeRule.onNodeWithText("Clear the blocking arrow first!").assertIsDisplayed()

        composeRule.runOnUiThread { uiState = uiState.copy(tutorialLevelIndex = 3) }
        composeRule.onNodeWithText("Tutorial 3 of 3").assertIsDisplayed()
        composeRule.onNodeWithText("Bent arrows slide out along their head direction!").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "hi")
    fun tutorialPlayRendersHindiStrings() {
        composeRule.setContent {
            ArrowFlowTheme {
                OnboardingScreen(
                    state =
                        OnboardingUiState(
                            stage = OnboardingStage.TUTORIAL_PLAY,
                            tutorialLevelIndex = 2,
                            tutorialTotalCount = 3,
                            lives = 3,
                        ),
                    onSelectAge = {},
                    onAcceptConsent = {},
                    onDeclineConsent = {},
                    onOpenManageConsent = {},
                    onOpenLegal = {},
                    onTapTutorialArrow = {},
                )
            }
        }

        composeRule.onNodeWithText("ट्यूटोरियल 2 / 3").assertIsDisplayed()
        composeRule.onNodeWithText("पहले रास्ता रोकने वाले तीर को हटाएं!").assertIsDisplayed()
        composeRule.onNodeWithText("छोड़ें").assertIsDisplayed()
    }
}
