package com.arrowflow.feature.shop

import androidx.compose.runtime.DisposableEffect
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arrowflow.core.billing.ArrowPassTier
import com.arrowflow.core.billing.BillingCatalog
import com.arrowflow.core.billing.ProductOffer
import com.arrowflow.core.billing.ProductType
import com.arrowflow.core.designsystem.component.ArrowBoard
import com.arrowflow.core.designsystem.component.ArrowBoardDirection
import com.arrowflow.core.designsystem.component.ArrowBoardUiModel
import com.arrowflow.core.designsystem.component.ArrowFlowIcon
import com.arrowflow.core.designsystem.component.ArrowFlowIconRes
import com.arrowflow.core.designsystem.component.ArrowRenderCell
import com.arrowflow.core.designsystem.component.ArrowRenderModel
import com.arrowflow.core.designsystem.component.CoinPill
import com.arrowflow.core.designsystem.component.GameBanner
import com.arrowflow.core.designsystem.component.GameButton
import com.arrowflow.core.designsystem.component.GameCard
import com.arrowflow.core.designsystem.component.GameChip
import com.arrowflow.core.designsystem.component.GamePopup
import com.arrowflow.core.designsystem.component.GameSecondaryButton
import com.arrowflow.core.designsystem.component.GameTextButton
import com.arrowflow.core.designsystem.component.GameToast
import com.arrowflow.core.designsystem.component.GameTopBar
import com.arrowflow.core.designsystem.component.PaperBackground
import com.arrowflow.core.designsystem.theme.ArrowFlowTheme
import com.arrowflow.core.designsystem.theme.ArrowFlowThemeCatalog
import com.arrowflow.core.designsystem.theme.ArrowFlowThemeId
import com.arrowflow.core.designsystem.theme.GameTokens

@Composable
public fun ShopRoute(
    modifier: Modifier = Modifier,
    initialTab: ShopTab = ShopTab.STORE,
    onArrowPassOpenChanged: (Boolean) -> Unit = {},
    viewModel: ShopViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(initialTab) {
        viewModel.selectTab(initialTab)
    }

    // Arrow Pass is a full page over the shop: tell the app shell so it can hide the tab bar.
    LaunchedEffect(state.showArrowPassPreview) {
        onArrowPassOpenChanged(state.showArrowPassPreview)
    }
    DisposableEffect(Unit) {
        onDispose { onArrowPassOpenChanged(false) }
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
        ArrowPassPaywallPopup(
            enabled = state.arrowPassEnabled && !state.iapKillSwitch,
            onStartTrial = {
                onArrowPassPreview(false)
                onPurchaseProduct(BillingCatalog.SKU_ARROW_PASS_V11)
            },
            onRestore = {
                onArrowPassPreview(false)
                onRestorePurchases()
            },
            onDismiss = { onArrowPassPreview(false) },
        )
    }
}

/**
 * Full Arrow Pass paywall popup behind the `arrowPassEnabled` feature flag (UI-15, matching `arrow pass.webp`).
 */
@Composable
private fun ArrowPassPaywallPopup(
    enabled: Boolean,
    onStartTrial: () -> Unit,
    onRestore: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = ArrowFlowTheme.colors
    var selectedTier by remember { mutableStateOf(ArrowPassTier.MONTHLY) }
    // Full page (matches arrow pass reference), not a small popup.
    PaperBackground(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Spacer(modifier = Modifier.size(44.dp))
                Text(
                    text = stringResource(R.string.shop_arrow_pass),
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                    color = colors.navInk,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    modifier =
                        Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(colors.surfaceRaised)
                            .clickable(
                                onClickLabel = stringResource(R.string.shop_close),
                                role = Role.Button,
                                onClick = onDismiss,
                            ),
                    contentAlignment = Alignment.Center,
                ) {
                    ArrowFlowIcon(
                        resId = ArrowFlowIconRes.Close,
                        contentDescription = null,
                        size = 22.dp,
                    )
                }
            }

            ArrowPassHero()

            Text(
                text = stringResource(R.string.arrow_pass_upgrade_heading),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = colors.navInk,
            )
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ArrowPassBenefitRow(text = stringResource(R.string.arrow_pass_benefit_no_ads))
                ArrowPassBenefitRow(text = stringResource(R.string.arrow_pass_benefit_hints))
                ArrowPassBenefitRow(text = stringResource(R.string.arrow_pass_benefit_themes))
                ArrowPassBenefitRow(text = stringResource(R.string.arrow_pass_benefit_shield))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ArrowPassPlanCard(
                    title = stringResource(R.string.arrow_pass_weekly),
                    price = "$1.99",
                    badge = null,
                    selected = selectedTier == ArrowPassTier.WEEKLY,
                    onClick = { selectedTier = ArrowPassTier.WEEKLY },
                    modifier = Modifier.weight(1f),
                )
                ArrowPassPlanCard(
                    title = stringResource(R.string.arrow_pass_monthly),
                    price = "$5.99",
                    badge = stringResource(R.string.arrow_pass_popular),
                    selected = selectedTier == ArrowPassTier.MONTHLY,
                    onClick = { selectedTier = ArrowPassTier.MONTHLY },
                    modifier = Modifier.weight(1f),
                )
                ArrowPassPlanCard(
                    title = stringResource(R.string.arrow_pass_yearly),
                    price = "$29.99",
                    badge = stringResource(R.string.arrow_pass_save),
                    selected = selectedTier == ArrowPassTier.ANNUAL,
                    onClick = { selectedTier = ArrowPassTier.ANNUAL },
                    modifier = Modifier.weight(1f),
                )
            }

            // Main button. Purchases stay off until v1.1 (arrowPassEnabled), so the
            // button is shown disabled instead of leading to a purchase that cannot complete.
            GameButton(
                text = if (enabled) {
                    stringResource(R.string.arrow_pass_start_trial)
                } else {
                    stringResource(R.string.arrow_pass_v11_cta)
                },
                onClick = onStartTrial,
                enabled = enabled,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                text = stringResource(R.string.shop_arrow_pass_v11_note),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textMuted,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.arrow_pass_cancel_note),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textMuted,
                textAlign = TextAlign.Center,
            )
            GameTextButton(
                text = stringResource(R.string.shop_restore),
                onClick = onRestore,
                color = colors.navSelected,
            )
        }
    }
}

