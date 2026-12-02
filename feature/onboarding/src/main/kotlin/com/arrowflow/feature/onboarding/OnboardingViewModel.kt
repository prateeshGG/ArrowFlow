package com.arrowflow.feature.onboarding

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.arrowflow.core.ads.AdsManager
import com.arrowflow.core.analytics.AnalyticsEvent
import com.arrowflow.core.analytics.AnalyticsTracker
import com.arrowflow.core.common.time.SystemTimeProvider
import com.arrowflow.core.common.time.TimeProvider
import com.arrowflow.core.data.local.settings.UserSettingsRepository
import com.arrowflow.core.data.repository.ProgressRepository
import com.arrowflow.core.designsystem.component.ArrowBoardDirection
import com.arrowflow.core.designsystem.component.ArrowBoardUiModel
import com.arrowflow.core.designsystem.component.ArrowRenderCell
import com.arrowflow.core.designsystem.component.ArrowRenderModel
import com.arrowflow.core.designsystem.component.ArrowVisualState
import com.arrowflow.core.engine.Dir
import com.arrowflow.core.engine.GameState
import com.arrowflow.core.engine.MoveResult
import com.arrowflow.core.levelgen.TutorialLevels
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

public enum class AgeBracket(
    public val is13Plus: Boolean,
) {
    UNDER_13(false),
    AGE_13_TO_17(true),
    AGE_18_PLUS(true),
}

public enum class OnboardingStage {
    SPLASH,
    AGE_AND_CONSENT,
    TUTORIAL_PLAY,
}

@Immutable
public data class OnboardingUiState(
    public val stage: OnboardingStage = OnboardingStage.SPLASH,
    public val selectedAge: AgeBracket? = null,
    public val showManageConsentDialog: Boolean = false,
    public val legalDialogType: String? = null,
    public val tutorialLevelIndex: Int = 1,
    public val tutorialTotalCount: Int = TutorialLevels.HAND_AUTHORED_COUNT,
    public val board: ArrowBoardUiModel = ArrowBoardUiModel(4, 4, emptyList()),
    public val lives: Int = 3,
    public val hintArrowId: Int? = null,
    public val bumpMessageVisible: Boolean = false,
    public val escapingProgress: Map<Int, Float> = emptyMap(),
    public val completed: Boolean = false,
)

