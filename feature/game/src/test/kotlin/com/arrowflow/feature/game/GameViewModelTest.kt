package com.arrowflow.feature.game

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.arrowflow.core.ads.AdFailureReason
import com.arrowflow.core.ads.AdOutcome
import com.arrowflow.core.ads.FakeAdsManager
import com.arrowflow.core.ads.InterstitialPolicy
import com.arrowflow.core.analytics.AnalyticsEvent
import com.arrowflow.core.analytics.FakeAnalyticsTracker
import com.arrowflow.core.analytics.FakeRemoteConfigProvider
import com.arrowflow.core.billing.BillingEntitlementProcessor
import com.arrowflow.core.billing.EconomyRepository
import com.arrowflow.core.billing.FakeBillingManager
import com.arrowflow.core.common.coroutines.TestDispatcherProvider
import com.arrowflow.core.common.time.FakeTimeProvider
import com.arrowflow.core.data.local.db.ArrowFlowDatabase
import com.arrowflow.core.data.local.security.LocalSecurityMetadataStore
import com.arrowflow.core.data.local.settings.UserSettingsRepository
import com.arrowflow.core.data.remote.ArrowFlowApiClient
import com.arrowflow.core.data.repository.ActiveSessionRepository
import com.arrowflow.core.data.repository.DailyChallengeRepository
import com.arrowflow.core.data.repository.ProgressRepository
import com.arrowflow.core.data.security.FakeAuthTokenProvider
import com.arrowflow.core.data.security.FakeIntegrityTokenProvider
import com.arrowflow.core.engine.GameState
import com.arrowflow.core.levelgen.BakedLevelCatalog
import com.google.common.truth.Truth.assertThat
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respondOk
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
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
class GameViewModelTest {
    private val testDispatcher = StandardTestDispatcher()
    private val dispatchers = TestDispatcherProvider(testDispatcher)
    private val timeProvider = FakeTimeProvider(initialElapsedMs = 100_000L)

    private lateinit var context: Context
    private lateinit var database: ArrowFlowDatabase
    private lateinit var userSettingsRepository: UserSettingsRepository
    private lateinit var progressRepository: ProgressRepository
    private lateinit var economyRepository: EconomyRepository
    private lateinit var dailyChallengeRepository: DailyChallengeRepository
    private lateinit var activeSessionRepository: ActiveSessionRepository
    private lateinit var securityStore: LocalSecurityMetadataStore
    private lateinit var analytics: FakeAnalyticsTracker
    private lateinit var remoteConfig: FakeRemoteConfigProvider
    private lateinit var adsManager: FakeAdsManager
    private lateinit var billingManager: FakeBillingManager
    private lateinit var interstitialTracker: InterstitialSessionTracker

    private val noOpFeedback =
        object : GameFeedback {
            override fun playSlide(
                soundEnabled: Boolean,
                hapticsEnabled: Boolean,
            ) = Unit

            override fun playBump(
                soundEnabled: Boolean,
                hapticsEnabled: Boolean,
            ) = Unit

            override fun playWin(
                soundEnabled: Boolean,
                hapticsEnabled: Boolean,
            ) = Unit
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
        userSettingsRepository = UserSettingsRepository(context, dispatchers)
        securityStore = LocalSecurityMetadataStore(context, dispatchers, timeProvider)
        val httpClient =
            HttpClient(MockEngine { respondOk("{}") }) {
                install(ContentNegotiation) { json(ArrowFlowApiClient.DEFAULT_JSON) }
            }
        val apiClient =
            ArrowFlowApiClient(
                httpClient = httpClient,
                baseUrl = "https://mock.arrowflow.test",
                authTokenProvider = FakeAuthTokenProvider(),
                integrityTokenProvider = FakeIntegrityTokenProvider(),
                dispatchers = dispatchers,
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
        remoteConfig = FakeRemoteConfigProvider()
        analytics = FakeAnalyticsTracker()
        economyRepository = EconomyRepository(progressRepository, remoteConfig)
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
        activeSessionRepository = ActiveSessionRepository(database.activeSessionDao(), dispatchers, timeProvider)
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
        interstitialTracker = InterstitialSessionTracker()
    }