/** Tangled arrows illustration for the Arrow Pass header (matches arrow pass reference). */
@Composable
private fun ArrowPassHero(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(width = 220.dp, height = 120.dp)) {
        val w = size.width
        val h = size.height
        val stroke = 12.dp.toPx()
        val head = 20.dp.toPx()
        drawPassArrow(Offset(w * 0.10f, h * 0.72f), Offset(w * 0.55f, h * 0.34f), Color(0xFF3C6E9F), stroke, head)
        drawPassArrow(Offset(w * 0.28f, h * 0.90f), Offset(w * 0.78f, h * 0.88f), Color(0xFFF8AE50), stroke, head)
        drawPassArrow(Offset(w * 0.92f, h * 0.22f), Offset(w * 0.46f, h * 0.26f), Color(0xFF9A62B0), stroke, head)
        drawPassArrow(Offset(w * 0.56f, h * 0.98f), Offset(w * 0.22f, h * 0.52f), Color(0xFF62B0A8), stroke, head)
        drawPassArrow(Offset(w * 0.40f, h * 0.10f), Offset(w * 0.70f, h * 0.60f), Color(0xFFFF7E67), stroke, head)
    }
}

private fun DrawScope.drawPassArrow(start: Offset, end: Offset, color: Color, stroke: Float, head: Float) {
    drawLine(color = color, start = start, end = end, strokeWidth = stroke, cap = StrokeCap.Round)
    val delta = end - start
    val length = delta.getDistance()
    if (length == 0f) return
    val u = delta / length
    val n = Offset(-u.y, u.x)
    val tip = end + u * (head * 0.5f)
    val base = end - u * (head * 0.5f)
    val path =
        Path().apply {
            moveTo(tip.x, tip.y)
            lineTo(base.x + n.x * head * 0.6f, base.y + n.y * head * 0.6f)
            lineTo(base.x - n.x * head * 0.6f, base.y - n.y * head * 0.6f)
            close()
        }
    drawPath(path, color)
}

@Composable
private fun ArrowPassBenefitRow(text: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ArrowFlowIcon(resId = ArrowFlowIconRes.CheckCircle, contentDescription = null, size = 20.dp)
        Text(text = text, style = MaterialTheme.typography.bodyMedium, color = ArrowFlowTheme.colors.navInk)
    }
}

