package com.arrowflow.feature.shop

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.arrowflow.core.analytics.RemoteConfigProvider
import com.arrowflow.core.billing.BillingCatalog
import com.arrowflow.core.billing.BillingManager
import com.arrowflow.core.billing.EconomyRepository
import com.arrowflow.core.billing.Entitlements
import com.arrowflow.core.billing.ProductOffer
import com.arrowflow.core.billing.PurchaseOutcome
import com.arrowflow.core.billing.RestoreOutcome
import com.arrowflow.core.common.result.AppResult
import com.arrowflow.core.data.local.settings.UserSettingsRepository
import com.arrowflow.core.data.repository.ProgressRepository
import com.arrowflow.core.designsystem.theme.ArrowFlowThemeId
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import javax.inject.Inject

public enum class ShopTab {
    STORE,
    THEMES,
}

@Immutable
public data class ThemeItemUi(
    public val themeId: ArrowFlowThemeId,
    public val coinCost: Int,
    public val unlocked: Boolean,
    public val equipped: Boolean,
)

@Immutable
public data class ShopUiState(
    public val activeTab: ShopTab = ShopTab.STORE,
    public val coins: Int = 0,
    public val hints: Int = 0,
    public val undos: Int = 0,
    public val hintCoinPrice: Int = 50,
    public val undoCoinPrice: Int = 30,
    public val entitlements: Entitlements = Entitlements(),
    public val offers: List<ProductOffer> = emptyList(),
    public val showStarterPack: Boolean = false,
    public val iapKillSwitch: Boolean = false,
    public val arrowPassEnabled: Boolean = false,
    public val showArrowPassPreview: Boolean = false,
    public val themes: List<ThemeItemUi> = emptyList(),
    public val toastKey: String? = null,
)