    @After
    fun tearDown() {
        runTest(testDispatcher) {
            userSettingsRepository.clearAll()
            securityStore.clear()
        }
        database.close()
        Dispatchers.resetMain()
    }

    private fun createViewModel(): GameViewModel =
        GameViewModel(
            progressRepository = progressRepository,
            economyRepository = economyRepository,
            dailyChallengeRepository = dailyChallengeRepository,
            activeSessionRepository = activeSessionRepository,
            userSettingsRepository = userSettingsRepository,
            adsManager = adsManager,
            billingManager = billingManager,
            analyticsTracker = analytics,
            remoteConfigProvider = remoteConfig,
            feedback = noOpFeedback,
            dispatchers = dispatchers,
            timeProvider = timeProvider,
            interstitialTracker = interstitialTracker,
        )

    private fun advanceIdle() {
        testDispatcher.scheduler.advanceUntilIdle()
    }

    private fun solveLevelAndAdvance(
        vm: GameViewModel,
        levelIndex: Int,
    ) {
        val level = BakedLevelCatalog.loadBakedLevels()[levelIndex - 1]
        val shadow = GameState(level)
        while (!shadow.isWon()) {
            val id = shadow.removable().first()
            shadow.tap(id)
            vm.onTapArrow(id)
            advanceIdle()
        }
        if (vm.uiState.value.popup == GamePopupState.NOTIFICATION_PROMPT) {
            vm.onNotificationResponse(true)
            advanceIdle()
        }
    }

    @Test
    fun interstitialCooldownEnforces90sElapsedRealtimeAndCadenceAcrossNextLevel() =
        runTest(testDispatcher) {
            userSettingsRepository.markFirstSessionCompleted()
            advanceIdle()

            val vm = createViewModel()
            vm.startCampaign(6, allowRestore = false)
            advanceIdle()

            solveLevelAndAdvance(vm, 6)
            vm.onNextLevel()
            advanceIdle()
            assertThat(adsManager.shownInterstitialLevels).isEmpty()

            solveLevelAndAdvance(vm, 7)
            vm.onNextLevel()
            advanceIdle()
            assertThat(adsManager.shownInterstitialLevels).isEmpty()

            solveLevelAndAdvance(vm, 8)
            timeProvider.advanceBy(10_000L) // elapsedRealtimeMs = 110_000L
            vm.onNextLevel()
            advanceIdle()
            assertThat(adsManager.shownInterstitialLevels).containsExactly(8)
            assertThat(interstitialTracker.lastInterstitialElapsedMs).isEqualTo(110_000L)

            // Recreate ViewModel (simulating Home -> Game navigation) while sharing singleton tracker
            val nextVm = createViewModel()
            nextVm.startCampaign(9, allowRestore = false)
            advanceIdle()

            solveLevelAndAdvance(nextVm, 9)
            nextVm.onNextLevel()
            advanceIdle()

            solveLevelAndAdvance(nextVm, 10)
            nextVm.onNextLevel()
            advanceIdle()

            // Advance wall clock far forward, but monotonic elapsedRealtime only +50s (< 90s)
            timeProvider.setEpochMs(timeProvider.nowEpochMs() + 500_000L)
            timeProvider.advanceBy(50_000L)
            solveLevelAndAdvance(nextVm, 11)
            nextVm.onNextLevel()
            advanceIdle()
            assertThat(adsManager.shownInterstitialLevels).containsExactly(8)

            // Advance remaining 40s so elapsed gap reaches 90s -> interstitial must now show
            timeProvider.advanceBy(40_000L)
            solveLevelAndAdvance(nextVm, 12)
            nextVm.onNextLevel()
            advanceIdle()
            assertThat(adsManager.shownInterstitialLevels).containsExactly(8, 12).inOrder()
        }

