package com.arrowflow.feature.shop

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.arrowflow.core.billing.BillingCatalog
import com.arrowflow.core.designsystem.theme.ArrowFlowTheme
import com.arrowflow.core.designsystem.theme.ArrowFlowThemeId
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ShopScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun shopDisplaysOffersAndThemesTab() {
        var selectedTab: ShopTab? = null
        composeRule.setContent {
            ArrowFlowTheme {
                ShopScreen(
                    state =
                        ShopUiState(
                            activeTab = ShopTab.STORE,
                            coins = 500,
                            offers = BillingCatalog.defaultFallbackOffers(),
                            showStarterPack = true,
                            themes =
                                listOf(
                                    ThemeItemUi(ArrowFlowThemeId.CLASSIC_PAPER, 0, unlocked = true, equipped = true),
                                ),
                        ),
                    onSelectTab = { selectedTab = it },
                    onPurchaseProduct = {},
                    onRestorePurchases = {},
                    onBuyHintWithCoins = {},
                    onBuyUndoWithCoins = {},
                    onSelectTheme = {},
                    onArrowPassPreview = {},
                )
            }
        }

        composeRule.onNodeWithText("Starter Pack").assertIsDisplayed()
        composeRule.onNodeWithText("Remove Ads").assertIsDisplayed()
        composeRule.onNodeWithText("Themes").performClick()

        assertThat(selectedTab).isEqualTo(ShopTab.THEMES)
    }
}
