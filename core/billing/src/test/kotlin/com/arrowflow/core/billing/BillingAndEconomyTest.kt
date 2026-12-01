package com.arrowflow.core.billing

import android.app.Activity
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.ProductDetailsResponseListener
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesResponseListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryProductDetailsResult
import com.arrowflow.core.analytics.AnalyticsEvent
import com.arrowflow.core.analytics.FakeAnalyticsTracker
import com.arrowflow.core.analytics.FakeRemoteConfigProvider
import com.arrowflow.core.common.coroutines.TestDispatcherProvider
import com.arrowflow.core.common.result.AppError
import com.arrowflow.core.common.result.AppResult
import com.arrowflow.core.common.time.FakeTimeProvider
import com.arrowflow.core.data.local.db.ArrowFlowDatabase
import com.arrowflow.core.data.local.db.LocalPurchaseEntity
import com.arrowflow.core.data.remote.ArrowFlowApiClient
import com.arrowflow.core.data.remote.BillingVerifyRequestDto
import com.arrowflow.core.data.remote.BillingVerifyResponseDto
import com.arrowflow.core.data.remote.ErrorDetailDto
import com.arrowflow.core.data.remote.ErrorResponseDto
import com.arrowflow.core.data.repository.ProgressRepository
import com.arrowflow.core.data.security.FakeAuthTokenProvider
import com.arrowflow.core.data.security.FakeIntegrityTokenProvider
import com.google.common.truth.Truth.assertThat
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BillingAndEconomyTest {
    private lateinit var database: ArrowFlowDatabase
    private val timeProvider = FakeTimeProvider()
    private val dispatchers = TestDispatcherProvider()
    private val analytics = FakeAnalyticsTracker()
    private val remoteConfig = FakeRemoteConfigProvider()
    private val tokenStates = mutableMapOf<String, String>()
    private val conflictTokens = mutableSetOf<String>()
    private var simulateVerifyNetworkError = false

    private lateinit var apiClient: ArrowFlowApiClient
    private lateinit var progressRepository: ProgressRepository
    private lateinit var entitlementProcessor: BillingEntitlementProcessor
    private lateinit var billingManager: FakeBillingManager
    private lateinit var economyRepository: EconomyRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database =
            Room
                .inMemoryDatabaseBuilder(context, ArrowFlowDatabase::class.java)
                .allowMainThreadQueries()
                .build()

        val json = ArrowFlowApiClient.DEFAULT_JSON
        val httpClient =
            HttpClient(createMockEngine(json)) {
                install(ContentNegotiation) { json(json) }
            }
        apiClient =
            ArrowFlowApiClient(
                httpClient = httpClient,
                baseUrl = "https://mock.arrowflow.test",
                authTokenProvider = FakeAuthTokenProvider(),
                integrityTokenProvider = FakeIntegrityTokenProvider(),
                dispatchers = dispatchers,
                json = json,
            )
        progressRepository =
            ProgressRepository(
                database = database,
                progressDao = database.progressDao(),
                inventoryDao = database.inventoryDao(),
                inventoryDeltaDao = database.inventoryDeltaDao(),
                apiClient = apiClient,
                dispatchers = dispatchers,
                timeProvider = timeProvider,
            )
        entitlementProcessor =
            BillingEntitlementProcessor(
                database = database,
                inventoryDao = database.inventoryDao(),
                inventoryDeltaDao = database.inventoryDeltaDao(),
                socialAndPurchaseDao = database.socialAndPurchaseDao(),
                apiClient = apiClient,
                analyticsTracker = analytics,
                timeProvider = timeProvider,
            )
        billingManager = FakeBillingManager(entitlementProcessor, remoteConfig, analytics)
        economyRepository = EconomyRepository(progressRepository, remoteConfig)
    }

    private fun createMockEngine(json: Json): MockEngine =
        MockEngine { request ->
            if (simulateVerifyNetworkError) {
                throw IOException("Network unavailable")
            }
            val rawBody = (request.body as OutgoingContent.ByteArrayContent).bytes().decodeToString()
            val req = json.decodeFromString<BillingVerifyRequestDto>(rawBody)
            if (req.purchaseToken in conflictTokens) {
                respond(
                    content =
                        json.encodeToString(
                            ErrorResponseDto(
                                ErrorDetailDto(
                                    code = "PURCHASE_TOKEN_CONFLICT",
                                    message = "Token claimed by another user",
                                ),
                            ),
                        ),
                    status = HttpStatusCode.Conflict,
                    headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                )
            } else {
                val state = tokenStates[req.purchaseToken] ?: "PURCHASED"
                val entitlements =
                    if (state == "PURCHASED") {
                        when (req.productId) {
                            BillingCatalog.SKU_REMOVE_ADS -> listOf("remove_ads")
                            BillingCatalog.SKU_STARTER_PACK ->
                                listOf("remove_ads", "starter_pack", "theme:midnight_neon")
                            BillingCatalog.SKU_THEME_PACK -> listOf("theme_pack")
                            else -> listOf(req.productId)
                        }
                    } else {
                        emptyList()
                    }
                respond(
                    content =
                        json.encodeToString(
                            BillingVerifyResponseDto(
                                verified = state == "PURCHASED",
                                state = state,
                                grantedEntitlements = entitlements,
                                coinsGranted = 0,
                            ),
                        ),
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                )
            }
        }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun purchaseStarterPackAndVoidedRefundRevocationWorkEndToEnd() =
        runTest(dispatchers.testDispatcher) {
            assertThat(billingManager.canOfferStarterPack(currentMaxLevel = 9)).isFalse()
            assertThat(billingManager.canOfferStarterPack(currentMaxLevel = 10)).isTrue()

            billingManager.nextPurchaseTokenFactory = { "tok_starter_1" }
            val outcome = billingManager.purchase(BillingCatalog.SKU_STARTER_PACK)
            assertThat(outcome).isInstanceOf(PurchaseOutcome.Purchased::class.java)

            val ent = billingManager.entitlements.value
            assertThat(ent.adFree).isTrue()
            assertThat(ent.starterPackOwned).isTrue()
            assertThat(ent.unlockedThemes).contains(BillingCatalog.STARTER_PACK_THEME_ID)

            val inv = progressRepository.getOrCreateInventory()
            assertThat(inv.hints).isEqualTo(3 + 5)
            assertThat(inv.undos).isEqualTo(3 + 5)
            assertThat(database.inventoryDeltaDao().getUnsynced()).isEmpty()
            assertThat(analytics.recordedEvents()).contains(AnalyticsEvent.IapPurchase(BillingCatalog.SKU_STARTER_PACK))

            // Starter pack cannot be bought twice
            val second = billingManager.purchase(BillingCatalog.SKU_STARTER_PACK)
            assertThat(second).isInstanceOf(PurchaseOutcome.Failed::class.java)
            assertThat(billingManager.canOfferStarterPack(currentMaxLevel = 15)).isFalse()

            // Refund / VOIDED transition revokes adFree, starterPackOwned, and midnight_neon theme
            tokenStates["tok_starter_1"] = "VOIDED"
            val restore = billingManager.restorePurchases() as RestoreOutcome.Restored
            assertThat(restore.revokedProductIds).contains(BillingCatalog.SKU_STARTER_PACK)
            assertThat(billingManager.entitlements.value.adFree).isFalse()
            assertThat(billingManager.entitlements.value.starterPackOwned).isFalse()
            assertThat(billingManager.entitlements.value.unlockedThemes)
                .doesNotContain(BillingCatalog.STARTER_PACK_THEME_ID)
        }

    @Test
    fun pendingUpiPurchaseDoesNotGrantUntilSettledAndNoDoubleCredit() =
        runTest(dispatchers.testDispatcher) {
            billingManager.nextPurchaseTokenFactory = { "tok_upi_pending" }
            tokenStates["tok_upi_pending"] = "PENDING"

            val pending = billingManager.purchase(BillingCatalog.SKU_HINT_PACK_SMALL)
            val expectedPending =
                PurchaseOutcome.Pending(BillingCatalog.SKU_HINT_PACK_SMALL, "tok_upi_pending")
            assertThat(pending).isEqualTo(expectedPending)
            assertThat(progressRepository.getOrCreateInventory().hints).isEqualTo(3)

            // UPI settles to PURCHASED and is restored/verified
            tokenStates["tok_upi_pending"] = "PURCHASED"
            billingManager.seedOwnedPlayPurchase(BillingCatalog.SKU_HINT_PACK_SMALL, "tok_upi_pending")
            billingManager.restorePurchases()
            assertThat(progressRepository.getOrCreateInventory().hints).isEqualTo(8)

            // Calling restore again must NOT double-credit
            billingManager.restorePurchases()
            assertThat(progressRepository.getOrCreateInventory().hints).isEqualTo(8)
        }

    @Test
    fun purchaseTokenConflictAndV11GatingAndKillSwitchAreEnforced() =
        runTest(dispatchers.testDispatcher) {
            conflictTokens.add("tok_conflict_409")
            billingManager.nextPurchaseTokenFactory = { "tok_conflict_409" }
            val conflict = billingManager.purchase(BillingCatalog.SKU_REMOVE_ADS) as PurchaseOutcome.Failed
            assertThat(conflict.error).isInstanceOf(AppError.Billing::class.java)
            assertThat((conflict.error as AppError.Billing).responseCode).isEqualTo(409)
            assertThat(billingManager.entitlements.value.adFree).isFalse()

            // Arrow Pass gated off in v1
            val gated = billingManager.purchase(BillingCatalog.SKU_ARROW_PASS_V11)
            assertThat(gated).isInstanceOf(PurchaseOutcome.Failed::class.java)
            assertThat(BillingCatalog.isProductActive(BillingCatalog.SKU_ARROW_PASS_V11, remoteConfig.config.value))
                .isFalse()

            // Kill switch blocks purchases
            remoteConfig.updateConfig { it.copy(iapKillSwitch = true) }
            val killed = billingManager.purchase(BillingCatalog.SKU_REMOVE_ADS)
            assertThat(killed).isInstanceOf(PurchaseOutcome.Failed::class.java)

            // Localized pricing surface
            val inrOffers =
                BillingCatalog.defaultFallbackOffers().map {
                    if (it.productId == BillingCatalog.SKU_REMOVE_ADS) {
                        it.copy(formattedPrice = "₹149.00", priceCurrencyCode = "INR", priceAmountMicros = 149_000_000L)
                    } else {
                        it
                    }
                }
            billingManager.setLocalizedOffers(inrOffers)
            val removeAdsOffer =
                billingManager.products.value.first { it.productId == BillingCatalog.SKU_REMOVE_ADS }
            assertThat(removeAdsOffer.formattedPrice).isEqualTo("₹149.00")
        }

    @Test
    fun economyRepositoryEarnsSpendsCoinsAndPreventsNegativeBalance() =
        runTest(dispatchers.testDispatcher) {
            // Earn 30 coins (3 stars) + 60 coins (3 stars x2 ad) + 50 daily = 140 coins
            economyRepository.earnCoinsForLevelWin(levelIndex = 1, stars = 3, doubledByRewardedAd = false)
            economyRepository.earnCoinsForLevelWin(levelIndex = 2, stars = 3, doubledByRewardedAd = true)
            economyRepository.earnDailyBonusCoins(dateUtc = "2026-12-01")

            var inv = progressRepository.getOrCreateInventory()
            assertThat(inv.coins).isEqualTo(140)

            // Buy hint (50) and undo (30) -> 60 coins left, 4 hints, 4 undos
            assertThat(economyRepository.buyHintWithCoins()).isInstanceOf(AppResult.Success::class.java)
            assertThat(economyRepository.buyUndoWithCoins()).isInstanceOf(AppResult.Success::class.java)
            inv = progressRepository.getOrCreateInventory()
            assertThat(inv.coins).isEqualTo(60)
            assertThat(inv.hints).isEqualTo(4)
            assertThat(inv.undos).isEqualTo(4)

            // Buying streak freeze (100) fails cleanly without negative coins
            val insufficient = economyRepository.buyStreakFreezeWithCoins()
            assertThat(insufficient).isInstanceOf(AppResult.Error::class.java)
            inv = progressRepository.getOrCreateInventory()
            assertThat(inv.coins).isEqualTo(60)
            assertThat(inv.streakFreezes).isEqualTo(0)

            // Unlock cosmetic theme with 50 coins
            val themed = economyRepository.unlockThemeWithCoins("ocean_deep", coinCost = 50)
            assertThat(themed).isInstanceOf(AppResult.Success::class.java)
            inv = progressRepository.getOrCreateInventory()
            assertThat(inv.coins).isEqualTo(10)
            assertThat(ProgressRepository.decodeCsv(inv.unlockedThemesCsv)).contains("ocean_deep")
            assertThat(inv.selectedTheme).isEqualTo("ocean_deep")
            assertThat(database.inventoryDeltaDao().getUnsynced()).isNotEmpty()
        }

    @Test
    fun playBillingRestoreFailedQueryDoesNotRevokeOwnedEntitlements() =
        runTest(dispatchers.testDispatcher) {
            val context = ApplicationProvider.getApplicationContext<Context>()
            database.socialAndPurchaseDao().upsertPurchase(
                LocalPurchaseEntity(
                    purchaseToken = "tok_remove_ads_1",
                    productId = BillingCatalog.SKU_REMOVE_ADS,
                    state = BillingEntitlementProcessor.STATE_PURCHASED,
                    verifiedWithServer = true,
                ),
            )
            database.socialAndPurchaseDao().upsertPurchase(
                LocalPurchaseEntity(
                    purchaseToken = "tok_starter_1",
                    productId = BillingCatalog.SKU_STARTER_PACK,
                    state = BillingEntitlementProcessor.STATE_PURCHASED,
                    verifiedWithServer = true,
                ),
            )
            database.socialAndPurchaseDao().upsertPurchase(
                LocalPurchaseEntity(
                    purchaseToken = "tok_theme_pack_1",
                    productId = BillingCatalog.SKU_THEME_PACK,
                    state = BillingEntitlementProcessor.STATE_PURCHASED,
                    verifiedWithServer = true,
                ),
            )
            entitlementProcessor.recomputeFromPurchases()

            val mockBillingClient = mockk<BillingClient>(relaxed = true)
            val listenerSlot = slot<PurchasesResponseListener>()
            every { mockBillingClient.isReady } returns true
            every { mockBillingClient.queryPurchasesAsync(any(), capture(listenerSlot)) } answers {
                val failedResult =
                    BillingResult
                        .newBuilder()
                        .setResponseCode(BillingClient.BillingResponseCode.SERVICE_UNAVAILABLE)
                        .setDebugMessage("Play Store temporarily unavailable")
                        .build()
                listenerSlot.captured.onQueryPurchasesResponse(failedResult, emptyList())
            }

            val playManager =
                PlayBillingManager(
                    context = context,
                    entitlementProcessor = entitlementProcessor,
                    socialAndPurchaseDao = database.socialAndPurchaseDao(),
                    remoteConfigProvider = remoteConfig,
                    analyticsTracker = analytics,
                    dispatchers = dispatchers,
                    billingClientProvider = { mockBillingClient },
                )

            val outcome = playManager.restorePurchases()
            assertThat(outcome).isInstanceOf(RestoreOutcome.Failed::class.java)
            val cachedProducts = database.socialAndPurchaseDao().getPurchased().map { it.productId }
            assertThat(cachedProducts)
                .containsAtLeast(
                    BillingCatalog.SKU_REMOVE_ADS,
                    BillingCatalog.SKU_STARTER_PACK,
                    BillingCatalog.SKU_THEME_PACK,
                )
            val reloaded = entitlementProcessor.loadCurrentEntitlements()
            assertThat(reloaded.adFree).isTrue()
            assertThat(reloaded.starterPackOwned).isTrue()
            assertThat(reloaded.unlockedThemes).contains(BillingCatalog.SKU_THEME_PACK)
        }

    @Test
    fun playBillingRestoreTransientNetworkErrorDoesNotMarkProductRevoked() =
        runTest(dispatchers.testDispatcher) {
            val context = ApplicationProvider.getApplicationContext<Context>()
            database.socialAndPurchaseDao().upsertPurchase(
                LocalPurchaseEntity(
                    purchaseToken = "tok_remove_ads_net",
                    productId = BillingCatalog.SKU_REMOVE_ADS,
                    state = BillingEntitlementProcessor.STATE_PURCHASED,
                    verifiedWithServer = true,
                ),
            )
            entitlementProcessor.recomputeFromPurchases()

            val purchase = mockk<Purchase>()
            every { purchase.products } returns listOf(BillingCatalog.SKU_REMOVE_ADS)
            every { purchase.purchaseToken } returns "tok_remove_ads_net"
            every { purchase.purchaseState } returns Purchase.PurchaseState.PURCHASED
            every { purchase.isAcknowledged } returns true

            val mockBillingClient = mockk<BillingClient>(relaxed = true)
            val listenerSlot = slot<PurchasesResponseListener>()
            every { mockBillingClient.isReady } returns true
            every { mockBillingClient.queryPurchasesAsync(any(), capture(listenerSlot)) } answers {
                val okResult =
                    BillingResult
                        .newBuilder()
                        .setResponseCode(BillingClient.BillingResponseCode.OK)
                        .build()
                listenerSlot.captured.onQueryPurchasesResponse(okResult, listOf(purchase))
            }

            val playManager =
                PlayBillingManager(
                    context = context,
                    entitlementProcessor = entitlementProcessor,
                    socialAndPurchaseDao = database.socialAndPurchaseDao(),
                    remoteConfigProvider = remoteConfig,
                    analyticsTracker = analytics,
                    dispatchers = dispatchers,
                    billingClientProvider = { mockBillingClient },
                )

            simulateVerifyNetworkError = true
            val outcome = playManager.restorePurchases() as RestoreOutcome.Restored
            assertThat(outcome.revokedProductIds).isEmpty()
            assertThat(outcome.entitlements.adFree).isTrue()
        }

    @Test
    fun playBillingConcurrentPurchaseDoesNotOrphanFirstDeferred() =
        runTest(dispatchers.testDispatcher) {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val activity = mockk<Activity>(relaxed = true)
            val productDetails = mockk<ProductDetails>(relaxed = true)
            every { productDetails.productId } returns BillingCatalog.SKU_REMOVE_ADS
            every { productDetails.title } returns "Remove Ads"
            every { productDetails.description } returns "Remove ads"
            every { productDetails.oneTimePurchaseOfferDetails } returns null

            val mockBillingClient = mockk<BillingClient>(relaxed = true)
            val detailsListener = slot<ProductDetailsResponseListener>()
            every { mockBillingClient.isReady } returns true
            every {
                mockBillingClient.queryProductDetailsAsync(
                    any<QueryProductDetailsParams>(),
                    capture(detailsListener),
                )
            } answers {
                val ok = BillingResult.newBuilder().setResponseCode(BillingClient.BillingResponseCode.OK).build()
                val queryResult = mockk<QueryProductDetailsResult>()
                every { queryResult.productDetailsList } returns listOf(productDetails)
                detailsListener.captured.onProductDetailsResponse(ok, queryResult)
            }
            every { mockBillingClient.launchBillingFlow(any(), any()) } returns
                BillingResult.newBuilder().setResponseCode(BillingClient.BillingResponseCode.OK).build()

            val playManager =
                PlayBillingManager(
                    context = context,
                    entitlementProcessor = entitlementProcessor,
                    socialAndPurchaseDao = database.socialAndPurchaseDao(),
                    remoteConfigProvider = remoteConfig,
                    analyticsTracker = analytics,
                    dispatchers = dispatchers,
                    billingClientProvider = { mockBillingClient },
                )
            playManager.bindActivity(activity)
            playManager.refreshProductCatalog()

            val firstPurchase = async { playManager.purchase(BillingCatalog.SKU_REMOVE_ADS) }
            testScheduler.advanceUntilIdle()
            val concurrentSecond = playManager.purchase(BillingCatalog.SKU_REMOVE_ADS)
            assertThat(concurrentSecond).isInstanceOf(PurchaseOutcome.Failed::class.java)

            val cancelResult =
                BillingResult
                    .newBuilder()
                    .setResponseCode(BillingClient.BillingResponseCode.USER_CANCELED)
                    .build()
            playManager.onPurchasesUpdated(cancelResult, null)
            val firstOutcome = firstPurchase.await()
            assertThat(firstOutcome).isEqualTo(PurchaseOutcome.Cancelled(BillingCatalog.SKU_REMOVE_ADS))
        }

    @Test
    fun coinUnlockedMidnightNeonAndThemePackSurviveSubsequentIapRecompute() =
        runTest(dispatchers.testDispatcher) {
            economyRepository.earnDailyBonusCoins(dateUtc = "2026-12-01", amount = 150)
            val unlockNeon =
                economyRepository.unlockThemeWithCoins(
                    themeId = BillingCatalog.STARTER_PACK_THEME_ID,
                    coinCost = 50,
                )
            val unlockThemePack =
                economyRepository.unlockThemeWithCoins(
                    themeId = BillingCatalog.SKU_THEME_PACK,
                    coinCost = 50,
                )
            assertThat(unlockNeon).isInstanceOf(AppResult.Success::class.java)
            assertThat(unlockThemePack).isInstanceOf(AppResult.Success::class.java)

            billingManager.nextPurchaseTokenFactory = { "tok_hint_pack_1" }
            val hintPurchase = billingManager.purchase(BillingCatalog.SKU_HINT_PACK_SMALL)
            assertThat(hintPurchase).isInstanceOf(PurchaseOutcome.Purchased::class.java)

            val ent = billingManager.entitlements.value
            assertThat(ent.starterPackOwned).isFalse()
            assertThat(ent.unlockedThemes)
                .containsAtLeast(BillingCatalog.STARTER_PACK_THEME_ID, BillingCatalog.SKU_THEME_PACK)
            val inv = progressRepository.getOrCreateInventory()
            assertThat(ProgressRepository.decodeCsv(inv.unlockedThemesCsv))
                .containsAtLeast(BillingCatalog.STARTER_PACK_THEME_ID, BillingCatalog.SKU_THEME_PACK)
        }

    @Test
    fun fakeBillingRestoreTransientErrorDoesNotMarkProductRevoked() =
        runTest(dispatchers.testDispatcher) {
            billingManager.nextPurchaseTokenFactory = { "tok_fake_remove_ads" }
            val bought = billingManager.purchase(BillingCatalog.SKU_REMOVE_ADS)
            assertThat(bought).isInstanceOf(PurchaseOutcome.Purchased::class.java)

            simulateVerifyNetworkError = true
            val restore = billingManager.restorePurchases() as RestoreOutcome.Restored
            assertThat(restore.revokedProductIds).isEmpty()
            assertThat(restore.entitlements.adFree).isTrue()
        }

    @Test
    fun coinSpendInsufficientBalanceIsAtomicAndNegativeCostsAreRejected() =
        runTest(dispatchers.testDispatcher) {
            economyRepository.earnDailyBonusCoins(dateUtc = "2026-12-01", amount = 40)
            val deltasBefore = database.inventoryDeltaDao().getAll().size

            val failedHintBuy = economyRepository.buyHintWithCoins()
            assertThat(failedHintBuy).isInstanceOf(AppResult.Error::class.java)
            val inv = progressRepository.getOrCreateInventory()
            assertThat(inv.coins).isEqualTo(40)
            assertThat(inv.hints).isEqualTo(3)
            assertThat(database.inventoryDeltaDao().getAll()).hasSize(deltasBefore)

            var negativeFreezeCaught: IllegalArgumentException? = null
            try {
                economyRepository.buyStreakFreezeWithCoins(coinCost = -10)
            } catch (ex: IllegalArgumentException) {
                negativeFreezeCaught = ex
            }
            assertThat(negativeFreezeCaught).isNotNull()

            var negativeThemeCaught: IllegalArgumentException? = null
            try {
                economyRepository.unlockThemeWithCoins("ocean_deep", coinCost = -50)
            } catch (ex: IllegalArgumentException) {
                negativeThemeCaught = ex
            }
            assertThat(negativeThemeCaught).isNotNull()

            val after = progressRepository.getOrCreateInventory()
            assertThat(after.coins).isEqualTo(40)
            assertThat(after.streakFreezes).isEqualTo(0)
            assertThat(ProgressRepository.decodeCsv(after.unlockedThemesCsv)).doesNotContain("ocean_deep")
            assertThat(after.selectedTheme).isEqualTo(Entitlements.DEFAULT_THEME_ID)
        }
}