    @Test
    fun failedInterstitialDoesNotResetCadenceOrTimestamp() =
        runTest(testDispatcher) {
            userSettingsRepository.markFirstSessionCompleted()
            advanceIdle()

            val vm = createViewModel()
            vm.startCampaign(6, allowRestore = false)
            advanceIdle()

            solveLevelAndAdvance(vm, 6)
            vm.onNextLevel()
            advanceIdle()

            solveLevelAndAdvance(vm, 7)
            vm.onNextLevel()
            advanceIdle()

            adsManager.nextInterstitialOutcome = AdOutcome.Failed(AdFailureReason.NO_FILL)
            solveLevelAndAdvance(vm, 8)
            vm.onNextLevel()
            advanceIdle()

            assertThat(adsManager.shownInterstitialLevels).isEmpty()
            assertThat(interstitialTracker.levelsSinceInterstitial).isEqualTo(3)
            assertThat(interstitialTracker.lastInterstitialElapsedMs).isNull()

            adsManager.nextInterstitialOutcome = null
            solveLevelAndAdvance(vm, 9)
            vm.onNextLevel()
            advanceIdle()
            assertThat(adsManager.shownInterstitialLevels).containsExactly(9)
        }

    @Test
    fun rewardedActionsEmitSingleRewardedAcceptedAndGrantRewards() =
        runTest(testDispatcher) {
            val vm = createViewModel()
            vm.startCampaign(2, allowRestore = false)
            advanceIdle()

            // Drain initial hints & undos so NEED_HINT / NEED_UNDO trigger
            val initialHints = vm.uiState.value.hintsAvailable
            if (initialHints > 0) {
                progressRepository.applyInventoryDelta(ProgressRepository.ITEM_HINTS, -initialHints, "drain_hints")
            }
            val initialUndos = vm.uiState.value.undosAvailable
            if (initialUndos > 0) {
                progressRepository.applyInventoryDelta(ProgressRepository.ITEM_UNDOS, -initialUndos, "drain_undos")
            }
            advanceIdle()

            // 1. HINT
            vm.onUseHint()
            advanceIdle()
            assertThat(vm.uiState.value.popup).isEqualTo(GamePopupState.NEED_HINT)
            analytics.clear()
            vm.onWatchRewardedForHint()
            advanceIdle()
            assertThat(
                analytics.recordedEvents().count { it is AnalyticsEvent.RewardedAccepted && it.placement == "HINT" },
            ).isEqualTo(1)
            assertThat(vm.uiState.value.popup).isEqualTo(GamePopupState.NONE)

            // Make one valid move so undo has history, then trigger NEED_UNDO
            val level2 = BakedLevelCatalog.loadBakedLevels()[1]
            val firstSafeId = GameState(level2).removable().first()
            vm.onTapArrow(firstSafeId)
            advanceIdle()
            vm.onUseUndo()
            advanceIdle()
            assertThat(vm.uiState.value.popup).isEqualTo(GamePopupState.NEED_UNDO)
            analytics.clear()
            vm.onWatchRewardedForUndo()
            advanceIdle()
            assertThat(
                analytics.recordedEvents().count { it is AnalyticsEvent.RewardedAccepted && it.placement == "UNDO" },
            ).isEqualTo(1)
            assertThat(vm.uiState.value.popup).isEqualTo(GamePopupState.NONE)

            // 3. EXTRA_LIFE: tap a blocked arrow 3 times on Level 2
            val blockedId = level2.arrows.map { it.id }.first { it !in GameState(level2).removable() }
            repeat(3) {
                vm.onTapArrow(blockedId)
                advanceIdle()
            }
            assertThat(vm.uiState.value.popup).isEqualTo(GamePopupState.OUT_OF_HEARTS)
            analytics.clear()
            vm.onWatchRewardedExtraLife()
            advanceIdle()
            assertThat(
                analytics
                    .recordedEvents()
                    .count { it is AnalyticsEvent.RewardedAccepted && it.placement == "EXTRA_LIFE" },
            ).isEqualTo(1)
            assertThat(vm.uiState.value.lives).isEqualTo(1)
            assertThat(vm.uiState.value.popup).isEqualTo(GamePopupState.NONE)

            // 4. DOUBLE_REWARD: restart level 2 cleanly and win it
            vm.startCampaign(2, allowRestore = false)
            advanceIdle()
            solveLevelAndAdvance(vm, 2)
            assertThat(vm.uiState.value.popup).isEqualTo(GamePopupState.WIN)
            val baseCoins = vm.uiState.value.earnedCoins
            assertThat(baseCoins).isGreaterThan(0)
            analytics.clear()
            vm.onWatchRewardedDoubleCoins()
            advanceIdle()
            assertThat(
                analytics
                    .recordedEvents()
                    .count { it is AnalyticsEvent.RewardedAccepted && it.placement == "DOUBLE_REWARD" },
            ).isEqualTo(1)
            assertThat(vm.uiState.value.doubleCoinsClaimed).isTrue()
            assertThat(vm.uiState.value.earnedCoins).isEqualTo(baseCoins * 2)
        }