@HiltViewModel
public class ShopViewModel
    @Inject
    constructor(
        private val billingManager: BillingManager,
        private val economyRepository: EconomyRepository,
        private val progressRepository: ProgressRepository,
        private val userSettingsRepository: UserSettingsRepository,
        private val remoteConfigProvider: RemoteConfigProvider,
    ) : ViewModel() {
        private val mutableState = MutableStateFlow(ShopUiState())
        public val uiState: StateFlow<ShopUiState> = mutableState.asStateFlow()

        private val tabFlow = MutableStateFlow(ShopTab.STORE)
        private val arrowPassDialogFlow = MutableStateFlow(false)

        init {
            billingManager.trackShopViewed("shop_tab")
            observeShop()
        }

        private fun observeShop() {
            viewModelScope.launch {
                combine(
                    economyRepository.observeEconomy(),
                    billingManager.entitlements,
                    billingManager.products,
                    progressRepository.observeInventory(),
                    userSettingsRepository.settings,
                ) { econ, ent, offers, inv, settings ->
                    ShopSnapshot(econ, ent, offers, inv.maxLevel, settings.themeId)
                }.combine(
                    combine(remoteConfigProvider.config, tabFlow, arrowPassDialogFlow) { rc, tab, pass ->
                        Triple(rc, tab, pass)
                    },
                ) { snap, extra ->
                    val (rc, tab, showPass) = extra
                    val activeTheme = ArrowFlowThemeId.fromId(snap.selectedThemeId)
                    val themeUnlockedSet = snap.entitlements.unlockedThemes + snap.economy.unlockedThemes
                    val themeBundleOwned =
                        BillingCatalog.SKU_THEME_PACK in themeUnlockedSet ||
                            "theme_pack" in themeUnlockedSet
                    val themes =
                        ArrowFlowThemeId.entries.map { id ->
                            val cost = themeCost(id)
                            val unlocked =
                                cost == 0 ||
                                    id.id in themeUnlockedSet ||
                                    (id == ArrowFlowThemeId.MIDNIGHT && snap.entitlements.starterPackOwned) ||
                                    themeBundleOwned
                            ThemeItemUi(
                                themeId = id,
                                coinCost = cost,
                                unlocked = unlocked,
                                equipped = id == activeTheme,
                            )
                        }
                    ShopUiState(
                        activeTab = tab,
                        coins = snap.economy.coins,
                        hints = snap.economy.hints,
                        undos = snap.economy.undos,
                        hintCoinPrice = snap.economy.hintCoinPrice,
                        undoCoinPrice = snap.economy.undoCoinPrice,
                        entitlements = snap.entitlements,
                        offers = snap.offers,
                        showStarterPack = billingManager.canOfferStarterPack(snap.maxLevel),
                        iapKillSwitch = rc.iapKillSwitch,
                        arrowPassEnabled = rc.arrowPassEnabled,
                        showArrowPassPreview = showPass,
                        themes = themes,
                        toastKey = mutableState.value.toastKey,
                    )
                }.collectLatest { next ->
                    mutableState.value = next
                }
            }
        }

        public fun selectTab(tab: ShopTab) {
            tabFlow.value = tab
        }

        public fun purchaseProduct(productId: String) {
            viewModelScope.launch {
                when (billingManager.purchase(productId)) {
                    is PurchaseOutcome.Purchased -> showToast("purchase_ok")
                    is PurchaseOutcome.Pending -> showToast("purchase_ok")
                    else -> Unit
                }
            }
        }

        public fun restorePurchases() {
            viewModelScope.launch {
                if (billingManager.restorePurchases() is RestoreOutcome.Restored) {
                    showToast("restore_ok")
                }
            }
        }

        public fun buyHintWithCoins() {
            viewModelScope.launch {
                when (economyRepository.buyHintWithCoins()) {
                    is AppResult.Success -> showToast("purchase_ok")
                    is AppResult.Error -> showToast("not_enough_coins")
                }
            }
        }

        public fun buyUndoWithCoins() {
            viewModelScope.launch {
                when (economyRepository.buyUndoWithCoins()) {
                    is AppResult.Success -> showToast("purchase_ok")
                    is AppResult.Error -> showToast("not_enough_coins")
                }
            }
        }

        public fun onSelectOrUnlockTheme(item: ThemeItemUi) {
            viewModelScope.launch {
                if (item.unlocked) {
                    userSettingsRepository.setThemeId(item.themeId.id)
                    progressRepository.updateEntitlements(selectedTheme = item.themeId.id)
                } else {
                    when (economyRepository.unlockThemeWithCoins(item.themeId.id, item.coinCost)) {
                        is AppResult.Success -> {
                            userSettingsRepository.setThemeId(item.themeId.id)
                            showToast("purchase_ok")
                        }
                        is AppResult.Error -> showToast("not_enough_coins")
                    }
                }
            }
        }

        public fun setArrowPassPreviewVisible(visible: Boolean) {
            arrowPassDialogFlow.value = visible
        }

        private fun showToast(key: String) {
            mutableState.value = mutableState.value.copy(toastKey = key)
            viewModelScope.launch {
                delay(TOAST_DURATION_MS)
                mutableState.value = mutableState.value.copy(toastKey = null)
            }
        }

        private fun themeCost(id: ArrowFlowThemeId): Int =
            when (id) {
                ArrowFlowThemeId.CLASSIC_PAPER -> 0
                ArrowFlowThemeId.MIDNIGHT -> COST_MIDNIGHT
                ArrowFlowThemeId.SUNSET -> COST_SUNSET
                ArrowFlowThemeId.FOREST -> COST_FOREST
                ArrowFlowThemeId.OCEAN -> COST_OCEAN
                ArrowFlowThemeId.MONO -> COST_MONO
            }
    }

private const val TOAST_DURATION_MS = 2_000L
private const val COST_MIDNIGHT = 200
private const val COST_SUNSET = 250
private const val COST_FOREST = 250
private const val COST_OCEAN = 500
private const val COST_MONO = 500

private data class ShopSnapshot(
    val economy: com.arrowflow.core.billing.EconomyState,
    val entitlements: Entitlements,
    val offers: List<ProductOffer>,
    val maxLevel: Int,
    val selectedThemeId: String,
)
