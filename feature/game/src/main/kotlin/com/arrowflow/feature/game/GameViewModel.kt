package com.arrowflow.feature.game

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.arrowflow.core.ads.AdOutcome
import com.arrowflow.core.ads.AdsManager
import com.arrowflow.core.ads.InterstitialContext
import com.arrowflow.core.ads.LevelOutcome
import com.arrowflow.core.ads.RewardedPlacement
import com.arrowflow.core.analytics.AnalyticsEvent
import com.arrowflow.core.analytics.AnalyticsTracker
import com.arrowflow.core.analytics.RemoteConfigProvider
import com.arrowflow.core.billing.BillingManager
import com.arrowflow.core.billing.EconomyRepository
import com.arrowflow.core.common.coroutines.DispatcherProvider
import com.arrowflow.core.common.result.AppResult
import com.arrowflow.core.common.time.TimeProvider
import com.arrowflow.core.data.local.settings.UserSettings
import com.arrowflow.core.data.local.settings.UserSettingsRepository
import com.arrowflow.core.data.repository.ActiveSessionRepository
import com.arrowflow.core.data.repository.DailyChallengeRepository
import com.arrowflow.core.data.repository.ProgressRepository
import com.arrowflow.core.data.repository.SessionMode
import com.arrowflow.core.designsystem.component.ArrowBoardUiModel
import com.arrowflow.core.designsystem.theme.ColorblindMode
import com.arrowflow.core.engine.GameState
import com.arrowflow.core.engine.Level
import com.arrowflow.core.engine.MoveResult
import com.arrowflow.core.engine.TapEvent
import com.arrowflow.core.levelgen.SawtoothCurve
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import javax.inject.Inject
import com.arrowflow.core.data.local.settings.ColorblindMode as SettingsColorblindMode

private const val EXTRA_LIFE_COIN_COST = 90
private const val EXTRA_LIFE_COIN_HEARTS = 3
private const val SLIDE_STEP_COUNT = 12
private const val SLIDE_FRAME_DELAY_MS = 16L
private const val REDUCED_MOTION_ESCAPE_MS = 16L
private const val BUMP_FLASH_MS = 180L
private const val TOAST_AUTO_HIDE_MS = 1400L
private const val DEFAULT_DAILY_PAR_TIME_MS = 60_000L
private const val MIN_DAILY_PAR_TIME_MS = 15_000L
private const val DOUBLE_MULTIPLIER = 2
private const val FRAME_DROP_THRESHOLD_MS = 34L

public enum class GamePopupState {
    NONE,
    PAUSED,
    OUT_OF_HEARTS,
    NEED_HINT,
    NEED_UNDO,
    WIN,
    CHALLENGE_FRIEND,
    NOTIFICATION_PROMPT,
}

@Immutable
public data class GameUiState(
    public val isLoading: Boolean = true,
    public val isDaily: Boolean = false,
    public val isRankedDaily: Boolean = false,
    public val levelIndex: Int = 1,
    public val dailyDateUtc: String? = null,
    public val board: ArrowBoardUiModel = ArrowBoardUiModel(4, 4, emptyList()),
    public val initialBoard: ArrowBoardUiModel = ArrowBoardUiModel(4, 4, emptyList()),
    public val escapingProgress: Map<Int, Float> = emptyMap(),
    public val bumpedArrowId: Int? = null,
    public val lives: Int = 3,
    public val maxLives: Int = 3,
    public val remainingArrows: Int = 0,
    public val coins: Int = 0,
    public val hintsAvailable: Int = 0,
    public val undosAvailable: Int = 0,
    public val hintCoinPrice: Int = 40,
    public val undoCoinPrice: Int = 30,
    public val extraLifeCoinPrice: Int = EXTRA_LIFE_COIN_COST,
    public val earnedStars: Int = 0,
    public val earnedCoins: Int = 0,
    public val doubleCoinsClaimed: Boolean = false,
    public val mistakes: Int = 0,
    public val elapsedMs: Long = 0L,
    public val dailyScore: Int? = null,
    public val dailyRank: Int? = null,
    public val streakDays: Int = 0,
    public val showResultBanner: Boolean = false,
    public val popup: GamePopupState = GamePopupState.NONE,
    public val toastMessage: String? = null,
    public val soundEnabled: Boolean = true,
    public val hapticsEnabled: Boolean = true,
    public val musicEnabled: Boolean = true,
    public val colorblindMode: ColorblindMode = ColorblindMode.DEFAULT,
    public val batterySaverMode: Boolean = false,
)

