package com.arrowflow.e2e.android.ui

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.arrowflow.core.ads.BannerSurface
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
import com.arrowflow.core.data.repository.CalendarDayStatus
import com.arrowflow.core.data.repository.DailyChallengeRepository
import com.arrowflow.core.data.repository.ProgressRepository
import com.arrowflow.core.designsystem.component.ArrowFlowNavTab
import com.arrowflow.core.designsystem.component.GameTabBar
import com.arrowflow.core.designsystem.theme.ArrowFlowTheme
import com.arrowflow.core.designsystem.theme.ArrowFlowThemeId
import com.arrowflow.core.engine.GameState
import com.arrowflow.core.levelgen.BakedLevelCatalog
import com.arrowflow.core.levelgen.DifficultyBand
import com.arrowflow.core.levelgen.TutorialLevels
import com.arrowflow.feature.daily.DailyScreen
import com.arrowflow.feature.daily.DailyTab
import com.arrowflow.feature.daily.DailyUiState
import com.arrowflow.feature.game.ComposeCanvasBoardRenderer
import com.arrowflow.feature.game.GameFeedback
import com.arrowflow.feature.game.GamePopupState
import com.arrowflow.feature.game.GameScreen
import com.arrowflow.feature.game.GameViewModel
import com.arrowflow.feature.game.InterstitialSessionTracker
import com.arrowflow.feature.home.HomeScreen
import com.arrowflow.feature.home.HomeUiState
import com.arrowflow.feature.home.LevelNodeUi
import com.arrowflow.feature.leaderboard.LeaderboardBoardType
import com.arrowflow.feature.leaderboard.LeaderboardScope
import com.arrowflow.feature.leaderboard.LeaderboardScreen
import com.arrowflow.feature.leaderboard.LeaderboardUiState
import com.arrowflow.feature.onboarding.AgeBracket
import com.arrowflow.feature.onboarding.OnboardingScreen
import com.arrowflow.feature.onboarding.OnboardingStage
import com.arrowflow.feature.onboarding.OnboardingViewModel
import com.arrowflow.feature.settings.SettingsModal
import com.arrowflow.feature.settings.SettingsScreen
import com.arrowflow.feature.settings.SettingsUiState
import com.arrowflow.feature.shop.ShopScreen
import com.arrowflow.feature.shop.ShopTab
import com.arrowflow.feature.shop.ShopUiState
import com.arrowflow.feature.shop.ThemeItemUi
import com.google.common.truth.Truth.assertThat
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respondOk
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w412dp-h915dp")
class CoreUserJourneysE2eTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val testDispatcher = StandardTestDispatcher()
    private val dispatchers = TestDispatcherProvider(testDispatcher)
    private val timeProvider = FakeTimeProvider(initialElapsedMs = INITIAL_ELAPSED_MS)

    private lateinit var context: Context
    private lateinit var database: ArrowFlowDatabase
    private lateinit var userSettingsRepo: UserSettingsRepository
    private lateinit var progressRepo: ProgressRepository
    private lateinit var economyRepo: EconomyRepository
    private lateinit var dailyRepo: DailyChallengeRepository
    private lateinit var activeSessionRepo: ActiveSessionRepository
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
        context = ApplicationProvider.getApplicationContext()
        database =
            Room
                .inMemoryDatabaseBuilder(context, ArrowFlowDatabase::class.java)
                .allowMainThreadQueries()
                .setQueryExecutor { it.run() }
                .setTransactionExecutor { it.run() }
                .build()
        userSettingsRepo = UserSettingsRepository(context, dispatchers)
        val mockEngine = MockEngine { respondOk("{}") }
        val httpClient =
            HttpClient(mockEngine) {
                install(ContentNegotiation) { json(ArrowFlowApiClient.DEFAULT_JSON) }
            }
        val apiClient =
            ArrowFlowApiClient(
                httpClient = httpClient,
                baseUrl = "https://mock.arrowflow.local",
                authTokenProvider =
                    com.arrowflow.core.data.security
                        .FakeAuthTokenProvider(),
                integrityTokenProvider =
                    com.arrowflow.core.data.security
                        .FakeIntegrityTokenProvider(),
                dispatchers = dispatchers,
            )
        analytics = FakeAnalyticsTracker()
        remoteConfig = FakeRemoteConfigProvider()
        adsManager = FakeAdsManager(InterstitialPolicy(timeProvider, remoteConfig), remoteConfig, analytics)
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
        val securityStore = LocalSecurityMetadataStore(context, dispatchers, timeProvider)
        dailyRepo =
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
        activeSessionRepo = ActiveSessionRepository(database.activeSessionDao(), dispatchers, timeProvider)
        val billingProcessor =
            BillingEntitlementProcessor(
                database = database,
                inventoryDao = database.inventoryDao(),
                inventoryDeltaDao = database.inventoryDeltaDao(),
                socialAndPurchaseDao = database.socialAndPurchaseDao(),
                apiClient = apiClient,
                analyticsTracker = analytics,
                timeProvider = timeProvider,
            )
        billingManager = FakeBillingManager(billingProcessor, remoteConfig, analytics)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        database.close()
    }

    @Test
    fun `T4-01a onboarding progresses age consent through tutorials 1 2 3 and supports skip`() {
        var onboardingSnapshot =
            com.arrowflow.feature.onboarding
                .OnboardingUiState()
        Dispatchers.setMain(testDispatcher)
        try {
            runTest(testDispatcher) {
                userSettingsRepo.clearAll()
                val vm =
                    OnboardingViewModel(
                        userSettingsRepository = userSettingsRepo,
                        progressRepository = progressRepo,
                        adsManager = adsManager,
                        analyticsTracker = analytics,
                        timeProvider = timeProvider,
                    )
                vm.initialize()
                advanceUntilIdle()
                assertThat(vm.uiState.value.stage).isEqualTo(OnboardingStage.AGE_AND_CONSENT)

                vm.selectAge(AgeBracket.AGE_18_PLUS)
                vm.submitConsent(personalizedAllowed = true)
                advanceUntilIdle()

                for (tutIdx in 1..TutorialLevels.HAND_AUTHORED_COUNT) {
                    assertThat(vm.uiState.value.stage).isEqualTo(OnboardingStage.TUTORIAL_PLAY)
                    assertThat(vm.uiState.value.tutorialLevelIndex).isEqualTo(tutIdx)
                    val order = TutorialLevels.get(tutIdx).solutionOrder
                    order.forEach { arrowId ->
                        vm.tapTutorialArrow(arrowId)
                        advanceUntilIdle()
                    }
                }
                assertThat(vm.uiState.value.completed).isTrue()

                val vmSkip =
                    OnboardingViewModel(
                        userSettingsRepository = userSettingsRepo,
                        progressRepository = progressRepo,
                        adsManager = adsManager,
                        analyticsTracker = analytics,
                        timeProvider = timeProvider,
                    )
                vmSkip.submitConsent(personalizedAllowed = false)
                advanceUntilIdle()
                assertThat(vmSkip.uiState.value.completed).isFalse()
                vmSkip.skipTutorials()
                assertThat(vmSkip.uiState.value.completed).isTrue()

                onboardingSnapshot =
                    vmSkip.uiState.value.copy(
                        stage = OnboardingStage.TUTORIAL_PLAY,
                        tutorialLevelIndex = 2,
                    )
            }
        } finally {
            Dispatchers.resetMain()
        }

        composeRule.setContent {
            ArrowFlowTheme {
                OnboardingScreen(
                    state = onboardingSnapshot,
                    onSelectAge = {},
                    onAcceptConsent = {},
                    onDeclineConsent = {},
                    onOpenManageConsent = {},
                    onOpenLegal = {},
                    onTapTutorialArrow = {},
                    onSkipTutorials = {},
                )
            }
        }
        composeRule.onNodeWithText("Tutorial 2 of 3").assertIsDisplayed()
        composeRule.onNodeWithText("Skip").assertIsDisplayed()
    }

    @Test
    fun `T4-01b gameplay bump hint undo out-of-hearts rewarded revive first-win prompt and interstitial`() {
        var activeGameSnapshot =
            com.arrowflow.feature.game
                .GameUiState()
        Dispatchers.setMain(testDispatcher)
        try {
            runTest(testDispatcher) {
                userSettingsRepo.clearAll()
                userSettingsRepo.markFirstSessionCompleted()
                progressRepo.getOrCreateInventory()
                val vm = buildGameViewModel()
                advanceUntilIdle()

                val level6 = BakedLevelCatalog.loadBakedLevels()[LEVEL_6 - 1]
                vm.startCampaign(LEVEL_6, allowRestore = false)
                advanceUntilIdle()

                vm.onUseHint()
                advanceUntilIdle()
                val removableBefore = GameState(level6).removable().first()
                vm.onTapArrow(removableBefore)
                advanceUntilIdle()
                vm.onUseUndo()
                advanceUntilIdle()

                val blockedId = level6.arrows.first { it.id !in GameState(level6).removable() }.id
                repeat(THREE) {
                    vm.onTapArrow(blockedId)
                    advanceUntilIdle()
                }
                assertThat(vm.uiState.value.popup).isEqualTo(GamePopupState.OUT_OF_HEARTS)
                vm.onWatchRewardedExtraLife()
                advanceUntilIdle()
                assertThat(vm.uiState.value.lives).isEqualTo(1)
                assertThat(vm.uiState.value.popup).isEqualTo(GamePopupState.NONE)

                solveCurrentBoard(vm, level6.arrows.size)
                advanceUntilIdle()
                assertThat(vm.uiState.value.popup).isEqualTo(GamePopupState.NOTIFICATION_PROMPT)
                vm.onNotificationResponse(true)
                advanceUntilIdle()
                assertThat(vm.uiState.value.popup).isEqualTo(GamePopupState.WIN)

                vm.onNextLevel()
                advanceUntilIdle()
                assertThat(adsManager.shownInterstitialLevels).isEmpty()

                solveCurrentBoard(vm, BakedLevelCatalog.loadBakedLevels()[LEVEL_7 - 1].arrows.size)
                advanceUntilIdle()
                vm.onNextLevel()
                advanceUntilIdle()
                solveCurrentBoard(vm, BakedLevelCatalog.loadBakedLevels()[LEVEL_8 - 1].arrows.size)
                advanceUntilIdle()
                vm.onNextLevel()
                advanceUntilIdle()
                assertThat(adsManager.shownInterstitialLevels).containsExactly(LEVEL_8)

                activeGameSnapshot = vm.uiState.value.copy(isLoading = false)
            }
        } finally {
            Dispatchers.resetMain()
        }

        renderActiveGameScreen(activeGameSnapshot)
        composeRule.onNodeWithText("Level 9").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Pause game").assertIsDisplayed()
    }

    @Test
    fun `T4-13 4-tab GameTabBar and Home Daily Leaderboard Shop Settings screens render and navigate`() {
        var selectedTabSnapshot = ArrowFlowNavTab.HOME
        var playClicks = 0
        var dailyTabSwitched = false
        var shopTabSwitched = false
        var showSettings by mutableStateOf(false)

        composeRule.setContent {
            PrimaryTabsTestHarness(
                showSettings = showSettings,
                onSelectTab = { selectedTabSnapshot = it },
                onPlayClick = { playClicks++ },
                onDailyTabSwitch = { dailyTabSwitched = true },
                onShopTabSwitch = { shopTabSwitched = true },
            )
        }

        assertThat(ArrowFlowNavTab.primaryTabs).hasSize(FOUR)
        composeRule.onNodeWithText("PLAY").performScrollTo().performClick()
        assertThat(playClicks).isEqualTo(1)

        composeRule.onNodeWithText("Daily").performClick()
        assertThat(selectedTabSnapshot).isEqualTo(ArrowFlowNavTab.DAILY)
        composeRule.onNodeWithText("Calendar").performClick()
        assertThat(dailyTabSwitched).isTrue()

        composeRule.onNodeWithText("Ranks").performClick()
        assertThat(selectedTabSnapshot).isEqualTo(ArrowFlowNavTab.LEADERBOARD)
        composeRule.onNodeWithText("Invite friends").assertIsDisplayed()

        composeRule.onNodeWithText("Shop").performClick()
        assertThat(selectedTabSnapshot).isEqualTo(ArrowFlowNavTab.SHOP)
        composeRule.onAllNodesWithText("Themes")[0].performClick()
        assertThat(shopTabSwitched).isTrue()

        showSettings = true
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Settings").assertIsDisplayed()
        composeRule.onNodeWithText("Colorblind mode").assertIsDisplayed()
    }

    private fun buildGameViewModel(): GameViewModel =
        GameViewModel(
            progressRepository = progressRepo,
            economyRepository = economyRepo,
            dailyChallengeRepository = dailyRepo,
            activeSessionRepository = activeSessionRepo,
            userSettingsRepository = userSettingsRepo,
            adsManager = adsManager,
            billingManager = billingManager,
            analyticsTracker = analytics,
            remoteConfigProvider = remoteConfig,
            feedback = noOpFeedback,
            dispatchers = dispatchers,
            timeProvider = timeProvider,
            interstitialTracker = InterstitialSessionTracker(),
        )

    private fun renderActiveGameScreen(uiState: com.arrowflow.feature.game.GameUiState) {
        composeRule.setContent {
            ArrowFlowTheme {
                GameScreen(
                    state = uiState,
                    renderer = ComposeCanvasBoardRenderer(),
                    onTapArrow = {},
                    onPauseClick = {},
                    onResumeClick = {},
                    onRestartClick = {},
                    onHomeClick = {},
                    onHintClick = {},
                    onUndoClick = {},
                    onToggleSound = {},
                    onToggleHaptics = {},
                    onNextLevel = {},
                    onWatchDoubleCoins = {},
                    onChallengeFriend = {},
                    onBackToDaily = {},
                    onWatchAdHeart = {},
                    onUseCoinsHeart = {},
                    onWatchAdHint = {},
                    onUseCoinsHint = {},
                    onWatchAdUndo = {},
                    onUseCoinsUndo = {},
                    onDismissSubPopup = {},
                    onNotificationResponse = {},
                )
            }
        }
    }

    @androidx.compose.runtime.Composable
    private fun PrimaryTabsTestHarness(
        showSettings: Boolean,
        onSelectTab: (ArrowFlowNavTab) -> Unit,
        onPlayClick: () -> Unit,
        onDailyTabSwitch: () -> Unit,
        onShopTabSwitch: () -> Unit,
    ) {
        var activeTab by remember { mutableStateOf(ArrowFlowNavTab.HOME) }
        ArrowFlowTheme {
            if (showSettings) {
                SettingsScreen(
                    state = SettingsUiState(modal = SettingsModal.NONE),
                    onBack = {},
                    onToggleSound = {},
                    onToggleHaptics = {},
                    onToggleReducedMotion = {},
                    onToggleColorblind = {},
                    onToggleBatterySaver = {},
                    onToggleScreenReaderHints = {},
                    onToggleNotifications = {},
                    onSelectLanguage = {},
                    onSelectTheme = {},
                    onOpenModal = {},
                    onRestorePurchases = {},
                    onSaveProfile = { _, _, _ -> },
                    onConfirmDelete = {},
                )
            } else {
                Column {
                    GameTabBar(
                        selectedTab = activeTab,
                        onSelectTab = {
                            activeTab = it
                            onSelectTab(it)
                        },
                    )
                    PrimaryTabBody(
                        activeTab = activeTab,
                        onPlayClick = onPlayClick,
                        onDailyTabSwitch = onDailyTabSwitch,
                        onShopTabSwitch = onShopTabSwitch,
                    )
                }
            }
        }
    }

    @androidx.compose.runtime.Composable
    private fun PrimaryTabBody(
        activeTab: ArrowFlowNavTab,
        onPlayClick: () -> Unit,
        onDailyTabSwitch: () -> Unit,
        onShopTabSwitch: () -> Unit,
    ) {
        when (activeTab) {
            ArrowFlowNavTab.HOME ->
                HomeScreen(
                    state =
                        HomeUiState(
                            currentLevel = 8,
                            currentBand = DifficultyBand.EASY,
                            coins = 120,
                            streakDays = 4,
                            totalStars = 18,
                            showBanner = adsManager.bannerAllowed(BannerSurface.HOME, false),
                            levelNodes = listOf(LevelNodeUi(8, 0, unlocked = true, isCurrent = true, false)),
                        ),
                    onPlayLevel = { onPlayClick() },
                    onOpenDaily = {},
                    onOpenLeaderboard = {},
                    onOpenShop = {},
                    onOpenThemes = {},
                    onOpenSettings = {},
                    onToggleLevelMap = {},
                )
            ArrowFlowNavTab.DAILY ->
                DailyScreen(
                    state =
                        DailyUiState(
                            isLoading = false,
                            selectedTab = DailyTab.TODAY,
                            dateUtc = "2026-12-01",
                            parMoves = 10,
                            fromServer = false,
                            calendarDays = listOf(CalendarDayStatus("2026-12-01", false, null, null, null, false)),
                        ),
                    onSelectTab = { onDailyTabSwitch() },
                    onRetryFetch = {},
                    onStartRankedAttempt = {},
                    onPlayPractice = {},
                    onWatchAdShield = {},
                    onBuyShieldCoins = {},
                )
            ArrowFlowNavTab.LEADERBOARD ->
                LeaderboardScreen(
                    state =
                        LeaderboardUiState(
                            isLoading = false,
                            boardType = LeaderboardBoardType.DAILY,
                            scope = LeaderboardScope.GLOBAL,
                            entries = emptyList(),
                        ),
                    onSelectBoardType = {},
                    onSelectScope = {},
                    onRetry = {},
                    onOpenFriends = {},
                    onDismissFriends = {},
                    onAddFriend = {},
                    onRemoveFriend = {},
                    onReportUser = {},
                    onShareInvite = {},
                    onCopyCode = {},
                )
            ArrowFlowNavTab.SHOP ->
                ShopScreen(
                    state =
                        ShopUiState(
                            activeTab = ShopTab.STORE,
                            coins = 250,
                            themes = listOf(ThemeItemUi(ArrowFlowThemeId.CLASSIC_PAPER, 0, true, true)),
                        ),
                    onSelectTab = { onShopTabSwitch() },
                    onPurchaseProduct = {},
                    onRestorePurchases = {},
                    onBuyHintWithCoins = {},
                    onBuyUndoWithCoins = {},
                    onSelectTheme = {},
                    onArrowPassPreview = {},
                )
            ArrowFlowNavTab.SETTINGS -> Unit
        }
    }

    private fun solveCurrentBoard(
        vm: GameViewModel,
        maxSteps: Int,
    ) {
        repeat(maxSteps + 2) {
            if (vm.uiState.value.popup != GamePopupState.NONE) return
            val boardArrows = vm.uiState.value.board.arrows
            val engineLevel =
                com.arrowflow.core.engine.Level(
                    id = "cur",
                    seed = 0L,
                    width = vm.uiState.value.board.width,
                    height = vm.uiState.value.board.height,
                    arrows =
                        boardArrows
                            .filter { it.state != com.arrowflow.core.designsystem.component.ArrowVisualState.REMOVED }
                            .map { a ->
                                com.arrowflow.core.engine.Arrow(
                                    id = a.id,
                                    cells =
                                        a.cells.map {
                                            com.arrowflow.core.engine
                                                .Cell(it.x, it.y)
                                        },
                                    dir =
                                        when (a.headDir) {
                                            com.arrowflow.core.designsystem.component.ArrowBoardDirection.UP ->
                                                com.arrowflow.core.engine.Dir.UP
                                            com.arrowflow.core.designsystem.component.ArrowBoardDirection.DOWN ->
                                                com.arrowflow.core.engine.Dir.DOWN
                                            com.arrowflow.core.designsystem.component.ArrowBoardDirection.LEFT ->
                                                com.arrowflow.core.engine.Dir.LEFT
                                            com.arrowflow.core.designsystem.component.ArrowBoardDirection.RIGHT ->
                                                com.arrowflow.core.engine.Dir.RIGHT
                                        },
                                )
                            },
                    meta =
                        com.arrowflow.core.engine
                            .LevelMeta(0f, 0, 0, 0f, 1),
                )
            val nextId = GameState(engineLevel).removable().firstOrNull() ?: return
            vm.onTapArrow(nextId)
            testDispatcher.scheduler.advanceUntilIdle()
        }
    }

    private companion object {
        private const val INITIAL_ELAPSED_MS: Long = 100_000L
        private const val LEVEL_6: Int = 6
        private const val LEVEL_7: Int = 7
        private const val LEVEL_8: Int = 8
        private const val THREE: Int = 3
        private const val FOUR: Int = 4
    }
}