    @Test
    fun firstWinNotificationPromptAndFrameDropEmitExpectedEvents() =
        runTest(testDispatcher) {
            val vm = createViewModel()
            vm.startCampaign(1, allowRestore = false)
            advanceIdle()

            // Frame drop <= 34ms ignored; > 34ms emitted once per level session
            vm.onFrameDrop(16L)
            assertThat(analytics.recordedEvents().filterIsInstance<AnalyticsEvent.PerfFrameDrop>()).isEmpty()
            vm.onFrameDrop(42L)
            vm.onFrameDrop(60L)
            assertThat(analytics.recordedEvents().filterIsInstance<AnalyticsEvent.PerfFrameDrop>())
                .containsExactly(AnalyticsEvent.PerfFrameDrop(level = 1))

            // Solve level 1 -> first win opens NOTIFICATION_PROMPT
            val level1 = BakedLevelCatalog.loadBakedLevels()[0]
            val shadow = GameState(level1)
            while (!shadow.isWon()) {
                val id = shadow.removable().first()
                shadow.tap(id)
                vm.onTapArrow(id)
                advanceIdle()
            }
            assertThat(vm.uiState.value.popup).isEqualTo(GamePopupState.NOTIFICATION_PROMPT)

            vm.onNotificationResponse(true)
            advanceIdle()
            assertThat(vm.uiState.value.popup).isEqualTo(GamePopupState.WIN)
            val settings = userSettingsRepository.settings.first()
            assertThat(settings.notificationsOptIn).isTrue()
            assertThat(settings.notificationPromptedAfterFirstWin).isTrue()

            // Next level resets frame drop debounce and skips notification prompt on win
            vm.onNextLevel()
            advanceIdle()
            vm.onFrameDrop(48L)
            assertThat(analytics.recordedEvents().filterIsInstance<AnalyticsEvent.PerfFrameDrop>())
                .containsExactly(
                    AnalyticsEvent.PerfFrameDrop(level = 1),
                    AnalyticsEvent.PerfFrameDrop(level = 2),
                ).inOrder()

            val level2 = BakedLevelCatalog.loadBakedLevels()[1]
            val shadow2 = GameState(level2)
            while (!shadow2.isWon()) {
                val id = shadow2.removable().first()
                shadow2.tap(id)
                vm.onTapArrow(id)
                advanceIdle()
            }
            assertThat(vm.uiState.value.popup).isEqualTo(GamePopupState.WIN)
        }
}
