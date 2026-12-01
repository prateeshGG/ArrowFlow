package com.arrowflow.core.billing

import kotlinx.coroutines.flow.StateFlow

public interface BillingManager {
    public val entitlements: StateFlow<Entitlements>

    public val products: StateFlow<List<ProductOffer>>

    public suspend fun purchase(productId: String): PurchaseOutcome

    public suspend fun restorePurchases(): RestoreOutcome

    public suspend fun syncServerVerification()

    public fun canOfferStarterPack(currentMaxLevel: Int): Boolean

    public fun trackShopViewed(source: String)
}
