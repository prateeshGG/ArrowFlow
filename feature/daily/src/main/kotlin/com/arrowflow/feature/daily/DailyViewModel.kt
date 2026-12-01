package com.arrowflow.feature.daily

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.arrowflow.core.ads.AdsManager
import com.arrowflow.core.ads.RewardedPlacement
import com.arrowflow.core.analytics.AnalyticsEvent
import com.arrowflow.core.analytics.AnalyticsTracker
import com.arrowflow.core.billing.EconomyRepository
import com.arrowflow.core.common.result.AppResult
import com.arrowflow.core.data.repository.CalendarDayStatus
import com.arrowflow.core.data.repository.DailyChallengeRepository
import com.arrowflow.core.data.repository.ProgressRepository
import com.arrowflow.core.designsystem.component.ArrowBoardDirection
import com.arrowflow.core.designsystem.component.ArrowBoardUiModel
import com.arrowflow.core.designsystem.component.ArrowRenderCell
import com.arrowflow.core.designsystem.component.ArrowRenderModel
import com.arrowflow.core.engine.Dir
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.time.YearMonth
import javax.inject.Inject

private const val COUNTDOWN_TICK_MS = 1_000L
private const val TOAST_DURATION_MS = 2_000L

public enum class DailyTab {
    TODAY,
    CALENDAR,
}

@Immutable
public data class DailyUiState(
    public val isLoading: Boolean = true,
    public val selectedTab: DailyTab = DailyTab.TODAY,
    public val dateUtc: String = "",
    public val difficultyTag: String = "MEDIUM",
    public val parMoves: Int = 0,
    public val msRemaining: Long = 0L,
    public val fromServer: Boolean = false,
    public val pendingCount: Int = 0,
    public val currentStreak: Int = 0,
    public val bestStreak: Int = 0,
    public val streakShields: Int = 0,
    public val todayCompleted: Boolean = false,
    public val todayScore: Int? = null,
    public val todayRank: Int? = null,
    public val previewBoard: ArrowBoardUiModel = ArrowBoardUiModel(4, 4, emptyList()),
    public val calendarDays: List<CalendarDayStatus> = emptyList(),
    public val monthLabel: String = "",
    public val claimedMilestones: Set<Int> = emptySet(),
    public val toastKey: String? = null,
)

