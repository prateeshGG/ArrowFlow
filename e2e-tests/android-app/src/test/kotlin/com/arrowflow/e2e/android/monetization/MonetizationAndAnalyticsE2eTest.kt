package com.arrowflow.e2e.android.monetization

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.arrowflow.core.ads.AdOutcome
import com.arrowflow.core.ads.BannerSurface
import com.arrowflow.core.ads.ConsentStatus
import com.arrowflow.core.ads.FakeAdsManager
import com.arrowflow.core.ads.InterstitialContext
import com.arrowflow.core.ads.InterstitialPolicy
import com.arrowflow.core.ads.LevelOutcome
import com.arrowflow.core.ads.RewardedOutcome
import com.arrowflow.core.ads.RewardedPlacement
import com.arrowflow.core.analytics.AnalyticsEvent
import com.arrowflow.core.analytics.FakeAnalyticsTracker
import com.arrowflow.core.analytics.FakeRemoteConfigProvider
import com.arrowflow.core.analytics.RemoteConfigValues
import com.arrowflow.core.billing.BillingCatalog
import com.arrowflow.core.billing.BillingEntitlementProcessor
import com.arrowflow.core.billing.EconomyRepository
import com.arrowflow.core.billing.FakeBillingManager
import com.arrowflow.core.billing.PurchaseOutcome
import com.arrowflow.core.billing.RestoreOutcome
import com.arrowflow.core.common.coroutines.TestDispatcherProvider
import com.arrowflow.core.common.result.AppResult
import com.arrowflow.core.common.time.FakeTimeProvider
import com.arrowflow.core.data.local.db.ArrowFlowDatabase
import com.arrowflow.core.data.remote.ArrowFlowApiClient
import com.arrowflow.core.data.remote.BillingVerifyRequestDto
import com.arrowflow.core.data.remote.BillingVerifyResponseDto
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
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MonetizationAndAnalyticsE2eTest {
    private lateinit var context: Context
    private lateinit var database: ArrowFlowDatabase
    private lateinit var progressRepo: ProgressRepository
    private lateinit var economyRepo: EconomyRepository
    private lateinit var billingManager: FakeBillingManager
    private lateinit var adsManager: FakeAdsManager

    private val timeProvider = FakeTimeProvider(initialElapsedMs = INITIAL_ELAPSED_MS)
    private val dispatchers = TestDispatcherProvider()
    private val remoteConfig = FakeRemoteConfigProvider()
    private val analyticsTracker = FakeAnalyticsTracker()
    private val json = ArrowFlowApiClient.DEFAULT_JSON
    private val jsonHeaders = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())

    private val voidedTokens = mutableSetOf<String>()

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        database =
            Room
                .inMemoryDatabaseBuilder(context, ArrowFlowDatabase::class.java)
                .allowMainThreadQueries()
                .build()
        val mockEngine =
            MockEngine { request ->
                if (request.url.encodedPath == "/v1/billing/verify") {
                    val text = (request.body as TextContent).text
                    val dto = json.decodeFromString<BillingVerifyRequestDto>(text)
                    val state = if (dto.purchaseToken in voidedTokens) "VOIDED" else "PURCHASED"
                    val verified = state == "PURCHASED"
                    val grants = if (verified) listOf(dto.productId) else emptyList()
                    respond(
                        content =
                            json.encodeToString(
                                BillingVerifyResponseDto(
                                    verified = verified,
                                    state = state,
                                    grantedEntitlements = grants,
                                    coinsGranted = 0,
                                ),
                            ),
                        status = HttpStatusCode.OK,
                        headers = jsonHeaders,
                    )
                } else {
                    respond("{}", HttpStatusCode.NotFound, jsonHeaders)
                }
            }
        val httpClient = HttpClient(mockEngine) { install(ContentNegotiation) { json(json) } }
        val apiClient =
            ArrowFlowApiClient(
                httpClient = httpClient,
                baseUrl = "https://mock.arrowflow.local",
                authTokenProvider = FakeAuthTokenProvider(),
                integrityTokenProvider = FakeIntegrityTokenProvider(),
                dispatchers = dispatchers,
                json = json,
            )
        progressRepo =
            ProgressRepository(
                database = database,
                progressDao = database.progressDao(),
                inventoryDao = database.inventoryDao(),
                inventoryDeltaDao = database.inventoryDeltaDao(),
                apiClient = apiClient,
                dispatchers = dispatchers,
                timeProvider = timeProvider,
            )
        economyRepo = EconomyRepository(progressRepo, remoteConfig)
        val processor =
            BillingEntitlementProcessor(
                database = database,
                inventoryDao = database.inventoryDao(),
                inventoryDeltaDao = database.inventoryDeltaDao(),
                socialAndPurchaseDao = database.socialAndPurchaseDao(),
                apiClient = apiClient,
                analyticsTracker = analyticsTracker,
                timeProvider = timeProvider,
            )
        billingManager = FakeBillingManager(processor, remoteConfig, analyticsTracker)
        adsManager = FakeAdsManager(InterstitialPolicy(timeProvider, remoteConfig), remoteConfig, analyticsTracker)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `T1-F19-01 interstitial policy enforces all 5 rules plus reboot recovery and banner gating`() =
        runTest(dispatchers.testDispatcher) {
            val baseCtx =
                InterstitialContext(
                    completedLevel = LEVEL_6,
                    lastOutcome = LevelOutcome.WIN,
                    isFirstSession = false,
                    isPayer = false,
                    isDailyOrTutorial = false,
                    levelsSinceLastInterstitial = THREE,
                    lastInterstitialElapsedMs = null,
                )

            assertThat(adsManager.showInterstitial(baseCtx.copy(completedLevel = LEVEL_5)))
                .isEqualTo(AdOutcome.Skipped("before_start_level"))
            assertThat(adsManager.showInterstitial(baseCtx.copy(isFirstSession = true)))
                .isEqualTo(AdOutcome.Skipped("first_session"))
            assertThat(adsManager.showInterstitial(baseCtx.copy(lastOutcome = LevelOutcome.LOSS)))
                .isEqualTo(AdOutcome.Skipped("not_a_win"))
            assertThat(adsManager.showInterstitial(baseCtx.copy(levelsSinceLastInterstitial = 2)))
                .isEqualTo(AdOutcome.Skipped("cadence_not_reached"))
            assertThat(adsManager.showInterstitial(baseCtx.copy(isPayer = true)))
                .isEqualTo(AdOutcome.Skipped("payer_ad_free"))

            val shown = adsManager.showInterstitial(baseCtx)
            assertThat(shown).isEqualTo(AdOutcome.Shown)
            val shownAt = timeProvider.elapsedRealtimeMs()

            // 60s < 90s min gap -> skipped
            timeProvider.advanceBy(GAP_60S_MS)
            assertThat(adsManager.showInterstitial(baseCtx.copy(lastInterstitialElapsedMs = shownAt)))
                .isEqualTo(AdOutcome.Skipped("min_gap_not_elapsed"))

            // +30s (total 90s) -> allowed
            timeProvider.advanceBy(GAP_30S_MS)
            assertThat(adsManager.showInterstitial(baseCtx.copy(lastInterstitialElapsedMs = shownAt)))
                .isEqualTo(AdOutcome.Shown)

            // Reboot recovery: elapsedRealtime resets below lastInterstitialElapsedMs -> must not permanently block
            timeProvider.setElapsedRealtimeMs(REBOOT_ELAPSED_MS)
            assertThat(adsManager.canShowInterstitial(baseCtx.copy(lastInterstitialElapsedMs = shownAt))).isTrue()

            // Banner surface & payer gating
            assertThat(adsManager.bannerAllowed(BannerSurface.HOME, isPayer = false)).isTrue()
            assertThat(adsManager.bannerAllowed(BannerSurface.RESULT, isPayer = false)).isTrue()
            assertThat(adsManager.bannerAllowed(BannerSurface.GAME_BOARD, isPayer = false)).isFalse()
            assertThat(adsManager.bannerAllowed(BannerSurface.HOME, isPayer = true)).isFalse()
        }

    @Test
    fun `T1-F20-02 billing handles starter pack restore voided revocation and v1_1 gated SKU`() =
        runTest(dispatchers.testDispatcher) {
            val gatedOutcome = billingManager.purchase(BillingCatalog.SKU_ARROW_PASS_V11)
            assertThat(gatedOutcome).isInstanceOf(PurchaseOutcome.Failed::class.java)

            billingManager.nextPurchaseTokenFactory = { "tok_valid_starter_e2e" }
            val starter = billingManager.purchase(BillingCatalog.SKU_STARTER_PACK)
            assertThat(starter).isInstanceOf(PurchaseOutcome.Purchased::class.java)
            assertThat(billingManager.entitlements.value.adFree).isTrue()
            assertThat(billingManager.entitlements.value.starterPackOwned).isTrue()
            assertThat(billingManager.entitlements.value.unlockedThemes)
                .contains(BillingCatalog.STARTER_PACK_THEME_ID)

            val econAfterStarter = economyRepo.observeEconomy().first()
            assertThat(econAfterStarter.hints).isEqualTo(EIGHT)
            assertThat(econAfterStarter.undos).isEqualTo(EIGHT)

            // Restore succeeds while token is valid
            val restoreOk = billingManager.restorePurchases() as RestoreOutcome.Restored
            assertThat(restoreOk.restoredProductIds).contains(BillingCatalog.SKU_STARTER_PACK)

            // Refund voids token -> restore revokes adFree & starterPackOwned
            voidedTokens.add("tok_valid_starter_e2e")
            val restoreRevoked = billingManager.restorePurchases() as RestoreOutcome.Restored
            assertThat(restoreRevoked.revokedProductIds).contains(BillingCatalog.SKU_STARTER_PACK)
            assertThat(restoreRevoked.entitlements.adFree).isFalse()
            assertThat(restoreRevoked.entitlements.starterPackOwned).isFalse()
        }

    @Test
    fun `T1-F21-01 remote config kill switches suppress ads and iap and all 19 analytics events match fixture`() =
        runTest(dispatchers.testDispatcher) {
            remoteConfig.setConfig(RemoteConfigValues(adsKillSwitch = true, iapKillSwitch = true))
            assertThat(adsManager.showRewarded(RewardedPlacement.HINT))
                .isInstanceOf(RewardedOutcome.Failed::class.java)
            assertThat(adsManager.bannerAllowed(BannerSurface.HOME, isPayer = false)).isFalse()
            assertThat(billingManager.purchase(BillingCatalog.SKU_REMOVE_ADS))
                .isInstanceOf(PurchaseOutcome.Failed::class.java)

            remoteConfig.setConfig(RemoteConfigValues())
            adsManager.setConsentStatus(ConsentStatus.OBTAINED)
            assertThat(adsManager.showRewarded(RewardedPlacement.HINT))
                .isEqualTo(RewardedOutcome.Completed)

            // Verify coin spending / theme unlock economy path
            val winCoins = economyRepo.earnCoinsForLevelWin(levelIndex = 1, stars = THREE)
            assertThat(winCoins).isInstanceOf(AppResult.Success::class.java)
            val buyUndo = economyRepo.buyUndoWithCoins()
            assertThat(buyUndo).isInstanceOf(AppResult.Success::class.java)

            // Verify all 19 §9.1 AnalyticsEvent names & parameter keys match FIX-ANALYTICS-19.json
            val fixturesDir = File(System.getProperty("arrowflow.fixturesDir") ?: "e2e-tests/fixtures")
            val fixObj =
                Json { ignoreUnknownKeys = true }
                    .parseToJsonElement(File(fixturesDir, "configs/FIX-ANALYTICS-19.json").readText())
                    .jsonObject
            val fixtureEvents = fixObj["events"]!!.jsonArray
            val fixtureNames = fixtureEvents.map { it.jsonObject["name"]!!.jsonPrimitive.content }.toSet()
            assertThat(AnalyticsEvent.ALL_EVENT_NAMES).containsExactlyElementsIn(fixtureNames)

            val sampleEvents =
                listOf(
                    AnalyticsEvent.AppOpen("s1"),
                    AnalyticsEvent.TutorialStep("1"),
                    AnalyticsEvent.LevelStart(1, "TUTORIAL", DIFFICULTY_10),
                    AnalyticsEvent.LevelWin(1, THREE, 0, PAR_TIME_MS, 0),
                    AnalyticsEvent.LevelFail(1, "out_of_hearts"),
                    AnalyticsEvent.LevelQuit(1),
                    AnalyticsEvent.HintUsed(1),
                    AnalyticsEvent.UndoUsed(1),
                    AnalyticsEvent.AdImpression("rewarded", "HINT"),
                    AnalyticsEvent.RewardedOffered("HINT"),
                    AnalyticsEvent.RewardedAccepted("HINT"),
                    AnalyticsEvent.RewardedCompleted("HINT"),
                    AnalyticsEvent.IapView("shop_tab"),
                    AnalyticsEvent.IapPurchase("remove_ads"),
                    AnalyticsEvent.DailyStart("2026-12-01"),
                    AnalyticsEvent.DailySubmit(SCORE_1000, 1),
                    AnalyticsEvent.StreakUpdate(1),
                    AnalyticsEvent.ShareClick("level_complete"),
                    AnalyticsEvent.PerfFrameDrop(1),
                )
            val sampleByName = sampleEvents.associateBy { it.eventName }
            assertThat(sampleByName.keys).containsExactlyElementsIn(fixtureNames)
            fixtureEvents.forEach { elem ->
                val obj = elem.jsonObject
                val name = obj["name"]!!.jsonPrimitive.content
                val requiredParams = obj["requiredParams"]!!.jsonArray.map { it.jsonPrimitive.content }
                val actualParams = sampleByName.getValue(name).toParams()
                assertThat(actualParams.keys).containsAtLeastElementsIn(requiredParams)
            }
        }

    private companion object {
        private const val INITIAL_ELAPSED_MS: Long = 100_000L
        private const val REBOOT_ELAPSED_MS: Long = 5_000L
        private const val GAP_60S_MS: Long = 60_000L
        private const val GAP_30S_MS: Long = 30_000L
        private const val PAR_TIME_MS: Long = 12_000L
        private const val DIFFICULTY_10: Float = 10f
        private const val SCORE_1000: Int = 1_000
        private const val LEVEL_5: Int = 5
        private const val LEVEL_6: Int = 6
        private const val THREE: Int = 3
        private const val EIGHT: Int = 8
    }
}
