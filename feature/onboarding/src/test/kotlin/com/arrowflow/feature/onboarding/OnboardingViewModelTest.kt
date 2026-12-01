package com.arrowflow.feature.onboarding

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.arrowflow.core.ads.FakeAdsManager
import com.arrowflow.core.ads.InterstitialPolicy
import com.arrowflow.core.analytics.AnalyticsEvent
import com.arrowflow.core.analytics.FakeAnalyticsTracker
import com.arrowflow.core.analytics.FakeRemoteConfigProvider
import com.arrowflow.core.common.coroutines.TestDispatcherProvider
import com.arrowflow.core.common.time.FakeTimeProvider
import com.arrowflow.core.data.local.db.ArrowFlowDatabase
import com.arrowflow.core.data.local.settings.UserSettingsRepository
import com.arrowflow.core.data.remote.ArrowFlowApiClient
import com.arrowflow.core.data.repository.ProgressRepository
import com.arrowflow.core.data.security.FakeAuthTokenProvider
import com.arrowflow.core.data.security.FakeIntegrityTokenProvider
import com.arrowflow.core.levelgen.TutorialLevels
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
class OnboardingViewModelTest {
    private val testDispatcher = StandardTestDispatcher()
    private val dispatchers = TestDispatcherProvider(testDispatcher)
    private val timeProvider = FakeTimeProvider(initialElapsedMs = 5_000L)

