package com.arrowflow.feature.home

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.cash.turbine.test
import com.arrowflow.core.ads.FakeAdsManager
import com.arrowflow.core.ads.InterstitialPolicy
import com.arrowflow.core.analytics.FakeAnalyticsTracker
import com.arrowflow.core.analytics.FakeRemoteConfigProvider
import com.arrowflow.core.billing.BillingCatalog
import com.arrowflow.core.billing.BillingEntitlementProcessor
import com.arrowflow.core.billing.EconomyRepository
import com.arrowflow.core.billing.FakeBillingManager
import com.arrowflow.core.billing.PurchaseOutcome
import com.arrowflow.core.common.coroutines.TestDispatcherProvider
import com.arrowflow.core.common.time.FakeTimeProvider
import com.arrowflow.core.data.local.db.ArrowFlowDatabase
import com.arrowflow.core.data.local.db.DailyResultEntity
import com.arrowflow.core.data.local.security.LocalSecurityMetadataStore
import com.arrowflow.core.data.remote.ArrowFlowApiClient
import com.arrowflow.core.data.remote.BillingVerifyResponseDto
import com.arrowflow.core.data.repository.DailyChallengeRepository
import com.arrowflow.core.data.repository.ProgressRepository
import com.arrowflow.core.data.security.FakeAuthTokenProvider
import com.arrowflow.core.data.security.FakeIntegrityTokenProvider
import com.arrowflow.core.levelgen.DifficultyBand
import com.arrowflow.core.levelgen.SawtoothCurve
import com.google.common.truth.Truth.assertThat
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class HomeViewModelTest {
    private val testDispatcher = StandardTestDispatcher()
    private val dispatchers = TestDispatcherProvider(testDispatcher)
    private val timeProvider = FakeTimeProvider(initialEpochMs = 1_796_083_200_000L, initialElapsedMs = 1_000L)
    private val json = ArrowFlowApiClient.DEFAULT_JSON
    private val jsonHeaders = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())

    private lateinit var context: Context
    private lateinit var database: ArrowFlowDatabase
    private lateinit var securityStore: LocalSecurityMetadataStore
    private lateinit var progressRepository: ProgressRepository
    private lateinit var dailyChallengeRepository: DailyChallengeRepository
    private lateinit var remoteConfig: FakeRemoteConfigProvider
    private lateinit var analytics: FakeAnalyticsTracker
    private lateinit var adsManager: FakeAdsManager
    private lateinit var billingManager: FakeBillingManager
    private lateinit var economyRepository: EconomyRepository

    private fun createApiClient(): ArrowFlowApiClient {
        val httpClient =
            HttpClient(
                MockEngine { req ->
                    if (req.url.encodedPath == "/v1/billing/verify") {
                        respond(
                            content =
                                json.encodeToString(
                                    BillingVerifyResponseDto(
                                        verified = true,
                                        state = "PURCHASED",
                                        grantedEntitlements = listOf(BillingCatalog.SKU_REMOVE_ADS),
                                        coinsGranted = 0,
                                    ),
                                ),
                            status = HttpStatusCode.OK,
                            headers = jsonHeaders,
                        )
                    } else {
                        respond("{}", HttpStatusCode.OK, jsonHeaders)
                    }
                },
            ) {
                install(ContentNegotiation) { json(json) }
            }
        return ArrowFlowApiClient(
            httpClient = httpClient,
            baseUrl = "https://mock.arrowflow.test",
            authTokenProvider = FakeAuthTokenProvider(),
            integrityTokenProvider = FakeIntegrityTokenProvider(),
            dispatchers = dispatchers,
            json = json,
        )
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        context = ApplicationProvider.getApplicationContext()
        database =
            Room
                .inMemoryDatabaseBuilder(context, ArrowFlowDatabase::class.java)
                .allowMainThreadQueries()
                .setQueryExecutor { it.run() }
                .setTransactionExecutor { it.run() }
                .build()
        securityStore = LocalSecurityMetadataStore(context, dispatchers, timeProvider)
        val apiClient = createApiClient()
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
        remoteConfig = FakeRemoteConfigProvider()
        analytics = FakeAnalyticsTracker()
        dailyChallengeRepository =
            DailyChallengeRepository(
                database = database,
                dailyDao = database.dailyDao(),
                pendingSubmissionDao = database.pendingSubmissionDao(),
                inventoryDao = database.inventoryDao(),
                apiClient = apiClient,
                securityMetadataStore = securityStore,
                dispatchers = dispatchers,
                timeProvider = timeProvider,
                analyticsTracker = analytics,
            )
        adsManager = FakeAdsManager(InterstitialPolicy(timeProvider, remoteConfig), remoteConfig, analytics)
        val entitlementProcessor =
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

    @After
    fun tearDown() {
        runTest(testDispatcher) { securityStore.clear() }
        database.close()
        Dispatchers.resetMain()
    }

    private fun createViewModel(): HomeViewModel =
        HomeViewModel(
            progressRepository = progressRepository,
            dailyChallengeRepository = dailyChallengeRepository,
            billingManager = billingManager,
            adsManager = adsManager,
            economyRepository = economyRepository,
        )

    private suspend fun awaitLatestState(
        vm: HomeViewModel,
        predicate: (HomeUiState) -> Boolean,
    ): HomeUiState {
        var matched: HomeUiState? = null
        vm.uiState.test {
            while (matched == null) {
                val item = awaitItem()
                if (predicate(item)) {
                    matched = item
                }
            }
            cancelAndIgnoreRemainingEvents()
        }
        return checkNotNull(matched)
    }

    @Test
    fun initialAndProgressUpdatesReflectCurrentLevelBandStarsAndCoins() =
        runTest(testDispatcher) {
            progressRepository.recordLevelWin(levelIndex = 1, stars = 3, mistakes = 0, timeMs = 1_500L)
            progressRepository.recordLevelWin(levelIndex = 2, stars = 2, mistakes = 1, timeMs = 2_000L)
            progressRepository.recordLevelWin(levelIndex = 3, stars = 1, mistakes = 2, timeMs = 3_000L)
            progressRepository.applyInventoryDelta(ProgressRepository.ITEM_COINS, 120, "test_reward")

            val vm = createViewModel()
            val tutorialState = awaitLatestState(vm) { it.currentLevel == 4 && it.coins == 120 }

            assertThat(tutorialState.currentBand).isEqualTo(DifficultyBand.TUTORIAL)
            assertThat(tutorialState.totalStars).isEqualTo(6)
            assertThat(tutorialState.coins).isEqualTo(120)
            assertThat(tutorialState.heroBoard.width).isEqualTo(5)

            progressRepository.recordLevelWin(levelIndex = 4, stars = 3, mistakes = 0, timeMs = 1_500L)
            progressRepository.recordLevelWin(levelIndex = 5, stars = 2, mistakes = 1, timeMs = 2_000L)
            val easyState = awaitLatestState(vm) { it.currentLevel == 6 && it.totalStars == 11 }
            assertThat(easyState.currentBand).isEqualTo(DifficultyBand.EASY)
        }

    @Test
    fun levelMapWindowMarksCurrentUnlockedLockedAndBossNodes() =
        runTest(testDispatcher) {
            for (level in 1..7) {
                progressRepository.recordLevelWin(levelIndex = level, stars = 3, mistakes = 0, timeMs = 1_000L)
            }

            val vm = createViewModel()
            val state = awaitLatestState(vm) { it.currentLevel == 8 && it.levelNodes.isNotEmpty() }

            assertThat(state.levelNodes.map { it.levelIndex }).isEqualTo((14 downTo 3).toList())
            val node8 = state.levelNodes.first { it.levelIndex == 8 }
            val node10 = state.levelNodes.first { it.levelIndex == 10 }
            val node7 = state.levelNodes.first { it.levelIndex == 7 }

            assertThat(node8.isCurrent).isTrue()
            assertThat(node8.unlocked).isTrue()
            assertThat(node7.unlocked).isTrue()
            assertThat(node7.isCurrent).isFalse()
            assertThat(node10.unlocked).isFalse()
            assertThat(node10.isBoss).isEqualTo(SawtoothCurve.isBossLevel(10))
            assertThat(node10.isBoss).isTrue()
        }

    @Test
    fun bannerSuppressedForPayersAndKillSwitch() =
        runTest(testDispatcher) {
            val vm = createViewModel()
            vm.uiState.test {
                var state = awaitItem()
                while (!state.showBanner) {
                    state = awaitItem()
                }
                assertThat(state.showBanner).isTrue()

                val outcome = billingManager.purchase(BillingCatalog.SKU_REMOVE_ADS)
                assertThat(outcome).isInstanceOf(PurchaseOutcome.Purchased::class.java)

                do {
                    state = awaitItem()
                } while (state.showBanner)
                assertThat(state.showBanner).isFalse()
                cancelAndIgnoreRemainingEvents()
            }

            // Verify adsKillSwitch suppresses banner even for a non-payer
            remoteConfig.updateConfig { it.copy(adsKillSwitch = true) }
            progressRepository.updateEntitlements(removeAds = false)
            val nonPayerKillVm = createViewModel()
            val killState = awaitLatestState(nonPayerKillVm) { it.levelNodes.isNotEmpty() }
            assertThat(killState.showBanner).isFalse()
        }

    @Test
    fun toggleLevelMapAndDailyCompletedTodayUpdateState() =
        runTest(testDispatcher) {
            val todayUtc = dailyChallengeRepository.currentServerUtcDate().toString()
            database.dailyDao().upsertResult(
                DailyResultEntity(
                    dateUtc = todayUtc,
                    score = 1_100,
                    rank = 2,
                    mistakes = 0,
                    moves = 5,
                    stars = 3,
                    timeMs = 8_000L,
                    status = DailyResultEntity.STATUS_VERIFIED,
                    replayHash = "hash_today",
                    syncedAtMs = timeProvider.nowEpochMs(),
                ),
            )

            val vm = createViewModel()
            vm.uiState.test {
                var state = awaitItem()
                while (!state.dailyCompletedToday) {
                    state = awaitItem()
                }
                assertThat(state.showingLevelMap).isFalse()

                vm.toggleLevelMap(true)
                do {
                    state = awaitItem()
                } while (!state.showingLevelMap)
                assertThat(state.showingLevelMap).isTrue()

                vm.toggleLevelMap(false)
                do {
                    state = awaitItem()
                } while (state.showingLevelMap)
                assertThat(state.showingLevelMap).isFalse()
                cancelAndIgnoreRemainingEvents()
            }
        }
}
