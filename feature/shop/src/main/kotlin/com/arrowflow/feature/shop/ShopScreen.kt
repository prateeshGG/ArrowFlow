package com.arrowflow.feature.shop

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arrowflow.core.billing.BillingCatalog
import com.arrowflow.core.billing.ProductOffer
import com.arrowflow.core.billing.ProductType
import com.arrowflow.core.designsystem.component.ArrowBoard
import com.arrowflow.core.designsystem.component.ArrowBoardDirection
import com.arrowflow.core.designsystem.component.ArrowBoardUiModel
import com.arrowflow.core.designsystem.component.ArrowRenderCell
import com.arrowflow.core.designsystem.component.ArrowRenderModel
import com.arrowflow.core.designsystem.component.CoinPill
import com.arrowflow.core.designsystem.component.DotGridBackground
import com.arrowflow.core.designsystem.component.GameBanner
import com.arrowflow.core.designsystem.component.GameButton
import com.arrowflow.core.designsystem.component.GameCard
import com.arrowflow.core.designsystem.component.GameChip
import com.arrowflow.core.designsystem.component.GamePopup
import com.arrowflow.core.designsystem.component.GameSecondaryButton
import com.arrowflow.core.designsystem.component.GameToast
import com.arrowflow.core.designsystem.component.GameTopBar
import com.arrowflow.core.designsystem.theme.ArrowFlowTheme
import com.arrowflow.core.designsystem.theme.ArrowFlowThemeCatalog
import com.arrowflow.core.designsystem.theme.ArrowFlowThemeId
import com.arrowflow.core.designsystem.theme.GameTokens

@Composable
public fun ShopRoute(
    modifier: Modifier = Modifier,
    initialTab: ShopTab = ShopTab.STORE,
    viewModel: ShopViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(initialTab) {
        viewModel.selectTab(initialTab)
    }

    ShopScreen(
        state = state,
        onSelectTab = viewModel::selectTab,
        onPurchaseProduct = viewModel::purchaseProduct,
        onRestorePurchases = viewModel::restorePurchases,
        onBuyHintWithCoins = viewModel::buyHintWithCoins,
        onBuyUndoWithCoins = viewModel::buyUndoWithCoins,
        onSelectTheme = viewModel::onSelectOrUnlockTheme,
        onArrowPassPreview = viewModel::setArrowPassPreviewVisible,
        modifier = modifier,
    )
}

@Composable
public fun ShopScreen(
    state: ShopUiState,
    onSelectTab: (ShopTab) -> Unit,
    onPurchaseProduct: (String) -> Unit,
    onRestorePurchases: () -> Unit,
    onBuyHintWithCoins: () -> Unit,
    onBuyUndoWithCoins: () -> Unit,
    onSelectTheme: (ThemeItemUi) -> Unit,
    onArrowPassPreview: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    DotGridBackground(modifier = modifier.fillMaxSize()) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .widthIn(max = GameTokens.Sizes.contentMaxWidth)
                    .align(Alignment.TopCenter)
                    .padding(horizontal = GameTokens.Spacing.dp16),
        ) {
            GameTopBar(
                title =
                    stringResource(
                        if (state.activeTab == ShopTab.STORE) R.string.shop_title else R.string.shop_themes_title,
                    ),
                actions = {
                    CoinPill(
                        coins = state.coins,
                        contentDescription = stringResource(R.string.shop_coins_desc, state.coins),
                    )
                },
            )
            ShopTabRow(
                activeTab = state.activeTab,
                onSelectTab = onSelectTab,
            )

            if (state.iapKillSwitch) {
                GameBanner(
                    message = stringResource(R.string.shop_iap_disabled),
                    modifier = Modifier.padding(bottom = 10.dp),
                )
            }

            if (state.activeTab == ShopTab.STORE) {
                StoreContent(
                    state = state,
                    onPurchaseProduct = onPurchaseProduct,
                    onRestorePurchases = onRestorePurchases,
                    onBuyHintWithCoins = onBuyHintWithCoins,
                    onBuyUndoWithCoins = onBuyUndoWithCoins,
                    onArrowPassPreview = onArrowPassPreview,
                    modifier = Modifier.weight(1f),
                )
            } else {
                ThemesContent(
                    themes = state.themes,
                    onSelectTheme = onSelectTheme,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        state.toastKey?.let { key ->
            ShopToast(
                toastKey = key,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 24.dp),
            )
        }
    }

    if (state.showArrowPassPreview) {
        GamePopup(
            title = stringResource(R.string.shop_arrow_pass),
            closeContentDescription = stringResource(R.string.shop_close),
            onDismiss = { onArrowPassPreview(false) },
        ) {
            Text(
                text = stringResource(R.string.shop_arrow_pass_v11_note),
                style = MaterialTheme.typography.bodyLarge,
                color = ArrowFlowTheme.colors.textMuted,
            )
        }
    }
}

