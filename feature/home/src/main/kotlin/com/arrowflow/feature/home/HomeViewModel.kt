package com.arrowflow.feature.home

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.arrowflow.core.ads.AdsManager
import com.arrowflow.core.ads.BannerSurface
import com.arrowflow.core.ads.RewardedPlacement
import com.arrowflow.core.billing.BillingManager
import com.arrowflow.core.billing.EconomyRepository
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
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
public data class LevelNodeUi(
    public val levelIndex: Int,
    public val stars: Int,
    public val unlocked: Boolean,
    public val isCurrent: Boolean,
    public val isBoss: Boolean,
    public val hasChest: Boolean = levelIndex % 5 == 0 && !isBoss,
)

@Immutable
public data class MissionUi(
    public val id: String,
    public val titleKey: String,
    public val progress: Int,
    public val target: Int,
    public val rewardAmount: Int,
    public val rewardIsHint: Boolean = false,
    public val claimed: Boolean = false,
) {
    public val completed: Boolean get() = progress >= target
}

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
    public val showDailyRewards: Boolean = false,
    public val dailyRewardDay: Int = 1,
    public val dailyRewardClaimedToday: Boolean = false,
    public val challengeLevelPopup: Int? = null,
    public val missions: List<MissionUi> = emptyList(),
    public val bonusChestClaimed: Boolean = false,
    public val msUntilMissionReset: Long = 0L,
)