@Composable
private fun ArrowPassPlanCard(
    title: String,
    price: String,
    badge: String?,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ArrowFlowTheme.colors
    val shape = RoundedCornerShape(GameTokens.Radius.md)
    // Badge sits on the top edge of the card as a ribbon, as in the arrow pass reference.
    Box(modifier = modifier.height(116.dp)) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(104.dp)
                    .align(Alignment.BottomCenter)
                    .clip(shape)
                    .background(if (selected) colors.primaryButtonFill.copy(alpha = 0.14f) else colors.surface, shape)
                    .border(
                        BorderStroke(if (selected) 2.5.dp else 1.5.dp, if (selected) colors.primaryButtonFill else colors.boardBorder),
                        shape,
                    ).clickable(onClick = onClick)
                    .padding(vertical = 10.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(text = title, style = MaterialTheme.typography.labelMedium, color = colors.textMuted, maxLines = 1)
            Text(
                text = price,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = colors.navInk,
                maxLines = 1,
            )
        }
        if (badge != null) {
            Text(
                text = badge,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = colors.surface,
                maxLines = 1,
                modifier =
                    Modifier
                        .align(Alignment.TopCenter)
                        .clip(RoundedCornerShape(50))
                        .background(colors.dangerCoral)
                        .padding(horizontal = 8.dp, vertical = 2.dp),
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
                iconRes = ArrowFlowIconRes.NoAds,
                owned = state.entitlements.adFree,
                enabled = !state.iapKillSwitch && !state.entitlements.adFree,
                onBuy = { onPurchaseProduct(removeAds.productId) },
            )
        }

        ArrowPassTeaserCard(
            arrowPassEnabled = state.arrowPassEnabled,
            onClick = { onArrowPassPreview(true) },
        )

        Text(
            text = stringResource(R.string.shop_boosters),
            style = MaterialTheme.typography.titleLarge,
            color = colors.navInk,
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
                val iconRes =
                    when (offer.type) {
                        ProductType.HINT_PACK_SMALL -> ArrowFlowIconRes.Hint
                        ProductType.UNDO_PACK_SMALL -> ArrowFlowIconRes.Undo
                        else -> ArrowFlowIconRes.Palette
                    }
                ProductOfferCard(
                    offer = offer,
                    iconRes = iconRes,
                    owned = false,
                    enabled = !state.iapKillSwitch,
                    onBuy = { onPurchaseProduct(offer.productId) },
                )
            }

        GameSecondaryButton(
            text = stringResource(R.string.shop_restore),
            onClick = onRestorePurchases,
            leadingIconRes = ArrowFlowIconRes.Retry,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(64.dp))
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
                .border(BorderStroke(2.dp, colors.dangerCoral), shape)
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
                color = colors.navInk,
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
    iconRes: Int,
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
            ArrowFlowIcon(
                resId = iconRes,
                contentDescription = null,
                size = 32.dp,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(text = offer.title, style = MaterialTheme.typography.titleMedium, color = colors.navInk)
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
private fun ArrowPassTeaserCard(
    arrowPassEnabled: Boolean,
    onClick: () -> Unit,
) {
    val colors = ArrowFlowTheme.colors
    GameCard(modifier = Modifier.fillMaxWidth(), onClick = onClick) {
        Row(
            modifier = Modifier.padding(16.dp).fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ArrowFlowIcon(resId = ArrowFlowIconRes.Crown, contentDescription = null, size = 30.dp)
                Column {
                    Text(
                        text = stringResource(R.string.shop_arrow_pass),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = colors.navInk,
                    )
                    Text(
                        text = stringResource(R.string.shop_arrow_pass_sub),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textMuted,
                    )
                }
            }
            GameChip(
                label = if (arrowPassEnabled) stringResource(R.string.arrow_pass_try_free) else "v1.1",
                selected = arrowPassEnabled,
                onClick = onClick,
            )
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
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        BoosterCoinCard(
            title = stringResource(R.string.shop_hint_with_coins, hintCoinPrice).substringBefore(" ("),
            coinPrice = hintCoinPrice,
            iconRes = ArrowFlowIconRes.Hint,
            onClick = onBuyHintWithCoins,
            modifier = Modifier.weight(1f),
        )
        BoosterCoinCard(
            title = stringResource(R.string.shop_undo_with_coins, undoCoinPrice).substringBefore(" ("),
            coinPrice = undoCoinPrice,
            iconRes = ArrowFlowIconRes.Undo,
            onClick = onBuyUndoWithCoins,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun BoosterCoinCard(
    title: String,
    coinPrice: Int,
    iconRes: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ArrowFlowTheme.colors
    val pillShape = RoundedCornerShape(GameTokens.Radius.pill)
    GameCard(
        modifier = modifier,
        onClick = onClick,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ArrowFlowIcon(
                resId = iconRes,
                contentDescription = null,
                size = 36.dp,
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = colors.navInk,
                maxLines = 1,
                textAlign = TextAlign.Center,
            )
            Row(
                modifier =
                    Modifier
                        .clip(pillShape)
                        .background(colors.primaryButtonFill, pillShape)
                        .border(BorderStroke(2.dp, colors.primaryButtonLip), pillShape)
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ArrowFlowIcon(
                    resId = ArrowFlowIconRes.Coin,
                    contentDescription = null,
                    size = 18.dp,
                )
                Text(
                    text = coinPrice.toString(),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = colors.onPrimaryButton,
                    maxLines = 1,
                )
            }
        }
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
            Box(contentAlignment = Alignment.Center) {
                ArrowFlowTheme(themeId = item.themeId.id) {
                    ArrowBoard(
                        board = remember { sampleThemePreviewBoard() },
                        onArrowTap = { onSelectTheme(item) },
                        modifier = Modifier.size(88.dp),
                    )
                }
                if (!item.unlocked) {
                    Box(
                        modifier =
                            Modifier
                                .align(Alignment.TopEnd)
                                .padding(4.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.surface.copy(alpha = 0.9f))
                                .padding(3.dp),
                    ) {
                        ArrowFlowIcon(
                            resId = ArrowFlowIconRes.Lock,
                            contentDescription = null,
                            size = 16.dp,
                        )
                    }
                }
            }
            Text(
                text = themeLabel(item.themeId),
                style = MaterialTheme.typography.titleSmall,
                color = colors.navInk,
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