@Composable
private fun StoreContent(
    state: ShopUiState,
    onPurchaseProduct: (String) -> Unit,
    onRestorePurchases: () -> Unit,
    onBuyHintWithCoins: () -> Unit,
    onBuyUndoWithCoins: () -> Unit,
    onArrowPassPreview: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ArrowFlowTheme.colors
    Column(
        modifier = modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val starter = state.offers.firstOrNull { it.productId == BillingCatalog.SKU_STARTER_PACK }
        if (state.showStarterPack && starter != null) {
            StarterPackCard(
                offer = starter,
                enabled = !state.iapKillSwitch && !state.entitlements.starterPackOwned,
                owned = state.entitlements.starterPackOwned,
                onBuy = { onPurchaseProduct(starter.productId) },
            )
        }

        val removeAds = state.offers.firstOrNull { it.productId == BillingCatalog.SKU_REMOVE_ADS }
        if (removeAds != null) {
            ProductOfferCard(
                offer = removeAds,
                icon = Icons.Rounded.Block,
                owned = state.entitlements.adFree,
                enabled = !state.iapKillSwitch && !state.entitlements.adFree,
                onBuy = { onPurchaseProduct(removeAds.productId) },
            )
        }

        ArrowPassTeaserCard(onClick = { onArrowPassPreview(true) })

        Text(
            text = stringResource(R.string.shop_boosters),
            style = MaterialTheme.typography.titleLarge,
            color = colors.textPrimary,
        )
        BoosterCoinPurchaseRow(
            hintCoinPrice = state.hintCoinPrice,
            undoCoinPrice = state.undoCoinPrice,
            onBuyHintWithCoins = onBuyHintWithCoins,
            onBuyUndoWithCoins = onBuyUndoWithCoins,
        )

        state.offers
            .filter {
                it.type == ProductType.HINT_PACK_SMALL ||
                    it.type == ProductType.UNDO_PACK_SMALL ||
                    it.type == ProductType.THEME_PACK
            }.forEach { offer ->
                val icon =
                    when (offer.type) {
                        ProductType.HINT_PACK_SMALL -> Icons.Rounded.Lightbulb
                        ProductType.UNDO_PACK_SMALL -> Icons.Rounded.Undo
                        else -> Icons.Rounded.Palette
                    }
                ProductOfferCard(
                    offer = offer,
                    icon = icon,
                    owned = false,
                    enabled = !state.iapKillSwitch,
                    onBuy = { onPurchaseProduct(offer.productId) },
                )
            }

        GameSecondaryButton(
            text = stringResource(R.string.shop_restore),
            onClick = onRestorePurchases,
            leadingIcon = Icons.Rounded.Restore,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun StarterPackCard(
    offer: ProductOffer,
    enabled: Boolean,
    owned: Boolean,
    onBuy: () -> Unit,
) {
    val colors = ArrowFlowTheme.colors
    val shape = RoundedCornerShape(GameTokens.Radius.lg)
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(colors.surface, shape)
                .border(BorderStroke(2.dp, colors.danger), shape)
                .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.shop_starter_pack),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = colors.textPrimary,
            )
            GameChip(label = stringResource(R.string.shop_best_value), selected = true, onClick = {})
        }
        Text(text = offer.description, style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
        GameButton(
            text = if (owned) stringResource(R.string.shop_owned) else offer.formattedPrice,
            onClick = onBuy,
            enabled = enabled,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun ProductOfferCard(
    offer: ProductOffer,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    owned: Boolean,
    enabled: Boolean,
    onBuy: () -> Unit,
) {
    val colors = ArrowFlowTheme.colors
    GameCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(16.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.ctaPrimary,
                modifier = Modifier.size(28.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(text = offer.title, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                Text(text = offer.description, style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
            }
            GameButton(
                text = if (owned) stringResource(R.string.shop_owned) else offer.formattedPrice,
                onClick = onBuy,
                enabled = enabled,
            )
        }
    }
}

@Composable
private fun ShopTabRow(
    activeTab: ShopTab,
    onSelectTab: (ShopTab) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
    ) {
        GameChip(
            label = stringResource(R.string.shop_tab_store),
            selected = activeTab == ShopTab.STORE,
            onClick = { onSelectTab(ShopTab.STORE) },
        )
        GameChip(
            label = stringResource(R.string.shop_tab_themes),
            selected = activeTab == ShopTab.THEMES,
            onClick = { onSelectTab(ShopTab.THEMES) },
        )
    }
}

@Composable
private fun ShopToast(
    toastKey: String,
    modifier: Modifier = Modifier,
) {
    val msg =
        when (toastKey) {
            "purchase_ok" -> stringResource(R.string.shop_purchase_ok)
            "restore_ok" -> stringResource(R.string.shop_restore_ok)
            else -> stringResource(R.string.shop_not_enough_coins)
        }
    GameToast(message = msg, modifier = modifier)
}

@Composable
private fun ArrowPassTeaserCard(onClick: () -> Unit) {
    val colors = ArrowFlowTheme.colors
    GameCard(modifier = Modifier.fillMaxWidth(), onClick = onClick) {
        Row(
            modifier = Modifier.padding(16.dp).fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.shop_arrow_pass),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                )
                Text(
                    text = stringResource(R.string.shop_arrow_pass_sub),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textMuted,
                )
            }
            GameChip(label = "v1.1", selected = false, onClick = onClick)
        }
    }
}