@Suppress("TooManyFunctions", "LongParameterList", "LargeClass")
@HiltViewModel
public class GameViewModel
    @Inject
    constructor(
        private val progressRepository: ProgressRepository,
        private val economyRepository: EconomyRepository,
        private val dailyChallengeRepository: DailyChallengeRepository,
        private val activeSessionRepository: ActiveSessionRepository,
        private val userSettingsRepository: UserSettingsRepository,
        private val adsManager: AdsManager,
        private val billingManager: BillingManager,
        private val analyticsTracker: AnalyticsTracker,
        private val remoteConfigProvider: RemoteConfigProvider,
        private val feedback: GameFeedback,
        private val dispatchers: DispatcherProvider,
        private val timeProvider: TimeProvider,
        private val interstitialTracker: InterstitialSessionTracker = InterstitialSessionTracker(),
    ) : ViewModel() {
        private val mutableState = MutableStateFlow(GameUiState())
        public val uiState: StateFlow<GameUiState> = mutableState.asStateFlow()

        private val levelCache = GameLevelCache(dispatchers)
        private val winProcessor =
            GameWinProcessor(
                activeSessionRepository = activeSessionRepository,
                progressRepository = progressRepository,
                economyRepository = economyRepository,
                dailyChallengeRepository = dailyChallengeRepository,
                adsManager = adsManager,
                analyticsTracker = analyticsTracker,
            )
        private var currentLevel: Level? = null
        private var gameState: GameState? = null
        private var colorMap: Map<Int, Int> = emptyMap()
        private var escapingIds: Set<Int> = emptySet()
        private var hintArrowId: Int? = null
        private var blockedArrowId: Int? = null
        private var sessionTaps: MutableList<TapEvent> = mutableListOf()
        private var sessionStartMs: Long = 0L
        private var baseElapsedMs: Long = 0L
        private var dailyParTimeMs: Long = DEFAULT_DAILY_PAR_TIME_MS
        private var hintsUsedInLevel: Int = 0
        private var perfDropReportedForSession: Boolean = false
        private var activeSettings: UserSettings = UserSettings()
        private var isPayer: Boolean = false
        private var currentStreak: Int = 0
        private var sessionGeneration: Long = 0L
        private var winHandledForSession: Boolean = false

        init {
            observeSupportingFlows()
        }

        private fun observeSupportingFlows() {
            viewModelScope.launch {
                userSettingsRepository.settings.collectLatest { settings ->
                    activeSettings = settings
                    val cb =
                        if (settings.colorblindMode == SettingsColorblindMode.COLORBLIND) {
                            ColorblindMode.COLORBLIND
                        } else {
                            ColorblindMode.DEFAULT
                        }
                    mutableState.value =
                        mutableState.value.copy(
                            soundEnabled = settings.soundEnabled,
                            hapticsEnabled = settings.hapticsEnabled,
                            musicEnabled = settings.musicEnabled,
                            colorblindMode = cb,
                            batterySaverMode = settings.batterySaverMode,
                        )
                }
            }
            viewModelScope.launch {
                economyRepository.observeEconomy().collectLatest { econ ->
                    mutableState.value =
                        mutableState.value.copy(
                            coins = econ.coins,
                            hintsAvailable = econ.hints,
                            undosAvailable = econ.undos,
                            hintCoinPrice = econ.hintCoinPrice,
                            undoCoinPrice = econ.undoCoinPrice,
                        )
                }
            }
            viewModelScope.launch {
                billingManager.entitlements.collectLatest { ent ->
                    isPayer = ent.adFree
                }
            }
            viewModelScope.launch {
                dailyChallengeRepository.observeStreak().collectLatest { streak ->
                    currentStreak = streak.currentStreak
                    mutableState.value = mutableState.value.copy(streakDays = streak.currentStreak)
                }
            }
        }

        public fun startCampaign(
            levelIndex: Int,
            allowRestore: Boolean = true,
        ) {
            val safeIndex = levelIndex.coerceAtLeast(1)
            viewModelScope.launch {
                mutableState.value = mutableState.value.copy(isLoading = true, popup = GamePopupState.NONE)
                if (allowRestore) {
                    val restored =
                        activeSessionRepository.restoreSession(SessionMode.CAMPAIGN) { entity ->
                            entity.levelIndex?.let { levelCache.loadCampaignLevel(it) }
                        }
                    if (restored != null && restored.levelIndex == safeIndex && !restored.gameState.isWon()) {
                        applyLoadedSession(
                            level = restored.gameState.level,
                            state = restored.gameState,
                            isDaily = false,
                            isRankedDaily = false,
                            levelIndex = safeIndex,
                            dailyDateUtc = null,
                            taps = restored.taps,
                            elapsedMs = restored.elapsedMs,
                        )
                        levelCache.prefetchNext(viewModelScope, safeIndex)
                        return@launch
                    }
                }
                val level = levelCache.loadCampaignLevel(safeIndex)
                val initialLives =
                    remoteConfigProvider.config.value
                        .sanitized()
                        .livesCount
                val state = GameState(level, initialLives = initialLives)
                applyLoadedSession(
                    level = level,
                    state = state,
                    isDaily = false,
                    isRankedDaily = false,
                    levelIndex = safeIndex,
                    dailyDateUtc = null,
                    taps = emptyList(),
                    elapsedMs = 0L,
                )
                analyticsTracker.track(
                    AnalyticsEvent.LevelStart(
                        level = safeIndex,
                        band = SawtoothCurve.bandForLevel(safeIndex).name,
                        difficulty = level.meta.difficulty,
                    ),
                )
                levelCache.prefetchNext(viewModelScope, safeIndex)
            }
        }

        public fun startDaily(
            dateUtc: String? = null,
            isRanked: Boolean = true,
        ) {
            viewModelScope.launch {
                mutableState.value = mutableState.value.copy(isLoading = true, popup = GamePopupState.NONE)
                val challenge = dailyChallengeRepository.getTodayChallenge()
                val targetDate = dateUtc ?: challenge.dateUtc
                dailyParTimeMs = challenge.parTimeMs.coerceAtLeast(MIN_DAILY_PAR_TIME_MS)
                val initialLives =
                    remoteConfigProvider.config.value
                        .sanitized()
                        .livesCount
                val state = GameState(challenge.level, initialLives = initialLives)
                applyLoadedSession(
                    level = challenge.level,
                    state = state,
                    isDaily = true,
                    isRankedDaily = isRanked,
                    levelIndex = 0,
                    dailyDateUtc = targetDate,
                    taps = emptyList(),
                    elapsedMs = 0L,
                )
                analyticsTracker.track(AnalyticsEvent.DailyStart(targetDate))
            }
        }

        public fun onTapArrow(arrowId: Int) {
            val state = gameState ?: return
            if (mutableState.value.popup != GamePopupState.NONE || arrowId in escapingIds) return
            val tMs = currentElapsedMs()
            when (val result = state.tap(arrowId)) {
                is MoveResult.Escaped -> {
                    sessionTaps.add(TapEvent(tMs = tMs, arrowId = arrowId))
                    if (hintArrowId == arrowId) hintArrowId = null
                    blockedArrowId = null
                    feedback.playSlide(activeSettings.soundEnabled, activeSettings.hapticsEnabled)
                    animateEscapeAndCheckWin(arrowId, state)
                    persistActiveSession(state)
                }
                is MoveResult.Blocked -> {
                    sessionTaps.add(TapEvent(tMs = tMs, arrowId = arrowId))
                    blockedArrowId = result.by
                    feedback.playBump(activeSettings.soundEnabled, activeSettings.hapticsEnabled)
                    refreshBoard(state, bumpedId = result.by, toast = "blocked")
                    persistActiveSession(state)
                    viewModelScope.launch {
                        delay(BUMP_FLASH_MS)
                        blockedArrowId = null
                        refreshBoard(state, bumpedId = null, toast = null)
                    }
                    if (state.isLost()) {
                        onLevelLost(state)
                    }
                }
                MoveResult.Invalid -> Unit
            }
        }

        private fun animateEscapeAndCheckWin(
            arrowId: Int,
            state: GameState,
        ) {
            val generation = sessionGeneration
            escapingIds = escapingIds + arrowId
            refreshBoard(state)
            viewModelScope.launch {
                val completed =
                    emitEscapeProgressFrames(
                        reducedMotion = activeSettings.reducedMotion || activeSettings.batterySaverMode,
                        animationSpeed = activeSettings.animationSpeed,
                        isSessionActive = { generation == sessionGeneration },
                        onProgress = { progress ->
                            mutableState.value =
                                mutableState.value.copy(
                                    escapingProgress = mutableState.value.escapingProgress + (arrowId to progress),
                                )
                        },
                    )
                if (!completed) return@launch
                escapingIds = escapingIds - arrowId
                mutableState.value =
                    mutableState.value.copy(
                        escapingProgress = mutableState.value.escapingProgress - arrowId,
                    )
                refreshBoard(state)
                if (state.isWon()) {
                    onLevelWon(state)
                }
            }
        }

        public fun onUseHint() {
            val state = gameState ?: return
            if (state.isWon() || state.isLost()) return
            if (mutableState.value.hintsAvailable <= 0) {
                analyticsTracker.track(AnalyticsEvent.RewardedOffered(RewardedPlacement.HINT.name))
                mutableState.value = mutableState.value.copy(popup = GamePopupState.NEED_HINT)
                return
            }
            viewModelScope.launch {
                if (economyRepository.consumeHint() is AppResult.Success) {
                    val candidate = state.removable().firstOrNull()
                    hintArrowId = candidate
                    hintsUsedInLevel++
                    analyticsTracker.track(AnalyticsEvent.HintUsed(mutableState.value.levelIndex))
                    refreshBoard(state)
                }
            }
        }

        public fun onUseUndo() {
            val state = gameState ?: return
            if (state.isWon() || state.isLost()) return
            if (mutableState.value.undosAvailable <= 0) {
                analyticsTracker.track(AnalyticsEvent.RewardedOffered(RewardedPlacement.UNDO.name))
                mutableState.value = mutableState.value.copy(popup = GamePopupState.NEED_UNDO)
                return
            }
            viewModelScope.launch {
                if (state.undo()) {
                    if (sessionTaps.isNotEmpty()) sessionTaps.removeAt(sessionTaps.lastIndex)
                    economyRepository.consumeUndo()
                    analyticsTracker.track(AnalyticsEvent.UndoUsed(mutableState.value.levelIndex))
                    hintArrowId = null
                    refreshBoard(state)
                    persistActiveSession(state)
                }
            }
        }

        public fun onWatchRewardedForHint() {
            viewModelScope.launch {
                val outcome = adsManager.showRewarded(RewardedPlacement.HINT)
                if (outcome.grantsReward) {
                    economyRepository.grantRewardedHint()
                    consumeGrantedHint()
                } else {
                    showToast("ad_unavailable")
                }
            }
        }

        public fun onBuyHintWithCoins() {
            viewModelScope.launch {
                when (economyRepository.buyHintWithCoins()) {
                    is AppResult.Success -> consumeGrantedHint()
                    is AppResult.Error -> showToast("not_enough_coins")
                }
            }
        }

        private suspend fun consumeGrantedHint() {
            val state = gameState
            if (state != null) {
                economyRepository.consumeHint()
                hintArrowId = state.removable().firstOrNull()
                hintsUsedInLevel++
                refreshBoard(state)
            }
            mutableState.value = mutableState.value.copy(popup = GamePopupState.NONE)
        }

        public fun onWatchRewardedForUndo() {
            viewModelScope.launch {
                val outcome = adsManager.showRewarded(RewardedPlacement.UNDO)
                if (outcome.grantsReward) {
                    economyRepository.grantRewardedUndo()
                    consumeGrantedUndo()
                } else {
                    showToast("ad_unavailable")
                }
            }
        }

        public fun onBuyUndoWithCoins() {
            viewModelScope.launch {
                when (economyRepository.buyUndoWithCoins()) {
                    is AppResult.Success -> consumeGrantedUndo()
                    is AppResult.Error -> showToast("not_enough_coins")
                }
            }
        }

        private suspend fun consumeGrantedUndo() {
            val state = gameState
            if (state != null && state.undo()) {
                if (sessionTaps.isNotEmpty()) sessionTaps.removeAt(sessionTaps.lastIndex)
                economyRepository.consumeUndo()
                refreshBoard(state)
                persistActiveSession(state)
            }
            mutableState.value = mutableState.value.copy(popup = GamePopupState.NONE)
        }

        public fun onWatchRewardedExtraLife() {
            val state = gameState ?: return
            viewModelScope.launch {
                val outcome = adsManager.showRewarded(RewardedPlacement.EXTRA_LIFE)
                if (outcome.grantsReward && state.grantExtraLife()) {
                    mutableState.value = mutableState.value.copy(popup = GamePopupState.NONE)
                    refreshBoard(state)
                    persistActiveSession(state)
                } else if (!outcome.grantsReward) {
                    showToast("ad_unavailable")
                }
            }
        }

        public fun onBuyExtraLifeWithCoins() {
            val state = gameState ?: return
            if (!state.isLost()) return
            viewModelScope.launch {
                val spend =
                    progressRepository.applyInventoryDelta(
                        itemType = ProgressRepository.ITEM_COINS,
                        amount = -EXTRA_LIFE_COIN_COST,
                        reason = "buy_extra_life",
                    )
                if (spend is AppResult.Success) {
                    if (state.grantExtraLife(hearts = EXTRA_LIFE_COIN_HEARTS)) {
                        mutableState.value = mutableState.value.copy(popup = GamePopupState.NONE)
                        refreshBoard(state)
                        persistActiveSession(state)
                    } else {
                        progressRepository.applyInventoryDelta(
                            itemType = ProgressRepository.ITEM_COINS,
                            amount = EXTRA_LIFE_COIN_COST,
                            reason = "refund_extra_life",
                        )
                    }
                } else {
                    showToast("not_enough_coins")
                }
            }
        }

        public fun onWatchRewardedDoubleCoins() {
            val state = mutableState.value
            if (state.doubleCoinsClaimed || state.earnedCoins <= 0) return
            viewModelScope.launch {
                val outcome = adsManager.showRewarded(RewardedPlacement.DOUBLE_REWARD)
                if (outcome.grantsReward) {
                    progressRepository.applyInventoryDelta(
                        itemType = ProgressRepository.ITEM_COINS,
                        amount = state.earnedCoins,
                        reason = "double_coins:${state.levelIndex}",
                    )
                    mutableState.value =
                        mutableState.value.copy(
                            earnedCoins = state.earnedCoins * DOUBLE_MULTIPLIER,
                            doubleCoinsClaimed = true,
                        )
                } else {
                    showToast("ad_unavailable")
                }
            }
        }

        public fun setPaused(paused: Boolean) {
            if (paused && mutableState.value.popup == GamePopupState.NONE) {
                mutableState.value = mutableState.value.copy(popup = GamePopupState.PAUSED)
            } else if (!paused && mutableState.value.popup == GamePopupState.PAUSED) {
                mutableState.value = mutableState.value.copy(popup = GamePopupState.NONE)
            }
        }

        public fun dismissSubPopup() {
            mutableState.value = mutableState.value.copy(popup = GamePopupState.NONE)
        }

        public fun openChallengeFriend() {
            analyticsTracker.track(AnalyticsEvent.ShareClick("level_complete"))
            mutableState.value = mutableState.value.copy(popup = GamePopupState.CHALLENGE_FRIEND)
        }

        public fun toggleSound(enabled: Boolean) {
            viewModelScope.launch { userSettingsRepository.setSoundEnabled(enabled) }
        }

        public fun toggleHaptics(enabled: Boolean) {
            viewModelScope.launch { userSettingsRepository.setHapticsEnabled(enabled) }
        }

        public fun toggleMusic(enabled: Boolean) {
            viewModelScope.launch { userSettingsRepository.setMusicEnabled(enabled) }
        }

        public fun onRestartLevel() {
            val cur = mutableState.value
            if (cur.isDaily) {
                startDaily(cur.dailyDateUtc, cur.isRankedDaily)
            } else {
                startCampaign(cur.levelIndex, allowRestore = false)
            }
        }

        public fun onNextLevel() {
            val cur = mutableState.value
            val next = cur.levelIndex + 1
            viewModelScope.launch {
                val ctx =
                    InterstitialContext(
                        completedLevel = cur.levelIndex,
                        lastOutcome = LevelOutcome.WIN,
                        isFirstSession = activeSettings.firstSession,
                        isPayer = isPayer,
                        isDailyOrTutorial = cur.isDaily || cur.levelIndex <= 5,
                        levelsSinceLastInterstitial = interstitialTracker.levelsSinceInterstitial,
                        lastInterstitialElapsedMs = interstitialTracker.lastInterstitialElapsedMs,
                    )
                if (adsManager.canShowInterstitial(ctx)) {
                    val outcome = adsManager.showInterstitial(ctx)
                    if (outcome is AdOutcome.Shown) {
                        interstitialTracker.recordInterstitialShown(timeProvider.elapsedRealtimeMs())
                    }
                }
                startCampaign(next, allowRestore = false)
            }
        }

        public fun onQuitLevel() {
            analyticsTracker.track(AnalyticsEvent.LevelQuit(mutableState.value.levelIndex))
        }

        public fun onNotificationResponse(allowed: Boolean) {
            viewModelScope.launch {
                userSettingsRepository.setNotificationsOptIn(allowed)
                userSettingsRepository.markNotificationPromptedAfterFirstWin()
                mutableState.value = mutableState.value.copy(popup = GamePopupState.WIN)
            }
        }

        public fun onFrameDrop(frameDurationMs: Long) {
            val cur = mutableState.value
            if (cur.isLoading || frameDurationMs <= FRAME_DROP_THRESHOLD_MS || perfDropReportedForSession) return
            perfDropReportedForSession = true
            analyticsTracker.track(AnalyticsEvent.PerfFrameDrop(level = cur.levelIndex))
        }

        private fun onLevelWon(state: GameState) {
            if (winHandledForSession) return
            winHandledForSession = true
            val elapsed = currentElapsedMs()
            val stars = state.stars()
            val cur = mutableState.value
            feedback.playWin(activeSettings.soundEnabled, activeSettings.hapticsEnabled)
            interstitialTracker.recordWin()
            viewModelScope.launch {
                val summary =
                    if (cur.isDaily && cur.dailyDateUtc != null) {
                        winProcessor.processDailyWin(
                            dailyDateUtc = cur.dailyDateUtc,
                            state = state,
                            sessionTaps = sessionTaps,
                            parTimeMs = dailyParTimeMs,
                            stars = stars,
                            elapsed = elapsed,
                            isPayer = isPayer,
                            isRankedDaily = cur.isRankedDaily,
                        )
                    } else {
                        winProcessor.processCampaignWin(
                            levelIndex = cur.levelIndex,
                            state = state,
                            stars = stars,
                            elapsed = elapsed,
                            hintsUsedInLevel = hintsUsedInLevel,
                            isPayer = isPayer,
                        )
                    }
                val popup =
                    if (!activeSettings.notificationPromptedAfterFirstWin) {
                        GamePopupState.NOTIFICATION_PROMPT
                    } else {
                        GamePopupState.WIN
                    }
                mutableState.value =
                    mutableState.value.copy(
                        earnedStars = summary.earnedStars,
                        earnedCoins = summary.earnedCoins,
                        mistakes = summary.mistakes,
                        elapsedMs = summary.elapsedMs,
                        dailyScore = summary.dailyScore,
                        dailyRank = summary.dailyRank,
                        showResultBanner = summary.showResultBanner,
                        popup = popup,
                    )
            }
        }

        private fun onLevelLost(state: GameState) {
            val cur = mutableState.value
            analyticsTracker.track(AnalyticsEvent.LevelFail(cur.levelIndex, "out_of_lives"))
            analyticsTracker.track(AnalyticsEvent.RewardedOffered(RewardedPlacement.EXTRA_LIFE.name))
            mutableState.value =
                cur.copy(
                    lives = state.lives,
                    mistakes = state.mistakes,
                    remainingArrows = state.remainingArrowCount,
                    popup = GamePopupState.OUT_OF_HEARTS,
                )
        }

        private fun applyLoadedSession(
            level: Level,
            state: GameState,
            isDaily: Boolean,
            isRankedDaily: Boolean,
            levelIndex: Int,
            dailyDateUtc: String?,
            taps: List<TapEvent>,
            elapsedMs: Long,
        ) {
            sessionGeneration++
            winHandledForSession = false
            currentLevel = level
            gameState = state
            colorMap = GameBoardMapper.assignSixColors(level)
            escapingIds = emptySet()
            hintArrowId = null
            blockedArrowId = null
            sessionTaps = taps.toMutableList()
            baseElapsedMs = elapsedMs
            sessionStartMs = timeProvider.elapsedRealtimeMs()
            hintsUsedInLevel = 0
            perfDropReportedForSession = false
            val initialBoardPreview =
                GameBoardMapper.toUiBoard(
                    state = GameState(level, initialLives = state.initialLives),
                    colorMap = colorMap,
                    escapingIds = emptySet(),
                    blockedArrowId = null,
                    hintArrowId = null,
                )
            mutableState.value =
                mutableState.value.copy(
                    isLoading = false,
                    isDaily = isDaily,
                    isRankedDaily = isRankedDaily,
                    levelIndex = levelIndex,
                    dailyDateUtc = dailyDateUtc,
                    initialBoard = initialBoardPreview,
                    escapingProgress = emptyMap(),
                    lives = state.lives,
                    maxLives = state.initialLives,
                    remainingArrows = state.remainingArrowCount,
                    mistakes = state.mistakes,
                    elapsedMs = elapsedMs,
                    doubleCoinsClaimed = false,
                    dailyScore = null,
                    dailyRank = null,
                    popup = GamePopupState.NONE,
                )
            refreshBoard(state)
        }

        private fun refreshBoard(
            state: GameState,
            bumpedId: Int? = null,
            toast: String? = null,
        ) {
            val uiBoard =
                GameBoardMapper.toUiBoard(
                    state = state,
                    colorMap = colorMap,
                    escapingIds = escapingIds,
                    blockedArrowId = blockedArrowId,
                    hintArrowId = hintArrowId,
                )
            mutableState.value =
                mutableState.value.copy(
                    board = uiBoard,
                    bumpedArrowId = bumpedId,
                    lives = state.lives,
                    mistakes = state.mistakes,
                    remainingArrows = state.remainingArrowCount,
                    toastMessage = toast ?: mutableState.value.toastMessage,
                )
            if (toast != null) {
                viewModelScope.launch {
                    delay(TOAST_AUTO_HIDE_MS)
                    mutableState.value = mutableState.value.copy(toastMessage = null)
                }
            }
        }

        private fun showToast(key: String) {
            mutableState.value = mutableState.value.copy(toastMessage = key)
            viewModelScope.launch {
                delay(TOAST_AUTO_HIDE_MS)
                mutableState.value = mutableState.value.copy(toastMessage = null)
            }
        }

        private fun persistActiveSession(state: GameState) {
            val cur = mutableState.value
            val mode = if (cur.isDaily) SessionMode.DAILY else SessionMode.CAMPAIGN
            viewModelScope.launch {
                activeSessionRepository.saveSession(
                    mode = mode,
                    levelIndex = if (cur.isDaily) null else cur.levelIndex,
                    dailyDateUtc = cur.dailyDateUtc,
                    seed = state.level.seed,
                    generatorVersion = state.level.meta.generatorVersion,
                    gameState = state,
                    taps = sessionTaps.toList(),
                    elapsedMs = currentElapsedMs(),
                    isRankedAttempt = cur.isRankedDaily,
                )
            }
        }

        private fun currentElapsedMs(): Long =
            baseElapsedMs + (timeProvider.elapsedRealtimeMs() - sessionStartMs).coerceAtLeast(0L)
    }

private suspend fun emitEscapeProgressFrames(
    reducedMotion: Boolean,
    animationSpeed: Float = 1.0f,
    isSessionActive: () -> Boolean,
    onProgress: (Float) -> Unit,
): Boolean {
    if (reducedMotion) {
        onProgress(1f)
        delay(REDUCED_MOTION_ESCAPE_MS)
        return isSessionActive()
    }
    for (step in 1..SLIDE_STEP_COUNT) {
        if (!isSessionActive()) return false
        val remaining = 1f - (step.toFloat() / SLIDE_STEP_COUNT.toFloat())
        onProgress(1f - remaining * remaining)
        delay((SLIDE_FRAME_DELAY_MS / animationSpeed.coerceIn(0.5f, 1.5f)).toLong().coerceAtLeast(8L))
    }
    return isSessionActive()
}