@HiltViewModel
public class DailyViewModel
    @Inject
    constructor(
        private val dailyChallengeRepository: DailyChallengeRepository,
        private val progressRepository: ProgressRepository,
        private val economyRepository: EconomyRepository,
        private val adsManager: AdsManager,
        private val analyticsTracker: AnalyticsTracker,
    ) : ViewModel() {
        private val mutableState = MutableStateFlow(DailyUiState())
        public val uiState: StateFlow<DailyUiState> = mutableState.asStateFlow()

        init {
            observeDailyData()
            refreshChallenge()
            startCountdownTicker()
        }

        private fun observeDailyData() {
            viewModelScope.launch {
                combine(
                    dailyChallengeRepository.observeResults(),
                    dailyChallengeRepository.observeStreak(),
                    dailyChallengeRepository.observePendingCount(),
                    progressRepository.observeInventory(),
                ) { results, streak, pendingCount, inventory ->
                    Quadruple(results, streak, pendingCount, inventory)
                }.collectLatest { (results, streak, pendingCount, inventory) ->
                    val currentDate = mutableState.value.dateUtc
                    val todayRow = results.firstOrNull { it.dateUtc == currentDate && !it.isFreezeBridged }
                    val month =
                        runCatching { YearMonth.parse(currentDate.take(7)) }
                            .getOrElse { YearMonth.now() }
                    val calendar = dailyChallengeRepository.getCalendarMonth(month)
                    val milestones =
                        ProgressRepository
                            .decodeCsv(inventory.claimedMilestonesCsv)
                            .mapNotNull { it.toIntOrNull() }
                            .toSet()
                    val monthLabelStr = formatMonthLabel(month)
                    mutableState.value =
                        mutableState.value.copy(
                            pendingCount = pendingCount,
                            currentStreak = streak.currentStreak,
                            bestStreak = streak.bestStreak,
                            streakShields = inventory.streakFreezes,
                            todayCompleted = todayRow != null,
                            todayScore = todayRow?.score,
                            todayRank = todayRow?.rank,
                            calendarDays = calendar,
                            monthLabel = monthLabelStr,
                            claimedMilestones = milestones,
                        )
                }
            }
        }

        public fun refreshChallenge() {
            viewModelScope.launch {
                mutableState.value = mutableState.value.copy(isLoading = true)
                val challenge = dailyChallengeRepository.getTodayChallenge()
                val msUntil = dailyChallengeRepository.msUntilNextUtcDay()
                val month = YearMonth.from(dailyChallengeRepository.currentServerUtcDate())
                val calendar = dailyChallengeRepository.getCalendarMonth(month)
                val preview =
                    ArrowBoardUiModel(
                        width = challenge.level.width,
                        height = challenge.level.height,
                        arrows =
                            challenge.level.arrows.mapIndexed { idx, arrow ->
                                ArrowRenderModel(
                                    id = arrow.id,
                                    cells = arrow.cells.map { ArrowRenderCell(it.x, it.y) },
                                    headDir = arrow.dir.toBoardDir(),
                                    colorIndex = idx,
                                )
                            },
                    )
                mutableState.value =
                    mutableState.value.copy(
                        isLoading = false,
                        dateUtc = challenge.dateUtc,
                        difficultyTag = challenge.difficultyTag,
                        parMoves = challenge.parMoves,
                        msRemaining = msUntil,
                        fromServer = challenge.fromServer,
                        previewBoard = preview,
                        calendarDays = calendar,
                        monthLabel = formatMonthLabel(month),
                    )
            }
        }

        public fun selectTab(tab: DailyTab) {
            mutableState.value = mutableState.value.copy(selectedTab = tab)
        }

        public fun onWatchAdForShield() {
            viewModelScope.launch {
                analyticsTracker.track(AnalyticsEvent.RewardedOffered(RewardedPlacement.STREAK_FREEZE.name))
                val outcome = adsManager.showRewarded(RewardedPlacement.STREAK_FREEZE)
                if (outcome.grantsReward) {
                    economyRepository.grantRewardedStreakFreeze()
                    showToast("shield_granted")
                } else {
                    showToast("ad_unavailable")
                }
            }
        }

        public fun onBuyShieldWithCoins() {
            viewModelScope.launch {
                when (economyRepository.buyStreakFreezeWithCoins()) {
                    is AppResult.Success -> showToast("shield_granted")
                    is AppResult.Error -> showToast("not_enough_coins")
                }
            }
        }

        private fun startCountdownTicker() {
            viewModelScope.launch {
                while (true) {
                    delay(COUNTDOWN_TICK_MS)
                    val next = (mutableState.value.msRemaining - COUNTDOWN_TICK_MS).coerceAtLeast(0L)
                    mutableState.value = mutableState.value.copy(msRemaining = next)
                }
            }
        }

        private fun showToast(key: String) {
            mutableState.value = mutableState.value.copy(toastKey = key)
            viewModelScope.launch {
                delay(TOAST_DURATION_MS)
                mutableState.value = mutableState.value.copy(toastKey = null)
            }
        }

        private fun formatMonthLabel(month: YearMonth): String {
            val name = month.month.name.lowercase()
            return "${name.replaceFirstChar { it.uppercase() }} ${month.year}"
        }

        private fun Dir.toBoardDir(): ArrowBoardDirection =
            when (this) {
                Dir.UP -> ArrowBoardDirection.UP
                Dir.DOWN -> ArrowBoardDirection.DOWN
                Dir.LEFT -> ArrowBoardDirection.LEFT
                Dir.RIGHT -> ArrowBoardDirection.RIGHT
            }
    }

private data class Quadruple<A, B, C, D>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D,
)
