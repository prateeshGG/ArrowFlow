package com.arrowflow.core.billing

import com.arrowflow.core.analytics.RemoteConfigValues
import com.arrowflow.core.common.result.AppError

public enum class ProductType {
    REMOVE_ADS,
    STARTER_PACK,
    HINT_PACK_SMALL,
    UNDO_PACK_SMALL,
    THEME_PACK,
    ARROW_PASS,
}

public enum class ArrowPassTier {
    WEEKLY,
    MONTHLY,
    ANNUAL,
}

public data class ProductOffer(
    public val productId: String,
    public val type: ProductType,
    public val title: String,
    public val description: String,
    public val formattedPrice: String,
    public val priceAmountMicros: Long,
    public val priceCurrencyCode: String,
    public val isConsumable: Boolean,
    public val activeInV1: Boolean = true,
    public val isGatedSubscription: Boolean = false,
)

public data class Entitlements(
    public val adFree: Boolean = false,
    public val starterPackOwned: Boolean = false,
    public val unlockedThemes: Set<String> = setOf(DEFAULT_THEME_ID),
    public val arrowPassActive: Boolean = false,
) {
    public companion object {
        public const val DEFAULT_THEME_ID: String = "default"
    }
}

public sealed interface PurchaseOutcome {
    public data class Purchased(
        public val productId: String,
        public val purchaseToken: String,
        public val entitlements: Entitlements,
    ) : PurchaseOutcome

    public data class Pending(
        public val productId: String,
        public val purchaseToken: String,
    ) : PurchaseOutcome

    public data class Cancelled(
        public val productId: String,
    ) : PurchaseOutcome

    public data class Failed(
        public val productId: String,
        public val error: AppError,
    ) : PurchaseOutcome
}

public sealed interface RestoreOutcome {
    public data class Restored(
        public val entitlements: Entitlements,
        public val restoredProductIds: List<String>,
        public val revokedProductIds: List<String>,
    ) : RestoreOutcome

    public data class Failed(
        public val error: AppError,
    ) : RestoreOutcome
}

public object BillingCatalog {
    public const val SKU_REMOVE_ADS: String = "remove_ads"
    public const val SKU_STARTER_PACK: String = "starter_pack"
    public const val SKU_HINT_PACK_SMALL: String = "hint_pack_small"
    public const val SKU_UNDO_PACK_SMALL: String = "undo_pack_small"
    public const val SKU_THEME_PACK: String = "theme_pack"
    public const val SKU_ARROW_PASS_V11: String = "arrow_pass_v1_1_gated"

    public const val STARTER_PACK_THEME_ID: String = "midnight_neon"
    public const val STARTER_PACK_GRANTS_HINTS: Int = 5
    public const val STARTER_PACK_GRANTS_UNDOS: Int = 5
    public const val CONSUMABLE_PACK_GRANTS_COUNT: Int = 5

    public val V1_INAPP_PRODUCT_IDS: Set<String> =
        setOf(
            SKU_REMOVE_ADS,
            SKU_STARTER_PACK,
            SKU_HINT_PACK_SMALL,
            SKU_UNDO_PACK_SMALL,
            SKU_THEME_PACK,
        )

    public val CONSUMABLE_PRODUCT_IDS: Set<String> =
        setOf(
            SKU_HINT_PACK_SMALL,
            SKU_UNDO_PACK_SMALL,
        )

    public fun isConsumable(productId: String): Boolean = productId in CONSUMABLE_PRODUCT_IDS

    public fun isProductActive(
        productId: String,
        rc: RemoteConfigValues,
    ): Boolean {
        val sanitized = rc.sanitized()
        if (sanitized.iapKillSwitch) {
            return false
        }
        return when (productId) {
            in V1_INAPP_PRODUCT_IDS -> true
            SKU_ARROW_PASS_V11 -> sanitized.arrowPassEnabled
            else -> false
        }
    }

    public fun defaultFallbackOffers(includeGatedV11: Boolean = false): List<ProductOffer> =
        buildList {
            add(
                ProductOffer(
                    productId = SKU_REMOVE_ADS,
                    type = ProductType.REMOVE_ADS,
                    title = "Remove Ads",
                    description = "Removes interstitial and banner ads permanently.",
                    formattedPrice = "USD 2.99",
                    priceAmountMicros = 2_990_000L,
                    priceCurrencyCode = "USD",
                    isConsumable = false,
                ),
            )
            add(
                ProductOffer(
                    productId = SKU_STARTER_PACK,
                    type = ProductType.STARTER_PACK,
                    title = "Starter Pack",
                    description = "Remove Ads + 5 Hints + 5 Undos + Midnight Neon Theme.",
                    formattedPrice = "USD 1.99",
                    priceAmountMicros = 1_990_000L,
                    priceCurrencyCode = "USD",
                    isConsumable = false,
                ),
            )
            add(
                ProductOffer(
                    productId = SKU_HINT_PACK_SMALL,
                    type = ProductType.HINT_PACK_SMALL,
                    title = "5 Hints",
                    description = "Adds 5 Hints to your inventory.",
                    formattedPrice = "USD 0.99",
                    priceAmountMicros = 990_000L,
                    priceCurrencyCode = "USD",
                    isConsumable = true,
                ),
            )
            add(
                ProductOffer(
                    productId = SKU_UNDO_PACK_SMALL,
                    type = ProductType.UNDO_PACK_SMALL,
                    title = "5 Undos",
                    description = "Adds 5 Undos to your inventory.",
                    formattedPrice = "USD 0.99",
                    priceAmountMicros = 990_000L,
                    priceCurrencyCode = "USD",
                    isConsumable = true,
                ),
            )
            add(
                ProductOffer(
                    productId = SKU_THEME_PACK,
                    type = ProductType.THEME_PACK,
                    title = "Theme Pack",
                    description = "Cosmetic board theme bundle.",
                    formattedPrice = "USD 1.49",
                    priceAmountMicros = 1_490_000L,
                    priceCurrencyCode = "USD",
                    isConsumable = false,
                ),
            )
            if (includeGatedV11) {
                add(
                    ProductOffer(
                        productId = SKU_ARROW_PASS_V11,
                        type = ProductType.ARROW_PASS,
                        title = "Arrow Pass",
                        description = "Deferred v1.1 subscription.",
                        formattedPrice = "USD 4.99",
                        priceAmountMicros = 4_990_000L,
                        priceCurrencyCode = "USD",
                        isConsumable = false,
                        activeInV1 = false,
                        isGatedSubscription = true,
                    ),
                )
            }
        }
}
