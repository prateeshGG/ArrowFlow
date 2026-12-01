package com.arrowflow.core.billing

import com.arrowflow.core.analytics.AnalyticsEvent
import com.arrowflow.core.analytics.AnalyticsTracker
import com.arrowflow.core.analytics.RemoteConfigProvider
import com.arrowflow.core.common.result.AppError
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

/**
 * Stateful fake [BillingManager] exercising the real [BillingEntitlementProcessor],
 * `/v1/billing/verify` client verification, pending UPI transitions, restore, and `VOIDED` refund revocation.
 */
public class FakeBillingManager(
    private val entitlementProcessor: BillingEntitlementProcessor,
    private val remoteConfigProvider: RemoteConfigProvider,
    private val analyticsTracker: AnalyticsTracker,
    initialOffers: List<ProductOffer> = BillingCatalog.defaultFallbackOffers(),
) : BillingManager {
    private val entitlementsState = MutableStateFlow(Entitlements())
    private val productsState = MutableStateFlow(initialOffers)
    private val ownedPlayStoreTokens = LinkedHashMap<String, String>() // token -> productId

    public var nextPurchaseTokenFactory: (String) -> String = { productId ->
        "tok_${productId}_${UUID.randomUUID().toString().take(8)}"
    }
    public var simulateUserCancellation: Boolean = false

    override val entitlements: StateFlow<Entitlements> = entitlementsState.asStateFlow()

    override val products: StateFlow<List<ProductOffer>> = productsState.asStateFlow()

    public fun setLocalizedOffers(offers: List<ProductOffer>) {
        productsState.value = offers
    }

    public fun seedOwnedPlayPurchase(
        productId: String,
        purchaseToken: String,
    ) {
        ownedPlayStoreTokens[purchaseToken] = productId
    }

    public fun removeOwnedPlayPurchase(purchaseToken: String) {
        ownedPlayStoreTokens.remove(purchaseToken)
    }

    override suspend fun purchase(productId: String): PurchaseOutcome {
        val rc = remoteConfigProvider.config.value.sanitized()
        if (!BillingCatalog.isProductActive(productId, rc)) {
            return PurchaseOutcome.Failed(
                productId = productId,
                error = AppError.Billing(message = "Product $productId is disabled or gated off in v1"),
            )
        }
        if (productId == BillingCatalog.SKU_STARTER_PACK && entitlementsState.value.starterPackOwned) {
            return PurchaseOutcome.Failed(
                productId = productId,
                error = AppError.Validation(field = "productId", message = "Starter pack is one-time only"),
            )
        }
        if (simulateUserCancellation) {
            return PurchaseOutcome.Cancelled(productId)
        }

        val token = nextPurchaseTokenFactory(productId)
        val outcome =
            entitlementProcessor.verifyAndApplyPurchase(
                productId = productId,
                purchaseToken = token,
                emitAnalyticsOnPurchase = true,
            )
        if (outcome is PurchaseOutcome.Purchased && !BillingCatalog.isConsumable(productId)) {
            ownedPlayStoreTokens[token] = productId
        }
        entitlementsState.value = entitlementProcessor.loadCurrentEntitlements()
        return outcome
    }

    override suspend fun restorePurchases(): RestoreOutcome {
        val restored = mutableListOf<String>()
        val revoked = mutableListOf<String>()
        for ((token, productId) in ownedPlayStoreTokens.entries) {
            when (
                val outcome =
                    entitlementProcessor.verifyAndApplyPurchase(
                        productId = productId,
                        purchaseToken = token,
                        emitAnalyticsOnPurchase = false,
                    )
            ) {
                is PurchaseOutcome.Purchased -> restored.add(productId)
                is PurchaseOutcome.Failed ->
                    if (entitlementProcessor.isExplicitRevocation(outcome)) {
                        revoked.add(productId)
                    }
                else -> Unit
            }
        }
        val current = entitlementProcessor.loadCurrentEntitlements()
        entitlementsState.value = current
        return RestoreOutcome.Restored(
            entitlements = current,
            restoredProductIds = restored,
            revokedProductIds = revoked,
        )
    }

    override suspend fun syncServerVerification() {
        restorePurchases()
    }

    override fun canOfferStarterPack(currentMaxLevel: Int): Boolean {
        val rc = remoteConfigProvider.config.value.sanitized()
        return !rc.iapKillSwitch &&
            !entitlementsState.value.starterPackOwned &&
            currentMaxLevel >= rc.starterPackTriggerLevel
    }

    override fun trackShopViewed(source: String) {
        analyticsTracker.track(AnalyticsEvent.IapView(source = source))
    }
}
