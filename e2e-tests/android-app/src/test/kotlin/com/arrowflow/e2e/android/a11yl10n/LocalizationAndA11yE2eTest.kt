package com.arrowflow.e2e.android.a11yl10n

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.arrowflow.core.designsystem.theme.ArrowFlowTheme
import com.arrowflow.core.designsystem.theme.ArrowFlowThemeId
import com.arrowflow.core.levelgen.DifficultyBand
import com.arrowflow.feature.daily.DailyScreen
import com.arrowflow.feature.daily.DailyUiState
import com.arrowflow.feature.home.HomeScreen
import com.arrowflow.feature.home.HomeUiState
import com.arrowflow.feature.settings.SettingsScreen
import com.arrowflow.feature.settings.SettingsUiState
import com.arrowflow.feature.shop.ShopScreen
import com.arrowflow.feature.shop.ShopUiState
import com.arrowflow.feature.shop.ThemeItemUi
import com.google.common.truth.Truth.assertThat
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LocalizationAndA11yE2eTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `T1-F22-01 EN and HI string and plural key parity holds across app and all feature modules`() {
        val repoRoot = File(System.getProperty("arrowflow.repoRoot") ?: ".")
        val fixturesDir = File(System.getProperty("arrowflow.fixturesDir") ?: "e2e-tests/fixtures")
        val parityJson =
            Json { ignoreUnknownKeys = true }
                .parseToJsonElement(File(fixturesDir, "l10n/FIX-L10N-EN-HI-PARITY.json").readText())
                .jsonObject
        val requiredFiles = parityJson["requiredResourceFiles"]!!.jsonArray.map { it.jsonPrimitive.content }
        requiredFiles.forEach { rel ->
            assertThat(File(repoRoot, rel).exists()).isTrue()
        }

        val modules =
            listOf(
                "app",
                "feature/home",
                "feature/game",
                "feature/daily",
                "feature/onboarding",
                "feature/leaderboard",
                "feature/shop",
                "feature/settings",
            )
        modules.forEach { mod ->
            val enStrings = parseXmlNames(File(repoRoot, "$mod/src/main/res/values/strings.xml"), "string")
            val hiStrings = parseXmlNames(File(repoRoot, "$mod/src/main/res/values-hi/strings.xml"), "string")
            assertThat(enStrings).isNotEmpty()
            assertThat(hiStrings).containsExactlyElementsIn(enStrings)
        }

        val enPlurals = parseXmlNames(File(repoRoot, "app/src/main/res/values/plurals.xml"), "plurals")
        val hiPlurals = parseXmlNames(File(repoRoot, "app/src/main/res/values-hi/plurals.xml"), "plurals")
        assertThat(enPlurals).isNotEmpty()
        assertThat(hiPlurals).containsExactlyElementsIn(enPlurals)
    }

    @Test
    @Config(qualifiers = "hi-w412dp-h915dp")
    fun `T1-F22-02 Hindi RTL and 200 percent font scale render screens without clipping and preserve 48dp targets`() {
        var screenSlot by mutableIntStateOf(0)
        composeRule.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(
                LocalLayoutDirection provides LayoutDirection.Rtl,
                LocalDensity provides Density(base.density, fontScale = FONT_SCALE_200),
            ) {
                ArrowFlowTheme {
                    RtlScaledScreenSlot(screenSlot)
                }
            }
        }

        val playBtn = composeRule.onNodeWithText("खेलें")
        playBtn.performScrollTo()
        playBtn.assertIsDisplayed()
        playBtn.assertWidthIsAtLeast(MIN_TARGET_DP)
        playBtn.assertHeightIsAtLeast(MIN_TARGET_DP)
        composeRule.onNodeWithContentDescription("सेटिंग्स").assertWidthIsAtLeast(MIN_TARGET_DP)
        composeRule.onNodeWithContentDescription("सेटिंग्स").assertHeightIsAtLeast(MIN_TARGET_DP)

        screenSlot = 1
        composeRule.waitForIdle()
        composeRule.onNodeWithText("दैनिक चुनौती").assertIsDisplayed()
        composeRule.onNodeWithText("पुनः प्रयास").assertHeightIsAtLeast(MIN_TARGET_DP)

        screenSlot = 2
        composeRule.waitForIdle()
        composeRule.onNodeWithText("खरीदारी पुनर्स्थापित करें").performScrollTo().assertIsDisplayed()

        screenSlot = THREE
        composeRule.waitForIdle()
        composeRule.onNodeWithText("सेटिंग्स").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("वापस").assertHeightIsAtLeast(MIN_TARGET_DP)
    }

    @Composable
    private fun RtlScaledScreenSlot(screenSlot: Int) {
        when (screenSlot) {
            0 ->
                HomeScreen(
                    state =
                        HomeUiState(
                            currentLevel = 4,
                            currentBand = DifficultyBand.TUTORIAL,
                            coins = 80,
                            streakDays = 2,
                            showBanner = true,
                        ),
                    onPlayLevel = {},
                    onOpenDaily = {},
                    onOpenLeaderboard = {},
                    onOpenShop = {},
                    onOpenThemes = {},
                    onOpenSettings = {},
                    onToggleLevelMap = {},
                )
            1 ->
                DailyScreen(
                    state =
                        DailyUiState(
                            isLoading = false,
                            dateUtc = "2026-12-01",
                            parMoves = 8,
                            fromServer = false,
                        ),
                    onSelectTab = {},
                    onRetryFetch = {},
                    onStartRankedAttempt = {},
                    onPlayPractice = {},
                    onWatchAdShield = {},
                    onBuyShieldCoins = {},
                )
            2 ->
                ShopScreen(
                    state =
                        ShopUiState(
                            coins = 100,
                            themes = listOf(ThemeItemUi(ArrowFlowThemeId.CLASSIC_PAPER, 0, true, true)),
                        ),
                    onSelectTab = {},
                    onPurchaseProduct = {},
                    onRestorePurchases = {},
                    onBuyHintWithCoins = {},
                    onBuyUndoWithCoins = {},
                    onSelectTheme = {},
                    onArrowPassPreview = {},
                )
            else ->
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
                    onSelectLanguage = {},
                    onSelectTheme = {},
                    onOpenModal = {},
                    onRestorePurchases = {},
                    onSaveProfile = { _, _, _ -> },
                    onConfirmDelete = {},
                )
        }
    }

    private fun parseXmlNames(
        file: File,
        tagName: String,
    ): Set<String> {
        assertThat(file.exists()).isTrue()
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val nodes = doc.getElementsByTagName(tagName)
        val names = LinkedHashSet<String>()
        for (i in 0 until nodes.length) {
            val attr =
                nodes
                    .item(i)
                    .attributes
                    ?.getNamedItem("name")
                    ?.nodeValue
            if (!attr.isNullOrBlank()) {
                names.add(attr)
            }
        }
        return names
    }

    private companion object {
        private const val FONT_SCALE_200: Float = 2.0f
        private const val THREE: Int = 3
        private val MIN_TARGET_DP = 48.dp
    }
}