    private lateinit var context: Context
    private lateinit var database: ArrowFlowDatabase
    private lateinit var userSettingsRepository: UserSettingsRepository
    private lateinit var progressRepository: ProgressRepository
    private lateinit var adsManager: FakeAdsManager
    private lateinit var analytics: FakeAnalyticsTracker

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
        val remoteConfig = FakeRemoteConfigProvider()
        analytics = FakeAnalyticsTracker()
        adsManager = FakeAdsManager(InterstitialPolicy(timeProvider, remoteConfig), remoteConfig, analytics)
    }

    @After
    fun tearDown() {
        runTest(testDispatcher) {
            userSettingsRepository.clearAll()
        }
        database.close()
        Dispatchers.resetMain()
    }

    private fun createViewModel(): OnboardingViewModel =
        OnboardingViewModel(
            userSettingsRepository = userSettingsRepository,
            progressRepository = progressRepository,
            adsManager = adsManager,
            analyticsTracker = analytics,
            timeProvider = timeProvider,
        )

    private fun advanceIdle() {
        testDispatcher.scheduler.advanceUntilIdle()
    }

    @Test
    fun solvingTutorials1Through3ProgressesSequentiallyAndCompletes() =
        runTest(testDispatcher) {
            val vm = createViewModel()
            vm.initialize()
            advanceIdle()
            assertThat(vm.uiState.value.stage).isEqualTo(OnboardingStage.AGE_AND_CONSENT)

            vm.selectAge(AgeBracket.AGE_18_PLUS)
            vm.submitConsent(personalizedAllowed = true)
            advanceIdle()

            assertThat(vm.uiState.value.stage).isEqualTo(OnboardingStage.TUTORIAL_PLAY)
            assertThat(vm.uiState.value.tutorialLevelIndex).isEqualTo(1)
            assertThat(vm.uiState.value.board.width).isEqualTo(4)
            assertThat(vm.uiState.value.board.arrows).hasSize(3)

            TutorialLevels.get(1).solutionOrder.forEach { arrowId ->
                timeProvider.advanceBy(400L)
                vm.tapTutorialArrow(arrowId)
            }
            advanceIdle()

            assertThat(vm.uiState.value.completed).isFalse()
            assertThat(vm.uiState.value.tutorialLevelIndex).isEqualTo(2)
            assertThat(vm.uiState.value.board.width).isEqualTo(4)
            assertThat(vm.uiState.value.board.arrows).hasSize(4)

            TutorialLevels.get(2).solutionOrder.forEach { arrowId ->
                timeProvider.advanceBy(400L)
                vm.tapTutorialArrow(arrowId)
            }
            advanceIdle()

            assertThat(vm.uiState.value.completed).isFalse()
            assertThat(vm.uiState.value.tutorialLevelIndex).isEqualTo(3)
            assertThat(vm.uiState.value.board.width).isEqualTo(5)
            assertThat(vm.uiState.value.board.arrows).hasSize(5)

            TutorialLevels.get(3).solutionOrder.forEach { arrowId ->
                timeProvider.advanceBy(400L)
                vm.tapTutorialArrow(arrowId)
            }
            advanceIdle()

            assertThat(vm.uiState.value.completed).isTrue()
            val savedLevels = progressRepository.observeProgress().first().map { it.levelIndex }
            assertThat(savedLevels).containsExactly(1, 2, 3)

            val steps = analytics.recordedEvents().filterIsInstance<AnalyticsEvent.TutorialStep>().map { it.step }
            assertThat(steps).containsAtLeast(
                "level_1_start",
                "level_1_complete",
                "level_2_start",
                "level_2_complete",
                "level_3_start",
                "level_3_complete",
            )
        }

    @Test
    fun initializeResumesAtFirstIncompleteTutorialAndCompletesWhenAllDone() =
        runTest(testDispatcher) {
            userSettingsRepository.setAgeVerification(ageVerified13Plus = true)
            progressRepository.recordLevelWin(levelIndex = 1, stars = 3, mistakes = 0, timeMs = 1_200L)
            advanceIdle()

            val resumeVm = createViewModel()
            resumeVm.initialize()
            advanceIdle()

            assertThat(resumeVm.uiState.value.completed).isFalse()
            assertThat(resumeVm.uiState.value.stage).isEqualTo(OnboardingStage.TUTORIAL_PLAY)
            assertThat(resumeVm.uiState.value.tutorialLevelIndex).isEqualTo(2)

            progressRepository.recordLevelWin(levelIndex = 2, stars = 3, mistakes = 0, timeMs = 1_500L)
            progressRepository.recordLevelWin(levelIndex = 3, stars = 3, mistakes = 0, timeMs = 1_800L)
            advanceIdle()

            val completedVm = createViewModel()
            completedVm.initialize()
            advanceIdle()

            assertThat(completedVm.uiState.value.completed).isTrue()
        }

    @Test
    fun losingAllLivesOnTutorial2RetriesTutorial2NotTutorial1() =
        runTest(testDispatcher) {
            userSettingsRepository.setAgeVerification(ageVerified13Plus = true)
            progressRepository.recordLevelWin(levelIndex = 1, stars = 3, mistakes = 0, timeMs = 1_000L)
            advanceIdle()

            val vm = createViewModel()
            vm.initialize()
            advanceIdle()
            assertThat(vm.uiState.value.tutorialLevelIndex).isEqualTo(2)

            // Arrow 0 on Tutorial 2 is blocked by Arrow 1; 3 wrong taps exhaust lives and retry Tutorial 2
            vm.tapTutorialArrow(0)
            assertThat(vm.uiState.value.lives).isEqualTo(2)
            assertThat(vm.uiState.value.bumpMessageVisible).isTrue()
            vm.tapTutorialArrow(0)
            assertThat(vm.uiState.value.lives).isEqualTo(1)
            vm.tapTutorialArrow(0)
            advanceIdle()

            assertThat(vm.uiState.value.tutorialLevelIndex).isEqualTo(2)
            assertThat(vm.uiState.value.lives).isEqualTo(3)
            assertThat(vm.uiState.value.bumpMessageVisible).isFalse()
        }

    @Test
    fun skipTutorialsMarksCompletedImmediately() =
        runTest(testDispatcher) {
            val vm = createViewModel()
            vm.initialize()
            advanceIdle()
            vm.selectAge(AgeBracket.AGE_18_PLUS)
            vm.submitConsent(personalizedAllowed = false)
            advanceIdle()

            vm.skipTutorials()
            advanceIdle()

            assertThat(vm.uiState.value.completed).isTrue()
            assertThat(analytics.recordedEvents()).contains(AnalyticsEvent.TutorialStep("skipped_at_1"))
        }
}
