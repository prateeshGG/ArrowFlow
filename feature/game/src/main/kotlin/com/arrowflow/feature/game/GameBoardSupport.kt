package com.arrowflow.feature.game

import com.arrowflow.core.ads.AdsManager
import com.arrowflow.core.ads.BannerSurface
import com.arrowflow.core.analytics.AnalyticsEvent
import com.arrowflow.core.analytics.AnalyticsTracker
import com.arrowflow.core.billing.EconomyRepository
import com.arrowflow.core.common.coroutines.DispatcherProvider
import com.arrowflow.core.common.result.AppResult
import com.arrowflow.core.data.repository.ActiveSessionRepository
import com.arrowflow.core.data.repository.DailyChallengeRepository
import com.arrowflow.core.data.repository.ProgressRepository
import com.arrowflow.core.data.repository.SessionMode
import com.arrowflow.core.designsystem.component.ArrowBoardDirection
import com.arrowflow.core.designsystem.component.ArrowBoardUiModel
import com.arrowflow.core.designsystem.component.ArrowRenderCell
import com.arrowflow.core.designsystem.component.ArrowRenderModel
import com.arrowflow.core.designsystem.component.ArrowVisualState
import com.arrowflow.core.engine.Cell
import com.arrowflow.core.engine.Dir
import com.arrowflow.core.engine.GameState
import com.arrowflow.core.engine.Level
import com.arrowflow.core.engine.ReplayResult
import com.arrowflow.core.engine.ReplayValidator
import com.arrowflow.core.engine.TapEvent
import com.arrowflow.core.levelgen.BakedLevelCatalog
import com.arrowflow.core.levelgen.LevelGenerator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

private const val PALETTE_SIZE = 6
private const val PREFETCH_COUNT = 3
private const val COINS_PER_STAR = 10

internal data class WinOutcomeSummary(
    val earnedStars: Int,
    val earnedCoins: Int,
    val mistakes: Int,
    val elapsedMs: Long,
    val dailyScore: Int? = null,
    val dailyRank: Int? = null,
    val showResultBanner: Boolean,
)

@Suppress("LongParameterList")
internal class GameWinProcessor(
    private val activeSessionRepository: ActiveSessionRepository,
    private val progressRepository: ProgressRepository,
    private val economyRepository: EconomyRepository,
    private val dailyChallengeRepository: DailyChallengeRepository,
    private val adsManager: AdsManager,
    private val analyticsTracker: AnalyticsTracker,
) {
    suspend fun processDailyWin(
        dailyDateUtc: String,
        state: GameState,
        sessionTaps: List<TapEvent>,
        parTimeMs: Long,
        stars: Int,
        elapsed: Long,
        isPayer: Boolean,
        isRankedDaily: Boolean = true,
    ): WinOutcomeSummary {
        activeSessionRepository.clearSession(SessionMode.DAILY)
        if (!isRankedDaily) {
            return WinOutcomeSummary(
                earnedStars = stars,
                earnedCoins = 0,
                mistakes = state.mistakes,
                elapsedMs = elapsed,
                dailyScore = null,
                dailyRank = null,
                showResultBanner = adsManager.bannerAllowed(BannerSurface.RESULT, isPayer),
            )
        }
        val replay =
            ReplayResult(
                won = true,
                lost = false,
                moves = state.moves,
                mistakes = state.mistakes,
                stars = stars,
                elapsedMs = elapsed,
                replayHash = ReplayValidator.replay(state.level, sessionTaps).replayHash,
            )
        val outcome =
            dailyChallengeRepository.submitDailyReplay(
                dateUtc = dailyDateUtc,
                taps = sessionTaps,
                replayResult = replay,
                parTimeMs = parTimeMs,
            )
        economyRepository.earnDailyBonusCoins(dailyDateUtc)
        val outcomeVal = (outcome as? AppResult.Success)?.value
        return WinOutcomeSummary(
            earnedStars = stars,
            earnedCoins = EconomyRepository.DAILY_COMPLETION_COINS,
            mistakes = state.mistakes,
            elapsedMs = elapsed,
            dailyScore = outcomeVal?.score,
            dailyRank = outcomeVal?.rank,
            showResultBanner = adsManager.bannerAllowed(BannerSurface.RESULT, isPayer),
        )
    }

    suspend fun processCampaignWin(
        levelIndex: Int,
        state: GameState,
        stars: Int,
        elapsed: Long,
        hintsUsedInLevel: Int,
        isPayer: Boolean,
    ): WinOutcomeSummary {
        activeSessionRepository.clearSession(SessionMode.CAMPAIGN)
        progressRepository.recordLevelWin(
            levelIndex = levelIndex,
            stars = stars,
            mistakes = state.mistakes,
            timeMs = elapsed,
            generatorVersion = state.level.meta.generatorVersion,
        )
        economyRepository.earnCoinsForLevelWin(levelIndex, stars)
        analyticsTracker.track(
            AnalyticsEvent.LevelWin(
                level = levelIndex,
                stars = stars,
                mistakes = state.mistakes,
                timeMs = elapsed,
                hints = hintsUsedInLevel,
            ),
        )
        return WinOutcomeSummary(
            earnedStars = stars,
            earnedCoins = stars * COINS_PER_STAR,
            mistakes = state.mistakes,
            elapsedMs = elapsed,
            showResultBanner = adsManager.bannerAllowed(BannerSurface.RESULT, isPayer),
        )
    }
}

