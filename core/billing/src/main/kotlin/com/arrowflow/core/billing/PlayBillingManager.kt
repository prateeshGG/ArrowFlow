package com.arrowflow.core.billing

import android.app.Activity
import android.content.Context
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.ConsumeParams
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.arrowflow.core.analytics.AnalyticsEvent
import com.arrowflow.core.analytics.AnalyticsTracker
import com.arrowflow.core.analytics.RemoteConfigProvider
import com.arrowflow.core.common.coroutines.DispatcherProvider
import com.arrowflow.core.common.result.AppError
import com.arrowflow.core.common.result.AppResult
import com.arrowflow.core.data.local.db.SocialAndPurchaseDao
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import java.lang.ref.WeakReference
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

@Singleton
public class PlayBillingManager
    internal constructor(
        private val context: Context,
        private val entitlementProcessor: BillingEntitlementProcessor,
        private val socialAndPurchaseDao: SocialAndPurchaseDao,
        private val remoteConfigProvider: RemoteConfigProvider,
        private val analyticsTracker: AnalyticsTracker,
        private val dispatchers: DispatcherProvider,
        private val billingClientProvider: (PurchasesUpdatedListener) -> BillingClient,
    ) : BillingManager,
        PurchasesUpdatedListener {
        @Inject
        public constructor(
            @ApplicationContext context: Context,
            entitlementProcessor: BillingEntitlementProcessor,
            socialAndPurchaseDao: SocialAndPurchaseDao,
            remoteConfigProvider: RemoteConfigProvider,
            analyticsTracker: AnalyticsTracker,
            dispatchers: DispatcherProvider,
        ) : this(
            context = context,
            entitlementProcessor = entitlementProcessor,
            socialAndPurchaseDao = socialAndPurchaseDao,
            remoteConfigProvider = remoteConfigProvider,
            analyticsTracker = analyticsTracker,
            dispatchers = dispatchers,
            billingClientProvider = { listener -> defaultBillingClient(context, listener) },
        )

        private val scope = CoroutineScope(SupervisorJob() + dispatchers.io)
        private val entitlementsState = MutableStateFlow(Entitlements())
        private val productsState = MutableStateFlow(BillingCatalog.defaultFallbackOffers())
        private val productDetailsCache = ConcurrentHashMap<String, ProductDetails>()
        private val purchaseMutex = Mutex()
        private val pendingLock = Any()
        private var currentActivityRef: WeakReference<Activity>? = null
        private var pendingPurchaseDeferred: CompletableDeferred<PurchaseOutcome>? = null
        private var pendingPurchaseProductId: String? = null

        private val billingClient: BillingClient by lazy { billingClientProvider(this) }

        override val entitlements: StateFlow<Entitlements> = entitlementsState.asStateFlow()

        override val products: StateFlow<List<ProductOffer>> = productsState.asStateFlow()

        init {
            scope.launch {
                entitlementsState.value = entitlementProcessor.loadCurrentEntitlements()
            }
        }

        public fun bindActivity(activity: Activity?) {
            currentActivityRef = activity?.let { WeakReference(it) }
        }

        public suspend fun refreshProductCatalog() {
            if (!connectIfNeeded()) {
                return
            }
            val rc = remoteConfigProvider.config.value.sanitized()
            val productParams =
                BillingCatalog.V1_INAPP_PRODUCT_IDS.map { sku ->
                    QueryProductDetailsParams.Product
                        .newBuilder()
                        .setProductId(sku)
                        .setProductType(BillingClient.ProductType.INAPP)
                        .build()
                }
            val queryParams = QueryProductDetailsParams.newBuilder().setProductList(productParams).build()
            val details =
                suspendCancellableCoroutine<List<ProductDetails>> { continuation ->
                    billingClient.queryProductDetailsAsync(queryParams) { result, queryResult ->
                        if (!continuation.isActive) return@queryProductDetailsAsync
                        if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                            continuation.resume(queryResult.productDetailsList)
                        } else {
                            continuation.resume(emptyList())
                        }
                    }
                }
            if (details.isNotEmpty()) {
                val mapped =
                    details.mapNotNull { pd ->
                        productDetailsCache[pd.productId] = pd
                        toProductOffer(pd, rc.arrowPassEnabled)
                    }
                productsState.value = mapped
            }
        }

        override suspend fun purchase(productId: String): PurchaseOutcome {
            if (!purchaseMutex.tryLock()) {
                return PurchaseOutcome.Failed(
                    productId = productId,
                    error = AppError.Billing(message = "Another purchase flow is already in progress"),
                )
            }
            var deferred: CompletableDeferred<PurchaseOutcome>? = null
            return try {
                val prepared = preparePurchase(productId)
                if (prepared is AppResult.Error) {
                    PurchaseOutcome.Failed(productId = productId, error = prepared.error)
                } else {
                    val (activity, details) = (prepared as AppResult.Success).value
                    val activeDeferred = CompletableDeferred<PurchaseOutcome>()
                    deferred = activeDeferred
                    synchronized(pendingLock) {
                        pendingPurchaseProductId = productId
                        pendingPurchaseDeferred = activeDeferred
                    }

                    val flowParams =
                        BillingFlowParams
                            .newBuilder()
                            .setProductDetailsParamsList(
                                listOf(
                                    BillingFlowParams.ProductDetailsParams
                                        .newBuilder()
                                        .setProductDetails(details)
                                        .build(),
                                ),
                            ).build()
                    val launchResult =
                        withContext(dispatchers.main) {
                            billingClient.launchBillingFlow(activity, flowParams)
                        }
                    if (launchResult.responseCode != BillingClient.BillingResponseCode.OK) {
                        PurchaseOutcome.Failed(
                            productId = productId,
                            error = AppError.Billing(launchResult.responseCode, launchResult.debugMessage),
                        )
                    } else {
                        activeDeferred.await()
                    }
                }
            } finally {
                if (deferred != null) {
                    synchronized(pendingLock) {
                        if (pendingPurchaseDeferred === deferred) {
                            pendingPurchaseDeferred = null
                            pendingPurchaseProductId = null
                        }
                    }
                }
                purchaseMutex.unlock()
            }
        }

        private suspend fun preparePurchase(productId: String): AppResult<Pair<Activity, ProductDetails>> {
            val rc = remoteConfigProvider.config.value.sanitized()
            val error: AppError? =
                when {
                    !BillingCatalog.isProductActive(productId, rc) ->
                        AppError.Billing(message = "Product $productId is disabled or unavailable in v1")
                    productId == BillingCatalog.SKU_STARTER_PACK && entitlementsState.value.starterPackOwned ->
                        AppError.Validation(field = "productId", message = "Starter pack already owned")
                    currentActivityRef?.get() == null ->
                        AppError.Billing(message = "No foreground activity available to launch billing")
                    !connectIfNeeded() ->
                        AppError.Billing(message = "Unable to connect to Google Play Billing")
                    else -> null
                }
            if (error != null) {
                return AppResult.Error(error)
            }
            val activity =
                currentActivityRef?.get()
                    ?: return AppResult.Error(AppError.Billing(message = "No foreground activity available"))
            if (!productDetailsCache.containsKey(productId)) {
                refreshProductCatalog()
            }
            val details =
                productDetailsCache[productId]
                    ?: return AppResult.Error(AppError.NotFound("Product details unavailable for $productId"))
            return AppResult.Success(activity to details)
        }

        override fun onPurchasesUpdated(
            billingResult: BillingResult,
            purchases: MutableList<Purchase>?,
        ) {
            val (activeDeferred, expectedSku) =
                synchronized(pendingLock) {
                    val active = pendingPurchaseDeferred
                    val sku = pendingPurchaseProductId ?: ""
                    pendingPurchaseDeferred = null
                    pendingPurchaseProductId = null
                    active to sku
                }

            scope.launch {
                val outcome = handleBillingUpdate(billingResult, purchases, expectedSku)
                activeDeferred?.complete(outcome)
            }
        }

        override suspend fun restorePurchases(): RestoreOutcome {
            if (!connectIfNeeded()) {
                return RestoreOutcome.Failed(AppError.Billing(message = "Play Billing unavailable"))
            }
            val owned =
                when (val queryResult = queryOwnedInAppPurchases()) {
                    is AppResult.Success -> queryResult.value
                    is AppResult.Error -> return RestoreOutcome.Failed(queryResult.error)
                }
            val restoredIds = LinkedHashSet<String>()
            val revokedIds = LinkedHashSet<String>()
            val ownedTokens = owned.mapTo(HashSet()) { it.purchaseToken }

            for (purchase in owned) {
                reconcileOwnedPurchase(purchase, restoredIds, revokedIds)
            }
            revokeStaleNonConsumables(ownedTokens, revokedIds)

            val updated = entitlementProcessor.recomputeFromPurchases()
            entitlementsState.value = updated
            return RestoreOutcome.Restored(
                entitlements = updated,
                restoredProductIds = restoredIds.toList(),
                revokedProductIds = revokedIds.toList(),
            )
        }

        private suspend fun reconcileOwnedPurchase(
            purchase: Purchase,
            restoredIds: MutableSet<String>,
            revokedIds: MutableSet<String>,
        ) {
            val productId = purchase.products.firstOrNull() ?: return
            if (purchase.purchaseState != Purchase.PurchaseState.PURCHASED) return
            when (
                val verified =
                    entitlementProcessor.verifyAndApplyPurchase(
                        productId = productId,
                        purchaseToken = purchase.purchaseToken,
                        emitAnalyticsOnPurchase = false,
                    )
            ) {
                is PurchaseOutcome.Purchased -> {
                    finalizePlayPurchase(purchase, productId)
                    restoredIds.add(productId)
                }
                is PurchaseOutcome.Failed -> handlePurchaseRevocation(purchase, productId, verified, revokedIds)
                else -> Unit
            }
        }

        private suspend fun handlePurchaseRevocation(
            purchase: Purchase,
            productId: String,
            verified: PurchaseOutcome.Failed,
            revokedIds: MutableSet<String>,
        ) {
            if (!entitlementProcessor.isExplicitRevocation(verified)) return
            revokedIds.add(productId)
            val existing = socialAndPurchaseDao.getPurchaseByToken(purchase.purchaseToken)
            if (existing != null && existing.state == BillingEntitlementProcessor.STATE_PURCHASED) {
                socialAndPurchaseDao.upsertPurchase(
                    existing.copy(state = BillingEntitlementProcessor.STATE_VOIDED),
                )
            }
        }

        private suspend fun revokeStaleNonConsumables(
            ownedTokens: Set<String>,
            revokedIds: MutableSet<String>,
        ) {
            val cachedPurchased = socialAndPurchaseDao.getPurchased()
            for (cached in cachedPurchased) {
                if (!BillingCatalog.isConsumable(cached.productId) && cached.purchaseToken !in ownedTokens) {
                    socialAndPurchaseDao.upsertPurchase(cached.copy(state = BillingEntitlementProcessor.STATE_VOIDED))
                    revokedIds.add(cached.productId)
                }
            }
        }

        override suspend fun syncServerVerification() {
            val cached = socialAndPurchaseDao.getPurchased()
            for (row in cached) {
                entitlementProcessor.verifyAndApplyPurchase(
                    productId = row.productId,
                    purchaseToken = row.purchaseToken,
                    emitAnalyticsOnPurchase = false,
                )
            }
            entitlementsState.value = entitlementProcessor.loadCurrentEntitlements()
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

        private suspend fun handleBillingUpdate(
            billingResult: BillingResult,
            purchases: List<Purchase>?,
            expectedSku: String,
        ): PurchaseOutcome =
            when (billingResult.responseCode) {
                BillingClient.BillingResponseCode.OK -> {
                    val target =
                        purchases?.firstOrNull { expectedSku.isEmpty() || expectedSku in it.products }
                            ?: return PurchaseOutcome.Failed(
                                expectedSku,
                                AppError.Billing(billingResult.responseCode, "Missing purchase payload"),
                            )
                    processSinglePurchase(target)
                }
                BillingClient.BillingResponseCode.USER_CANCELED -> PurchaseOutcome.Cancelled(expectedSku)
                else ->
                    PurchaseOutcome.Failed(
                        expectedSku,
                        AppError.Billing(billingResult.responseCode, billingResult.debugMessage),
                    )
            }

        private suspend fun processSinglePurchase(purchase: Purchase): PurchaseOutcome {
            val productId =
                purchase.products.firstOrNull()
                    ?: return PurchaseOutcome.Failed("", AppError.Billing(message = "Empty product list"))
            return when (purchase.purchaseState) {
                Purchase.PurchaseState.PENDING -> {
                    entitlementProcessor.verifyAndApplyPurchase(
                        productId = productId,
                        purchaseToken = purchase.purchaseToken,
                        emitAnalyticsOnPurchase = false,
                    )
                }
                Purchase.PurchaseState.PURCHASED -> {
                    val outcome =
                        entitlementProcessor.verifyAndApplyPurchase(
                            productId = productId,
                            purchaseToken = purchase.purchaseToken,
                            emitAnalyticsOnPurchase = true,
                        )
                    if (outcome is PurchaseOutcome.Purchased) {
                        finalizePlayPurchase(purchase, productId)
                        entitlementsState.value = outcome.entitlements
                    } else {
                        entitlementsState.value = entitlementProcessor.loadCurrentEntitlements()
                    }
                    outcome
                }
                else -> PurchaseOutcome.Failed(productId, AppError.Billing(message = "Unspecified purchase state"))
            }
        }

        private suspend fun finalizePlayPurchase(
            purchase: Purchase,
            productId: String,
        ) {
            if (BillingCatalog.isConsumable(productId)) {
                val consumeParams = ConsumeParams.newBuilder().setPurchaseToken(purchase.purchaseToken).build()
                suspendCancellableCoroutine { cont ->
                    billingClient.consumeAsync(consumeParams) { _, _ ->
                        if (cont.isActive) cont.resume(Unit)
                    }
                }
            } else if (!purchase.isAcknowledged) {
                val ackParams = AcknowledgePurchaseParams.newBuilder().setPurchaseToken(purchase.purchaseToken).build()
                suspendCancellableCoroutine { cont ->
                    billingClient.acknowledgePurchase(ackParams) { _ ->
                        if (cont.isActive) cont.resume(Unit)
                    }
                }
            }
        }

        private suspend fun connectIfNeeded(): Boolean {
            if (billingClient.isReady) {
                return true
            }
            return suspendCancellableCoroutine { continuation ->
                billingClient.startConnection(
                    object : BillingClientStateListener {
                        override fun onBillingSetupFinished(result: BillingResult) {
                            if (continuation.isActive) {
                                continuation.resume(result.responseCode == BillingClient.BillingResponseCode.OK)
                            }
                        }

                        override fun onBillingServiceDisconnected() {
                            if (continuation.isActive) {
                                continuation.resume(false)
                            }
                        }
                    },
                )
            }
        }

        private suspend fun queryOwnedInAppPurchases(): AppResult<List<Purchase>> {
            val params =
                QueryPurchasesParams
                    .newBuilder()
                    .setProductType(BillingClient.ProductType.INAPP)
                    .build()
            return suspendCancellableCoroutine { continuation ->
                billingClient.queryPurchasesAsync(params) { result, purchases ->
                    if (!continuation.isActive) return@queryPurchasesAsync
                    if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                        continuation.resume(AppResult.Success(purchases))
                    } else {
                        continuation.resume(
                            AppResult.Error(AppError.Billing(result.responseCode, result.debugMessage)),
                        )
                    }
                }
            }
        }

        private fun toProductOffer(
            details: ProductDetails,
            arrowPassEnabled: Boolean,
        ): ProductOffer? {
            val type =
                when (details.productId) {
                    BillingCatalog.SKU_REMOVE_ADS -> ProductType.REMOVE_ADS
                    BillingCatalog.SKU_STARTER_PACK -> ProductType.STARTER_PACK
                    BillingCatalog.SKU_HINT_PACK_SMALL -> ProductType.HINT_PACK_SMALL
                    BillingCatalog.SKU_UNDO_PACK_SMALL -> ProductType.UNDO_PACK_SMALL
                    BillingCatalog.SKU_THEME_PACK -> ProductType.THEME_PACK
                    BillingCatalog.SKU_ARROW_PASS_V11 -> ProductType.ARROW_PASS
                    else -> return null
                }
            val oneTime = details.oneTimePurchaseOfferDetails
            return ProductOffer(
                productId = details.productId,
                type = type,
                title = details.title,
                description = details.description,
                formattedPrice = oneTime?.formattedPrice.orEmpty(),
                priceAmountMicros = oneTime?.priceAmountMicros ?: 0L,
                priceCurrencyCode = oneTime?.priceCurrencyCode.orEmpty(),
                isConsumable = BillingCatalog.isConsumable(details.productId),
                activeInV1 = type != ProductType.ARROW_PASS || arrowPassEnabled,
                isGatedSubscription = type == ProductType.ARROW_PASS,
            )
        }

        private companion object {
            private fun defaultBillingClient(
                context: Context,
                listener: PurchasesUpdatedListener,
            ): BillingClient =
                BillingClient
                    .newBuilder(context)
                    .setListener(listener)
                    .enablePendingPurchases(
                        PendingPurchasesParams.newBuilder().enableOneTimeProducts().build(),
                    ).build()
        }
    }
