package com.arrowflow.feature.game

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.arrowflow.core.ads.FakeAdsManager
import com.arrowflow.core.ads.InterstitialPolicy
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
import com.arrowflow.core.designsystem.component.ArrowVisualState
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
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
class EscapeAnimationTest {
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
            interstitialTracker = InterstitialSessionTracker(),
        )

    @Test
    fun normalMotionEmitsSmooth12StepEscapingProgressEndingAtOne() =
        runTest(testDispatcher) {
            userSettingsRepository.setReducedMotion(false)
            val vm = createViewModel()
            vm.startCampaign(1, allowRestore = false)
            testDispatcher.scheduler.advanceUntilIdle()

            val level1 = BakedLevelCatalog.loadBakedLevels()[0]
            val arrowId = GameState(level1).removable().first()

            val recordedProgress = mutableListOf<Float>()
            val collector =
                launch {
                    vm.uiState.collect { state ->
                        state.escapingProgress[arrowId]?.let { p ->
                            if (recordedProgress.lastOrNull() != p) {
                                recordedProgress.add(p)
                            }
                        }
                    }
                }
            runCurrent()

            vm.onTapArrow(arrowId)
            runCurrent()
            assertThat(
                vm.uiState.value.board.arrows
                    .first { it.id == arrowId }
                    .state,
            ).isEqualTo(ArrowVisualState.ESCAPING)

            // Step through all 12 frames (~192ms virtual time)
            repeat(12) {
                advanceTimeBy(16L)
                runCurrent()
            }
            testDispatcher.scheduler.advanceUntilIdle()
            collector.cancel()

            assertThat(recordedProgress).hasSize(12)
            assertThat(recordedProgress.first()).isGreaterThan(0f)
            assertThat(recordedProgress.last()).isWithin(1e-4f).of(1f)
            for (i in 1 until recordedProgress.size) {
                assertThat(recordedProgress[i]).isGreaterThan(recordedProgress[i - 1])
            }
            assertThat(vm.uiState.value.escapingProgress).doesNotContainKey(arrowId)
            assertThat(
                vm.uiState.value.board.arrows
                    .first { it.id == arrowId }
                    .state,
            ).isEqualTo(ArrowVisualState.REMOVED)
        }

    @Test
    fun reducedMotionJumpsImmediatelyToFullEscapeProgressInSingleStep() =
        runTest(testDispatcher) {
            userSettingsRepository.setReducedMotion(true)
            val vm = createViewModel()
            vm.startCampaign(1, allowRestore = false)
            testDispatcher.scheduler.advanceUntilIdle()

            val level1 = BakedLevelCatalog.loadBakedLevels()[0]
            val arrowId = GameState(level1).removable().first()

            val recordedProgress = mutableListOf<Float>()
            val collector =
                launch {
                    vm.uiState.collect { state ->
                        state.escapingProgress[arrowId]?.let { p ->
                            if (recordedProgress.lastOrNull() != p) {
                                recordedProgress.add(p)
                            }
                        }
                    }
                }
            runCurrent()

            vm.onTapArrow(arrowId)
            runCurrent()
            testDispatcher.scheduler.advanceUntilIdle()
            collector.cancel()

            assertThat(recordedProgress).containsExactly(1f)
            assertThat(vm.uiState.value.escapingProgress).doesNotContainKey(arrowId)
            assertThat(
                vm.uiState.value.board.arrows
                    .first { it.id == arrowId }
                    .state,
            ).isEqualTo(ArrowVisualState.REMOVED)
        }

    @Test
    fun restartingMidEscapeClearsEscapingProgressCleanly() =
        runTest(testDispatcher) {
            val vm = createViewModel()
            vm.startCampaign(1, allowRestore = false)
            testDispatcher.scheduler.advanceUntilIdle()

            val level1 = BakedLevelCatalog.loadBakedLevels()[0]
            val arrowId = GameState(level1).removable().first()

            vm.onTapArrow(arrowId)
            advanceTimeBy(32L)
            runCurrent()
            assertThat(vm.uiState.value.escapingProgress).containsKey(arrowId)

            vm.onRestartLevel()
            testDispatcher.scheduler.advanceUntilIdle()

            assertThat(vm.uiState.value.escapingProgress).isEmpty()
            assertThat(
                vm.uiState.value.board.arrows
                    .first { it.id == arrowId }
                    .state,
            ).isEqualTo(ArrowVisualState.IDLE)
        }
}