@HiltViewModel
public class OnboardingViewModel
    @Inject
    constructor(
        private val userSettingsRepository: UserSettingsRepository,
        private val progressRepository: ProgressRepository,
        private val adsManager: AdsManager,
        private val analyticsTracker: AnalyticsTracker,
        private val timeProvider: TimeProvider = SystemTimeProvider(),
    ) : ViewModel() {
        private val mutableState = MutableStateFlow(OnboardingUiState())
        public val uiState: StateFlow<OnboardingUiState> = mutableState.asStateFlow()

        private var gameState: GameState? = null

        private var escapingIds: Set<Int> = emptySet()
        private var startMs: Long = 0L

        public fun initialize() {
            viewModelScope.launch {
                val settings = userSettingsRepository.settings.first()
                if (settings.ageVerified13Plus != null) {
                    if (!settings.firstSession) {
                        mutableState.value = mutableState.value.copy(completed = true)
                        return@launch
                    }
                    val progress = progressRepository.observeProgress().first()
                    val completedSet = progress.map { it.levelIndex }.toSet()
                    val nextTutorial =
                        if (progress.any { it.levelIndex > TutorialLevels.HAND_AUTHORED_COUNT }) {
                            null
                        } else {
                            (1..TutorialLevels.HAND_AUTHORED_COUNT).firstOrNull { it !in completedSet }
                        }
                    if (nextTutorial == null) {
                        mutableState.value = mutableState.value.copy(completed = true)
                    } else {
                        startTutorialBoard(nextTutorial)
                    }
                } else {
                    mutableState.value = mutableState.value.copy(stage = OnboardingStage.AGE_AND_CONSENT)
                }
            }
        }

        public fun selectAge(bracket: AgeBracket) {
            mutableState.value = mutableState.value.copy(selectedAge = bracket)
        }

        public fun openManageConsent(open: Boolean) {
            mutableState.value = mutableState.value.copy(showManageConsentDialog = open)
        }

        public fun openLegal(type: String?) {
            mutableState.value = mutableState.value.copy(legalDialogType = type)
        }

        public fun submitConsent(personalizedAllowed: Boolean) {
            val bracket = mutableState.value.selectedAge ?: AgeBracket.AGE_18_PLUS
            viewModelScope.launch {
                userSettingsRepository.setAgeVerification(ageVerified13Plus = bracket.is13Plus)
                adsManager.updateConsent(age13Plus = bracket.is13Plus && personalizedAllowed)
                analyticsTracker.track(AnalyticsEvent.TutorialStep("consent_submitted"))
                startTutorialBoard(1)
            }
        }

        public fun skipTutorials() {
            val currentIndex = mutableState.value.tutorialLevelIndex
            analyticsTracker.track(AnalyticsEvent.TutorialStep("skipped_at_$currentIndex"))
            viewModelScope.launch {
                userSettingsRepository.markFirstSessionCompleted()
                mutableState.value = mutableState.value.copy(completed = true)
            }
        }

        public fun tapTutorialArrow(arrowId: Int) {
            val state = gameState ?: return
            if (arrowId in escapingIds) return
            when (val result = state.tap(arrowId)) {
                is MoveResult.Escaped -> animateTutorialEscape(arrowId, state)
                is MoveResult.Blocked -> {
                    mutableState.value =
                        mutableState.value.copy(
                            board = buildBoardModel(state, state.removable().firstOrNull(), blockedId = result.by),
                            lives = state.lives,
                            bumpMessageVisible = true,
                        )
                    if (state.isLost()) {
                        startTutorialBoard(mutableState.value.tutorialLevelIndex)
                    }
                }
                MoveResult.Invalid -> Unit
            }
        }

        /**
         * Slides the escaping arrow out over ~220 ms, the same feel as the game, instead of
         * removing it instantly. Taps on that arrow are ignored until it has left the board.
         */
        private fun animateTutorialEscape(arrowId: Int, state: GameState) {
            escapingIds = escapingIds + arrowId
            viewModelScope.launch {
                for (step in 1..ESCAPE_STEPS) {
                    if (gameState !== state) return@launch
                    val remaining = 1f - step.toFloat() / ESCAPE_STEPS.toFloat()
                    val progress = 1f - remaining * remaining
                    mutableState.value =
                        mutableState.value.copy(
                            board = buildBoardModel(state, hintId = null, blockedId = null),
                            escapingProgress = mutableState.value.escapingProgress + (arrowId to progress),
                        )
                    delay(ESCAPE_FRAME_MS)
                }
                if (gameState !== state) return@launch
                escapingIds = escapingIds - arrowId
                val removable = state.removable()
                mutableState.value =
                    mutableState.value.copy(
                        board = buildBoardModel(state, removable.firstOrNull(), blockedId = null),
                        escapingProgress = mutableState.value.escapingProgress - arrowId,
                        lives = state.lives,
                        hintArrowId = removable.firstOrNull(),
                        bumpMessageVisible = false,
                    )
                if (state.isWon()) {
                    completeTutorial(state)
                }
            }
        }

        private fun startTutorialBoard(levelIndex: Int) {
            val safeIndex = levelIndex.coerceIn(1, TutorialLevels.HAND_AUTHORED_COUNT)
            val tutorial = TutorialLevels.get(safeIndex)
            val state = GameState(tutorial.level)
            gameState = state
            escapingIds = emptySet()
            startMs = timeProvider.elapsedRealtimeMs()
            val firstHint = state.removable().firstOrNull()
            analyticsTracker.track(AnalyticsEvent.TutorialStep("level_${safeIndex}_start"))
            mutableState.value =
                mutableState.value.copy(
                    stage = OnboardingStage.TUTORIAL_PLAY,
                    showManageConsentDialog = false,
                    tutorialLevelIndex = safeIndex,
                    board = buildBoardModel(state, firstHint, blockedId = null),
                    lives = state.lives,
                    hintArrowId = firstHint,
                    bumpMessageVisible = false,
                    escapingProgress = emptyMap(),
                )
        }

        private fun completeTutorial(state: GameState) {
            val currentIndex = mutableState.value.tutorialLevelIndex
            val elapsed = (timeProvider.elapsedRealtimeMs() - startMs).coerceAtLeast(MIN_TUTORIAL_TIME_MS)
            val stars =
                when {
                    state.mistakes == 0 -> 3
                    state.mistakes == 1 -> 2
                    else -> 1
                }
            viewModelScope.launch {
                progressRepository.recordLevelWin(
                    levelIndex = currentIndex,
                    stars = stars,
                    mistakes = state.mistakes,
                    timeMs = elapsed,
                )
                analyticsTracker.track(AnalyticsEvent.TutorialStep("level_${currentIndex}_complete"))
                if (currentIndex < TutorialLevels.HAND_AUTHORED_COUNT) {
                    startTutorialBoard(currentIndex + 1)
                } else {
                    mutableState.value = mutableState.value.copy(completed = true)
                }
            }
        }

        private companion object {
            private const val MIN_TUTORIAL_TIME_MS: Long = 500L
            private const val ESCAPE_STEPS: Int = 10
            private const val ESCAPE_FRAME_MS: Long = 22L
        }

        private fun buildBoardModel(
            state: GameState,
            hintId: Int?,
            blockedId: Int?,
        ): ArrowBoardUiModel {
            val level = state.level
            val removedIds = state.snapshot().removedArrowIds.toSet()
            val escaping = escapingIds
            return ArrowBoardUiModel(
                width = level.width,
                height = level.height,
                arrows =
                    level.arrows.mapIndexed { idx, arrow ->
                        val removed = arrow.id in removedIds && arrow.id !in escaping
                        val visualState =
                            when {
                                arrow.id in escaping -> ArrowVisualState.ESCAPING
                                removed -> ArrowVisualState.REMOVED
                                arrow.id == blockedId -> ArrowVisualState.BLOCKED
                                arrow.id == hintId -> ArrowVisualState.HINT
                                else -> ArrowVisualState.IDLE
                            }
                        ArrowRenderModel(
                            id = arrow.id,
                            cells = arrow.cells.map { ArrowRenderCell(it.x, it.y) },
                            headDir = arrow.dir.toBoardDir(),
                            colorIndex = idx,
                            state = visualState,
                        )
                    },
            )
        }

        private fun Dir.toBoardDir(): ArrowBoardDirection =
            when (this) {
                Dir.UP -> ArrowBoardDirection.UP
                Dir.DOWN -> ArrowBoardDirection.DOWN
                Dir.LEFT -> ArrowBoardDirection.LEFT
                Dir.RIGHT -> ArrowBoardDirection.RIGHT
            }
    }
