package com.arrowflow.core.billing

import androidx.room.withTransaction
import com.arrowflow.core.analytics.AnalyticsEvent
import com.arrowflow.core.analytics.AnalyticsTracker
import com.arrowflow.core.common.result.AppError
import com.arrowflow.core.common.result.AppResult
import com.arrowflow.core.common.time.TimeProvider
import com.arrowflow.core.data.local.db.ArrowFlowDatabase
import com.arrowflow.core.data.local.db.InventoryDao
import com.arrowflow.core.data.local.db.InventoryDeltaDao
import com.arrowflow.core.data.local.db.InventoryEntity
import com.arrowflow.core.data.local.db.LocalPurchaseEntity
import com.arrowflow.core.data.local.db.SocialAndPurchaseDao
import com.arrowflow.core.data.remote.ArrowFlowApiClient
import com.arrowflow.core.data.remote.BillingVerifyRequestDto
import com.arrowflow.core.data.remote.BillingVerifyResponseDto
import com.arrowflow.core.data.repository.ProgressRepository
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Shared transactional verification and entitlement recomputation engine used by both
 * [PlayBillingManager] and [FakeBillingManager].
 */
@Singleton
public class BillingEntitlementProcessor
    @Inject
    constructor(
        private val database: ArrowFlowDatabase,
        private val inventoryDao: InventoryDao,
        private val inventoryDeltaDao: InventoryDeltaDao,
        private val socialAndPurchaseDao: SocialAndPurchaseDao,
        private val apiClient: ArrowFlowApiClient,
        private val analyticsTracker: AnalyticsTracker,
        private val timeProvider: TimeProvider,
    ) {
        public suspend fun loadCurrentEntitlements(): Entitlements {
            val inventory = inventoryDao.getInventory()
            val purchasedProducts = socialAndPurchaseDao.getPurchased().mapTo(HashSet()) { it.productId }
            return computeEntitlements(inventory, purchasedProducts)
        }

        public suspend fun verifyAndApplyPurchase(
            productId: String,
            purchaseToken: String,
            emitAnalyticsOnPurchase: Boolean,
        ): PurchaseOutcome {
            val verifyResult =
                apiClient.verifyBilling(
                    BillingVerifyRequestDto(
                        productId = productId,
                        purchaseToken = purchaseToken,
                    ),
                )
            return when (verifyResult) {
                is AppResult.Error -> PurchaseOutcome.Failed(productId, verifyResult.error)
                is AppResult.Success ->
                    applyVerifiedResponse(
                        productId = productId,
                        purchaseToken = purchaseToken,
                        response = verifyResult.value,
                        emitAnalyticsOnPurchase = emitAnalyticsOnPurchase,
                    )
            }
        }

        private suspend fun applyVerifiedResponse(
            productId: String,
            purchaseToken: String,
            response: BillingVerifyResponseDto,
            emitAnalyticsOnPurchase: Boolean,
        ): PurchaseOutcome {
            val now = timeProvider.nowEpochMs()
            val state = response.state.uppercase()
            var updatedEntitlements = Entitlements()
            var isNewlyPurchased = false

            database.withTransaction {
                val existing = socialAndPurchaseDao.getPurchaseByToken(purchaseToken)
                val wasAlreadyPurchased = existing?.state == STATE_PURCHASED
                socialAndPurchaseDao.upsertPurchase(
                    LocalPurchaseEntity(
                        purchaseToken = purchaseToken,
                        productId = productId,
                        state = state,
                        verifiedWithServer = response.verified || state == STATE_VOIDED,
                        updatedAtMs = now,
                    ),
                )
                if (state == STATE_PURCHASED && !wasAlreadyPurchased) {
                    isNewlyPurchased = true
                    creditConsumablesLocallyOnce(productId, response.coinsGranted, now)
                }
                updatedEntitlements = recomputeAndPersistEntitlementsLocked(now)
            }

            if (isNewlyPurchased && emitAnalyticsOnPurchase) {
                analyticsTracker.track(AnalyticsEvent.IapPurchase(productId = productId))
            }

            return when (state) {
                STATE_PURCHASED -> PurchaseOutcome.Purchased(productId, purchaseToken, updatedEntitlements)
                STATE_PENDING -> PurchaseOutcome.Pending(productId, purchaseToken)
                else ->
                    PurchaseOutcome.Failed(
                        productId = productId,
                        error =
                            com.arrowflow.core.common.result.AppError.Billing(
                                message = "Purchase state is $state",
                            ),
                    )
            }
        }

        public suspend fun recomputeFromPurchases(): Entitlements =
            database.withTransaction {
                recomputeAndPersistEntitlementsLocked(timeProvider.nowEpochMs())
            }

        private suspend fun creditConsumablesLocallyOnce(
            productId: String,
            coinsGranted: Int,
            nowMs: Long,
        ) {
            val addHints =
                when (productId) {
                    BillingCatalog.SKU_STARTER_PACK -> BillingCatalog.STARTER_PACK_GRANTS_HINTS
                    BillingCatalog.SKU_HINT_PACK_SMALL -> BillingCatalog.CONSUMABLE_PACK_GRANTS_COUNT
                    else -> 0
                }
            val addUndos =
                when (productId) {
                    BillingCatalog.SKU_STARTER_PACK -> BillingCatalog.STARTER_PACK_GRANTS_UNDOS
                    BillingCatalog.SKU_UNDO_PACK_SMALL -> BillingCatalog.CONSUMABLE_PACK_GRANTS_COUNT
                    else -> 0
                }
            if (addHints > 0 || addUndos > 0 || coinsGranted > 0) {
                val current = inventoryDao.getInventory() ?: InventoryEntity(updatedAtMs = nowMs)
                inventoryDao.upsert(
                    current.copy(
                        coins = current.coins + coinsGranted.coerceAtLeast(0),
                        hints = current.hints + addHints,
                        undos = current.undos + addUndos,
                        updatedAtMs = nowMs,
                    ),
                )
            }
        }

        public fun isExplicitRevocation(failure: PurchaseOutcome.Failed): Boolean =
            when (val error = failure.error) {
                is AppError.IntegrityFailed -> true
                is AppError.Billing ->
                    error.message.contains(STATE_VOIDED) ||
                        error.message.contains(CODE_BILLING_VERIFICATION_FAILED) ||
                        error.message.contains(CODE_PURCHASE_TOKEN_CONFLICT) ||
                        error.responseCode == HTTP_FORBIDDEN ||
                        error.responseCode == HTTP_CONFLICT
                else -> false
            }

        private suspend fun recomputeAndPersistEntitlementsLocked(nowMs: Long): Entitlements {
            val activeProducts = socialAndPurchaseDao.getPurchased().mapTo(HashSet()) { it.productId }
            val hasStarter = BillingCatalog.SKU_STARTER_PACK in activeProducts
            val hasRemoveAds = hasStarter || (BillingCatalog.SKU_REMOVE_ADS in activeProducts)
            val hasThemePack = BillingCatalog.SKU_THEME_PACK in activeProducts

            val coinUnlockedThemes =
                inventoryDeltaDao
                    .getByItemType(ProgressRepository.ITEM_THEME_UNLOCK)
                    .asSequence()
                    .filter { it.amount > 0 }
                    .map { it.reason.removePrefix("theme:").trim() }
                    .filter { it.isNotEmpty() }
                    .toSet()

            val current = inventoryDao.getInventory() ?: InventoryEntity(updatedAtMs = nowMs)
            val themes = ProgressRepository.decodeCsv(current.unlockedThemesCsv).toMutableSet()
            themes.add(Entitlements.DEFAULT_THEME_ID)
            themes.addAll(coinUnlockedThemes)
            if (hasStarter) {
                themes.add(BillingCatalog.STARTER_PACK_THEME_ID)
            } else if (BillingCatalog.STARTER_PACK_THEME_ID !in coinUnlockedThemes) {
                themes.remove(BillingCatalog.STARTER_PACK_THEME_ID)
            }
            if (hasThemePack) {
                themes.add(BillingCatalog.SKU_THEME_PACK)
            } else if (BillingCatalog.SKU_THEME_PACK !in coinUnlockedThemes) {
                themes.remove(BillingCatalog.SKU_THEME_PACK)
            }

            val selectedTheme =
                if (current.selectedTheme in themes) {
                    current.selectedTheme
                } else {
                    Entitlements.DEFAULT_THEME_ID
                }

            inventoryDao.upsert(
                current.copy(
                    removeAds = hasRemoveAds,
                    starterPackOwned = hasStarter,
                    unlockedThemesCsv = ProgressRepository.encodeCsv(themes),
                    selectedTheme = selectedTheme,
                    updatedAtMs = nowMs,
                ),
            )
            return Entitlements(
                adFree = hasRemoveAds,
                starterPackOwned = hasStarter,
                unlockedThemes = themes.toSet(),
                arrowPassActive = false,
            )
        }

        private fun computeEntitlements(
            inventory: InventoryEntity?,
            activeProducts: Set<String>,
        ): Entitlements {
            val themes =
                ProgressRepository
                    .decodeCsv(inventory?.unlockedThemesCsv ?: Entitlements.DEFAULT_THEME_ID)
                    .ifEmpty { setOf(Entitlements.DEFAULT_THEME_ID) }
            val adFree =
                (inventory?.removeAds == true) ||
                    (BillingCatalog.SKU_REMOVE_ADS in activeProducts) ||
                    (BillingCatalog.SKU_STARTER_PACK in activeProducts)
            val starterOwned =
                (inventory?.starterPackOwned == true) ||
                    (BillingCatalog.SKU_STARTER_PACK in activeProducts)
            return Entitlements(
                adFree = adFree,
                starterPackOwned = starterOwned,
                unlockedThemes = themes,
                arrowPassActive = false,
            )
        }

        public companion object {
            public const val STATE_PURCHASED: String = "PURCHASED"
            public const val STATE_PENDING: String = "PENDING"
            public const val STATE_VOIDED: String = "VOIDED"
            private const val CODE_BILLING_VERIFICATION_FAILED: String = "BILLING_VERIFICATION_FAILED"
            private const val CODE_PURCHASE_TOKEN_CONFLICT: String = "PURCHASE_TOKEN_CONFLICT"
            private const val HTTP_FORBIDDEN: Int = 403
            private const val HTTP_CONFLICT: Int = 409
        }
    }