@HiltViewModel
public class HomeViewModel
    @Inject
    constructor(
        private val progressRepository: ProgressRepository,
        private val dailyChallengeRepository: DailyChallengeRepository,
        billingManager: BillingManager,
        private val adsManager: AdsManager,
        private val economyRepository: EconomyRepository,
    ) : ViewModel() {
        private val showMapFlow = MutableStateFlow(false)
        private val showDailyRewardsFlow = MutableStateFlow(false)
        private val dailyRewardClaimedFlow = MutableStateFlow(false)
        private val challengeLevelPopupFlow = MutableStateFlow<Int?>(null)
        private val claimedMissionIdsFlow = MutableStateFlow<Set<String>>(emptySet())
        private val bonusChestClaimedFlow = MutableStateFlow(false)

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
                        val isBoss = SawtoothCurve.isBossLevel(idx)
                        LevelNodeUi(
                            levelIndex = idx,
                            stars = starsMap[idx] ?: 0,
                            unlocked = idx <= maxLevel,
                            isCurrent = idx == maxLevel,
                            isBoss = isBoss,
                            hasChest = idx % 5 == 0 && !isBoss,
                        )
                    }
                val isPayer = entitlements.adFree || inventory.removeAds
                val completedCount = progressList.size
                val perfectCount = progressList.count { it.bestMistakes == 0 && it.bestStars == 3 }
                HomeSnapshot(
                    state =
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
                            dailyRewardDay = ((streak.currentStreak) % 7) + 1,
                        ),
                    completedCount = completedCount,
                    perfectCount = perfectCount,
                )
            }

        private val modalUiState =
            combine(
                showDailyRewardsFlow,
                dailyRewardClaimedFlow,
                challengeLevelPopupFlow,
                claimedMissionIdsFlow,
                bonusChestClaimedFlow,
            ) { showRewards, claimedReward, challengeLvl, claimedMissions, chestClaimed ->
                HomeModalState(showRewards, claimedReward, challengeLvl, claimedMissions, chestClaimed)
            }

        public val uiState: StateFlow<HomeUiState> =
            combine(
                baseUiState,
                dailyChallengeRepository.observeResults(),
                modalUiState,
            ) { snap, dailyResults, modals ->
                val todayUtc = dailyChallengeRepository.currentServerUtcDate().toString()
                val dailyDone = dailyResults.any { it.dateUtc == todayUtc && !it.isFreezeBridged }
                val missions =
                    listOf(
                        MissionUi(
                            id = "clear_5_levels",
                            titleKey = "clear_5_levels",
                            progress = snap.completedCount.coerceAtMost(5),
                            target = 5,
                            rewardAmount = 50,
                            rewardIsHint = false,
                            claimed = "clear_5_levels" in modals.claimedMissionIds,
                        ),
                        MissionUi(
                            id = "perfect_clear",
                            titleKey = "perfect_clear",
                            progress = snap.perfectCount.coerceAtMost(1),
                            target = 1,
                            rewardAmount = 1,
                            rewardIsHint = true,
                            claimed = "perfect_clear" in modals.claimedMissionIds,
                        ),
                        MissionUi(
                            id = "finish_daily",
                            titleKey = "finish_daily",
                            progress = if (dailyDone) 1 else 0,
                            target = 1,
                            rewardAmount = 75,
                            rewardIsHint = false,
                            claimed = "finish_daily" in modals.claimedMissionIds,
                        ),
                    )
                snap.state.copy(
                    dailyCompletedToday = dailyDone,
                    showDailyRewards = modals.showDailyRewards,
                    dailyRewardClaimedToday = modals.dailyRewardClaimedToday,
                    challengeLevelPopup = modals.challengeLevelPopup,
                    missions = missions,
                    bonusChestClaimed = modals.bonusChestClaimed,
                    msUntilMissionReset = dailyChallengeRepository.msUntilNextUtcDay(),
                )
            }.stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000L),
                initialValue = HomeUiState(),
            )

        public fun toggleLevelMap(show: Boolean) {
            showMapFlow.value = show
        }

        public fun setDailyRewardsVisible(visible: Boolean) {
            showDailyRewardsFlow.value = visible
        }

        public fun claimDailyReward(doubleWithAd: Boolean) {
            viewModelScope.launch {
                if (dailyRewardClaimedFlow.value) return@launch
                val multiplier =
                    if (doubleWithAd) {
                        val outcome = adsManager.showRewarded(RewardedPlacement.DOUBLE_REWARD)
                        if (!outcome.grantsReward) return@launch
                        2
                    } else {
                        1
                    }
                val day = uiState.value.dailyRewardDay
                val coinBonus = (day * 25) * multiplier
                progressRepository.applyInventoryDelta(
                    itemType = ProgressRepository.ITEM_COINS,
                    amount = coinBonus,
                    reason = "daily_reward_day_$day",
                )
                if (day == 2 || day == 6) {
                    economyRepository.grantRewardedHint()
                } else if (day == 3) {
                    economyRepository.grantRewardedUndo()
                } else if (day == 5) {
                    economyRepository.grantRewardedStreakFreeze()
                }
                dailyRewardClaimedFlow.value = true
                showDailyRewardsFlow.value = false
            }
        }

        public fun showChallengeIntro(levelIndex: Int) {
            challengeLevelPopupFlow.value = levelIndex
        }

        public fun dismissChallengeIntro() {
            challengeLevelPopupFlow.value = null
        }

        public fun claimMission(missionId: String) {
            viewModelScope.launch {
                val mission = uiState.value.missions.firstOrNull { it.id == missionId } ?: return@launch
                if (!mission.completed || mission.claimed) return@launch
                if (mission.rewardIsHint) {
                    economyRepository.grantRewardedHint()
                } else {
                    progressRepository.applyInventoryDelta(
                        itemType = ProgressRepository.ITEM_COINS,
                        amount = mission.rewardAmount,
                        reason = "mission_$missionId",
                    )
                }
                claimedMissionIdsFlow.value = claimedMissionIdsFlow.value + missionId
            }
        }

        public fun claimBonusChest() {
            viewModelScope.launch {
                val allClaimed = uiState.value.missions.isNotEmpty() && uiState.value.missions.all { it.claimed }
                if (!allClaimed || bonusChestClaimedFlow.value) return@launch
                progressRepository.applyInventoryDelta(
                    itemType = ProgressRepository.ITEM_COINS,
                    amount = 150,
                    reason = "mission_bonus_chest",
                )
                bonusChestClaimedFlow.value = true
            }
        }
    }

private data class HomeSnapshot(
    val state: HomeUiState,
    val completedCount: Int,
    val perfectCount: Int,
)

private data class HomeModalState(
    val showDailyRewards: Boolean,
    val dailyRewardClaimedToday: Boolean,
    val challengeLevelPopup: Int?,
    val claimedMissionIds: Set<String>,
    val bonusChestClaimed: Boolean,
)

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
