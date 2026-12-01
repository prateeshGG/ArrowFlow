package com.arrowflow.feature.home

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.arrowflow.core.ads.AdsManager
import com.arrowflow.core.ads.BannerSurface
import com.arrowflow.core.billing.BillingManager
import com.arrowflow.core.data.repository.DailyChallengeRepository
import com.arrowflow.core.data.repository.ProgressRepository
import com.arrowflow.core.designsystem.component.ArrowBoardDirection
import com.arrowflow.core.designsystem.component.ArrowBoardUiModel
import com.arrowflow.core.designsystem.component.ArrowRenderCell
import com.arrowflow.core.designsystem.component.ArrowRenderModel
import com.arrowflow.core.engine.Dir
import com.arrowflow.core.levelgen.DifficultyBand
import com.arrowflow.core.levelgen.SawtoothCurve
import com.arrowflow.core.levelgen.TutorialLevels
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@Immutable
public data class LevelNodeUi(
    public val levelIndex: Int,
    public val stars: Int,
    public val unlocked: Boolean,
    public val isCurrent: Boolean,
    public val isBoss: Boolean,
)

@Immutable
public data class HomeUiState(
    public val currentLevel: Int = 1,
    public val currentBand: DifficultyBand = DifficultyBand.TUTORIAL,
    public val coins: Int = 0,
    public val streakDays: Int = 0,
    public val totalStars: Int = 0,
    public val dailyCompletedToday: Boolean = false,
    public val showBanner: Boolean = false,
    public val showingLevelMap: Boolean = false,
    public val heroBoard: ArrowBoardUiModel = previewBoardModel(),
    public val levelNodes: List<LevelNodeUi> = emptyList(),
)

@HiltViewModel
public class HomeViewModel
    @Inject
    constructor(
        progressRepository: ProgressRepository,
        dailyChallengeRepository: DailyChallengeRepository,
        billingManager: BillingManager,
        private val adsManager: AdsManager,
    ) : ViewModel() {
        private val showMapFlow = MutableStateFlow(false)

        private val baseUiState =
            combine(
                progressRepository.observeProgress(),
                progressRepository.observeInventory(),
                dailyChallengeRepository.observeStreak(),
                billingManager.entitlements,
                showMapFlow,
            ) { progressList, inventory, streak, entitlements, showingMap ->
                val maxLevel = inventory.maxLevel.coerceAtLeast(1)
                val starsMap = progressList.associate { it.levelIndex to it.bestStars }
                val minDisplay = (maxLevel - 5).coerceAtLeast(1)
                val maxDisplay = (maxLevel + 6).coerceAtLeast(12)
                val nodes =
                    (minDisplay..maxDisplay).map { idx ->
                        LevelNodeUi(
                            levelIndex = idx,
                            stars = starsMap[idx] ?: 0,
                            unlocked = idx <= maxLevel,
                            isCurrent = idx == maxLevel,
                            isBoss = SawtoothCurve.isBossLevel(idx),
                        )
                    }
                val isPayer = entitlements.adFree || inventory.removeAds
                HomeUiState(
                    currentLevel = maxLevel,
                    currentBand = SawtoothCurve.bandForLevel(maxLevel),
                    coins = inventory.coins,
                    streakDays = streak.currentStreak,
                    totalStars = progressList.sumOf { it.bestStars },
                    showBanner = adsManager.bannerAllowed(BannerSurface.HOME, isPayer),
                    showingLevelMap = showingMap,
                    heroBoard = previewBoardModel(),
                    levelNodes = nodes.reversed(),
                )
            }

        public val uiState: StateFlow<HomeUiState> =
            combine(
                baseUiState,
                dailyChallengeRepository.observeResults(),
            ) { base, dailyResults ->
                val todayUtc = dailyChallengeRepository.currentServerUtcDate().toString()
                base.copy(dailyCompletedToday = dailyResults.any { it.dateUtc == todayUtc })
            }.stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000L),
                initialValue = HomeUiState(),
            )

        public fun toggleLevelMap(show: Boolean) {
            showMapFlow.value = show
        }
    }

private fun previewBoardModel(): ArrowBoardUiModel {
    val level = TutorialLevels.get(3).level
    return ArrowBoardUiModel(
        width = level.width,
        height = level.height,
        arrows =
            level.arrows.mapIndexed { idx, arrow ->
                ArrowRenderModel(
                    id = arrow.id,
                    cells = arrow.cells.map { ArrowRenderCell(it.x, it.y) },
                    headDir =
                        when (arrow.dir) {
                            Dir.UP -> ArrowBoardDirection.UP
                            Dir.DOWN -> ArrowBoardDirection.DOWN
                            Dir.LEFT -> ArrowBoardDirection.LEFT
                            Dir.RIGHT -> ArrowBoardDirection.RIGHT
                        },
                    colorIndex = idx,
                )
            },
    )
}