@Composable
private fun BoosterCoinPurchaseRow(
    hintCoinPrice: Int,
    undoCoinPrice: Int,
    onBuyHintWithCoins: () -> Unit,
    onBuyUndoWithCoins: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        GameButton(
            text = stringResource(R.string.shop_hint_with_coins, hintCoinPrice),
            onClick = onBuyHintWithCoins,
            leadingIcon = Icons.Rounded.Lightbulb,
            modifier = Modifier.weight(1f),
        )
        GameButton(
            text = stringResource(R.string.shop_undo_with_coins, undoCoinPrice),
            onClick = onBuyUndoWithCoins,
            leadingIcon = Icons.Rounded.Undo,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun ThemesContent(
    themes: List<ThemeItemUi>,
    onSelectTheme: (ThemeItemUi) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ArrowFlowTheme.colors
    Column(
        modifier = modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(R.string.shop_theme_preview),
            style = MaterialTheme.typography.titleSmall,
            color = colors.textMuted,
        )
        ArrowBoard(
            board = remember { sampleThemePreviewBoard() },
            onArrowTap = {},
            modifier = Modifier.size(144.dp),
        )
        themes.chunked(2).forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                rowItems.forEach { item ->
                    ThemeGridCard(
                        item = item,
                        onSelectTheme = onSelectTheme,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun ThemeGridCard(
    item: ThemeItemUi,
    onSelectTheme: (ThemeItemUi) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ArrowFlowTheme.colors
    val swatch = ArrowFlowThemeCatalog.tokensFor(item.themeId)
    GameCard(
        modifier = modifier,
        onClick = { onSelectTheme(item) },
    ) {
        Column(
            modifier = Modifier.padding(14.dp).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier =
                    Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(swatch.boardPanel)
                        .border(2.dp, swatch.boardBorder, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center,
            ) {
                if (!item.unlocked) {
                    Icon(
                        Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = swatch.textMuted,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Text(
                text = themeLabel(item.themeId),
                style = MaterialTheme.typography.titleSmall,
                color = colors.textPrimary,
            )
            val actionLabel =
                when {
                    item.equipped -> stringResource(R.string.shop_theme_equipped)
                    item.unlocked -> stringResource(R.string.shop_theme_equip)
                    else -> stringResource(R.string.shop_theme_unlock_coins, item.coinCost)
                }
            GameChip(
                label = actionLabel,
                selected = item.equipped,
                onClick = { onSelectTheme(item) },
            )
        }
    }
}

private fun sampleThemePreviewBoard(): ArrowBoardUiModel =
    ArrowBoardUiModel(
        width = 3,
        height = 3,
        arrows =
            listOf(
                ArrowRenderModel(
                    1,
                    listOf(ArrowRenderCell(0, 0), ArrowRenderCell(1, 0)),
                    ArrowBoardDirection.RIGHT,
                    0,
                ),
                ArrowRenderModel(
                    2,
                    listOf(ArrowRenderCell(2, 1), ArrowRenderCell(2, 2)),
                    ArrowBoardDirection.DOWN,
                    1,
                ),
                ArrowRenderModel(
                    3,
                    listOf(ArrowRenderCell(1, 2), ArrowRenderCell(0, 2)),
                    ArrowBoardDirection.LEFT,
                    2,
                ),
            ),
    )

@Composable
private fun themeLabel(id: ArrowFlowThemeId): String =
    when (id) {
        ArrowFlowThemeId.CLASSIC_PAPER -> stringResource(R.string.shop_theme_classic_paper)
        ArrowFlowThemeId.MIDNIGHT -> stringResource(R.string.shop_theme_midnight)
        ArrowFlowThemeId.SUNSET -> stringResource(R.string.shop_theme_sunset)
        ArrowFlowThemeId.FOREST -> stringResource(R.string.shop_theme_forest)
        ArrowFlowThemeId.OCEAN -> stringResource(R.string.shop_theme_ocean)
        ArrowFlowThemeId.MONO -> stringResource(R.string.shop_theme_mono)
    }