internal class GameLevelCache(
    private val dispatchers: DispatcherProvider,
) {
    private val cache = ConcurrentHashMap<Int, Level>()

    suspend fun loadCampaignLevel(levelIndex: Int): Level {
        cache[levelIndex]?.let { return it }
        return withContext(dispatchers.default) {
            val loaded =
                if (levelIndex <= BakedLevelCatalog.BAKED_LEVEL_COUNT) {
                    BakedLevelCatalog.loadBakedLevels()[levelIndex - 1]
                } else {
                    LevelGenerator.generateCampaignLevel(levelIndex).level
                }
            cache[levelIndex] = loaded
            loaded
        }
    }

    fun prefetchNext(
        scope: CoroutineScope,
        currentIndex: Int,
    ) {
        scope.launch(dispatchers.default) {
            for (offset in 1..PREFETCH_COUNT) {
                val idx = currentIndex + offset
                if (!cache.containsKey(idx)) {
                    runCatching { loadCampaignLevel(idx) }
                }
            }
        }
    }
}

internal object GameBoardMapper {
    fun assignSixColors(level: Level): Map<Int, Int> {
        val owner = HashMap<Cell, Int>()
        level.arrows.forEach { arrow -> arrow.cells.forEach { owner[it] = arrow.id } }
        val adj = level.arrows.associate { it.id to LinkedHashSet<Int>() }
        for (arrow in level.arrows) {
            for (cell in arrow.cells) {
                for (dir in Dir.entries) {
                    val nid = owner[cell.step(dir)]
                    if (nid != null && nid != arrow.id) adj.getValue(arrow.id).add(nid)
                }
            }
        }
        val result = LinkedHashMap<Int, Int>(level.arrows.size)
        for (id in adj.entries.sortedByDescending { it.value.size }.map { it.key }) {
            val used = adj.getValue(id).mapNotNull { result[it] }.toSet()
            result[id] = (0 until PALETTE_SIZE).firstOrNull { it !in used } ?: 0
        }
        return result
    }

    fun toUiBoard(
        state: GameState,
        colorMap: Map<Int, Int>,
        escapingIds: Set<Int>,
        blockedArrowId: Int?,
        hintArrowId: Int?,
    ): ArrowBoardUiModel {
        val level = state.level
        val removedIds = state.snapshot().removedArrowIds.toSet()
        return ArrowBoardUiModel(
            width = level.width,
            height = level.height,
            arrows =
                level.arrows.mapIndexed { idx, arrow ->
                    val isRemoved = arrow.id in removedIds && arrow.id !in escapingIds
                    val visualState =
                        when {
                            isRemoved -> ArrowVisualState.REMOVED
                            arrow.id in escapingIds -> ArrowVisualState.ESCAPING
                            arrow.id == blockedArrowId -> ArrowVisualState.BLOCKED
                            arrow.id == hintArrowId -> ArrowVisualState.HINT
                            else -> ArrowVisualState.IDLE
                        }
                    ArrowRenderModel(
                        id = arrow.id,
                        cells = arrow.cells.map { ArrowRenderCell(it.x, it.y) },
                        headDir = arrow.dir.toBoardDir(),
                        colorIndex = colorMap[arrow.id] ?: (idx % PALETTE_SIZE),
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
