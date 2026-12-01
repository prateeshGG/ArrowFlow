package com.arrowflow.core.data.repository

import androidx.room.withTransaction
import com.arrowflow.core.analytics.AnalyticsEvent
import com.arrowflow.core.analytics.AnalyticsTracker
import com.arrowflow.core.common.coroutines.DispatcherProvider
import com.arrowflow.core.common.result.AppResult
import com.arrowflow.core.common.time.TimeProvider
import com.arrowflow.core.data.local.db.ArrowFlowDatabase
import com.arrowflow.core.data.local.db.DailyChallengeEntity
import com.arrowflow.core.data.local.db.DailyDao
import com.arrowflow.core.data.local.db.DailyResultEntity
import com.arrowflow.core.data.local.db.InventoryDao
import com.arrowflow.core.data.local.db.InventoryDeltaEntity
import com.arrowflow.core.data.local.db.InventoryEntity
import com.arrowflow.core.data.local.db.PendingSubmissionDao
import com.arrowflow.core.data.local.db.PendingSubmissionEntity
import com.arrowflow.core.data.local.db.StreakStateEntity
import com.arrowflow.core.data.local.security.LocalSecurityMetadataStore
import com.arrowflow.core.data.remote.ApiHttpException
import com.arrowflow.core.data.remote.ApiRequestExecutor
import com.arrowflow.core.data.remote.ArrowFlowApiClient
import com.arrowflow.core.data.remote.DailySubmitRequestDto
import com.arrowflow.core.data.remote.DailyTapDto
import com.arrowflow.core.engine.Level
import com.arrowflow.core.engine.ReplayResult
import com.arrowflow.core.engine.TapEvent
import com.arrowflow.core.levelgen.DifficultyBand
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

public data class DailyChallengeData(
    public val dateUtc: String,
    public val seed: Long,
    public val difficultyTag: String,
    public val generatorVersion: Int,
    public val parMoves: Int,
    public val parTimeMs: Long,
    public val level: Level,
    public val fromServer: Boolean,
)

public data class DailySubmissionOutcome(
    public val dateUtc: String,
    public val score: Int,
    public val rank: Int?,
    public val streak: Int,
    public val syncedOnline: Boolean,
    public val queuedOffline: Boolean,
    public val alreadyRanked: Boolean,
    public val unlockedMilestones: List<Int>,
)

public data class CalendarDayStatus(
    public val dateUtc: String,
    public val completed: Boolean,
    public val score: Int?,
    public val stars: Int?,
    public val status: String?,
    public val isFreezeBridged: Boolean,
)

@Suppress("LongParameterList")
@Singleton
public class DailyChallengeRepository
    @Inject
    constructor(
        private val database: ArrowFlowDatabase,
        private val dailyDao: DailyDao,
        private val pendingSubmissionDao: PendingSubmissionDao,
        private val inventoryDao: InventoryDao,
        private val apiClient: ArrowFlowApiClient,
        private val securityMetadataStore: LocalSecurityMetadataStore,
        private val dispatchers: DispatcherProvider,
        private val timeProvider: TimeProvider,
        private val analyticsTracker: AnalyticsTracker,
    ) {
        internal constructor(
            database: ArrowFlowDatabase,
            dailyDao: DailyDao,
            pendingSubmissionDao: PendingSubmissionDao,
            inventoryDao: InventoryDao,
            apiClient: ArrowFlowApiClient,
            securityMetadataStore: LocalSecurityMetadataStore,
            dispatchers: DispatcherProvider,
            timeProvider: TimeProvider,
        ) : this(
            database = database,
            dailyDao = dailyDao,
            pendingSubmissionDao = pendingSubmissionDao,
            inventoryDao = inventoryDao,
            apiClient = apiClient,
            securityMetadataStore = securityMetadataStore,
            dispatchers = dispatchers,
            timeProvider = timeProvider,
            analyticsTracker = NoOpAnalyticsTracker,
        )

        private val json =
            Json {
                encodeDefaults = true
                ignoreUnknownKeys = true
            }

        public fun observeResults(): Flow<List<DailyResultEntity>> = dailyDao.observeResults()

        public fun observeStreak(): Flow<StreakStateEntity> = dailyDao.observeStreak().map { it ?: StreakStateEntity() }

        public fun observePendingCount(): Flow<Int> = pendingSubmissionDao.observePendingCount()

        public suspend fun currentServerEpochMs(): Long = securityMetadataStore.currentServerEpochMs()

        public suspend fun currentServerUtcDate(): LocalDate =
            utcDateForEpochMs(securityMetadataStore.currentServerEpochMs())

        public suspend fun msUntilNextUtcDay(): Long {
            val now = securityMetadataStore.currentServerEpochMs()
            val today = utcDateForEpochMs(now)
            val nextMidnight = dayEndEpochMs(today)
            return (nextMidnight - now).coerceAtLeast(0L)
        }

        public suspend fun getTodayChallenge(): DailyChallengeData =
            withContext(dispatchers.io) {
                when (val remote = apiClient.getDailyToday()) {
                    is AppResult.Success -> {
                        val dto = remote.value
                        securityMetadataStore.recordServerClockAnchor(dto.serverTimeMs)
                        val entity =
                            DailyChallengeEntity(
                                dateUtc = dto.dateUtc,
                                seed = dto.seed,
                                difficultyTag = dto.difficultyTag,
                                generatorVersion = dto.generatorVersion,
                                parMoves = dto.parMoves,
                                parTimeMs = dto.parTimeMs,
                                fetchedAtServerMs = dto.serverTimeMs,
                            )
                        dailyDao.upsertChallenge(entity)
                        DailyRollbackHelper.buildChallengeData(entity, fromServer = true)
                    }
                    is AppResult.Error -> {
                        val serverDate = currentServerUtcDate().toString()
                        val cached = dailyDao.getChallenge(serverDate)
                        if (cached != null) {
                            DailyRollbackHelper.buildChallengeData(cached, fromServer = false)
                        } else {
                            val fallback =
                                DailyRollbackHelper.generateLocalFallbackChallenge(
                                    dateUtc = serverDate,
                                    fetchedAtServerMs = timeProvider.nowEpochMs(),
                                )
                            dailyDao.upsertChallenge(fallback)
                            DailyRollbackHelper.buildChallengeData(fallback, fromServer = false)
                        }
                    }
                }
            }

        public suspend fun submitDailyReplay(
            dateUtc: String,
            taps: List<TapEvent>,
            replayResult: ReplayResult,
            parTimeMs: Long,
        ): AppResult<DailySubmissionOutcome> =
            withContext(dispatchers.io) {
                require(replayResult.won && !replayResult.lost) { "Cannot submit non-winning daily replay" }
                val nowServerMs = currentServerEpochMs()
                val previewScore = computeScore(replayResult.mistakes, replayResult.elapsedMs, parTimeMs)
                val tapDtos = taps.map { DailyTapDto(tMs = it.tMs, arrowId = it.arrowId) }
                val request = DailySubmitRequestDto(dateUtc = dateUtc, taps = tapDtos)

                when (val remote = apiClient.submitDaily(request)) {
                    is AppResult.Success ->
                        commitOnlineSubmissionSuccess(
                            dateUtc = dateUtc,
                            previewScore = previewScore,
                            replayResult = replayResult,
                            resp = remote.value,
                            nowServerMs = nowServerMs,
                        )
                    is AppResult.Error ->
                        handleSubmitError(
                            dateUtc = dateUtc,
                            tapDtos = tapDtos,
                            previewScore = previewScore,
                            replayResult = replayResult,
                            error = remote,
                            nowServerMs = nowServerMs,
                        )
                }
            }

        public suspend fun getCalendarMonth(yearMonth: YearMonth): List<CalendarDayStatus> =
            withContext(dispatchers.io) {
                val resultsByDate = dailyDao.getAllResults().associateBy { it.dateUtc }
                (1..yearMonth.lengthOfMonth()).map { day ->
                    val dateStr = yearMonth.atDay(day).toString()
                    val row = resultsByDate[dateStr]
                    CalendarDayStatus(
                        dateUtc = dateStr,
                        completed = row != null && !row.isFreezeBridged,
                        score = row?.score?.takeIf { !row.isFreezeBridged },
                        stars = row?.stars?.takeIf { !row.isFreezeBridged },
                        status = row?.status,
                        isFreezeBridged = row?.isFreezeBridged ?: false,
                    )
                }
            }

        private data class MilestoneAwardResult(
            val milestones: List<Int>,
            val deltaIds: List<String>,
        )

        private data class LocalWinRecordResult(
            val streak: Int,
            val unlockedMilestones: List<Int>,
            val awardedDeltaIds: List<String>,
            val consumedFreezes: Int,
            val bridgedDateUtc: String?,
        )

        private data class StreakUpdateResult(
            val nextStreak: Int,
            val nextFreezes: Int,
            val bridgedDateUtc: String?,
        )

        private suspend fun commitOnlineSubmissionSuccess(
            dateUtc: String,
            previewScore: Int,
            replayResult: ReplayResult,
            resp: com.arrowflow.core.data.remote.DailySubmitResponseDto,
            nowServerMs: Long,
        ): AppResult<DailySubmissionOutcome> {
            val allUnlocked = mutableListOf<Int>()
            database.withTransaction {
                val localOutcome =
                    recordLocalWinAndStreakLocked(
                        dateUtc = dateUtc,
                        previewScore = previewScore,
                        replayResult = replayResult,
                        nowServerMs = nowServerMs,
                    )
                allUnlocked.addAll(localOutcome.unlockedMilestones)
                val serverMilestones = applyServerVerificationOverrideLocked(dateUtc, resp, nowServerMs)
                for (m in serverMilestones) {
                    if (m !in allUnlocked) {
                        allUnlocked.add(m)
                    }
                }
                val pendingForDate = pendingSubmissionDao.getPendingByDate(dateUtc)
                for (pending in pendingForDate) {
                    pendingSubmissionDao.upsert(pending.copy(status = STATUS_SYNCED))
                }
            }
            analyticsTracker.track(AnalyticsEvent.DailySubmit(score = resp.score, rank = resp.rank))
            analyticsTracker.track(AnalyticsEvent.StreakUpdate(streak = resp.streak))
            return AppResult.Success(
                DailySubmissionOutcome(
                    dateUtc = dateUtc,
                    score = resp.score,
                    rank = resp.rank,
                    streak = resp.streak,
                    syncedOnline = true,
                    queuedOffline = false,
                    alreadyRanked = resp.alreadyRanked,
                    unlockedMilestones = allUnlocked,
                ),
            )
        }

        private suspend fun recordLocalWinAndStreakLocked(
            dateUtc: String,
            previewScore: Int,
            replayResult: ReplayResult,
            nowServerMs: Long,
        ): LocalWinRecordResult {
            val existing = dailyDao.getResult(dateUtc)
            val alreadyCounted = existing != null && !existing.isFreezeBridged
            if (existing == null || existing.isFreezeBridged) {
                dailyDao.upsertResult(
                    DailyResultEntity(
                        dateUtc = dateUtc,
                        score = previewScore,
                        rank = existing?.rank,
                        mistakes = replayResult.mistakes,
                        moves = replayResult.moves,
                        stars = replayResult.stars,
                        timeMs = replayResult.elapsedMs,
                        status = DailyResultEntity.STATUS_LOCAL_PENDING,
                        replayHash = replayResult.replayHash,
                        syncedAtMs = null,
                        alreadyRanked = false,
                        isFreezeBridged = false,
                    ),
                )
            }

            val currentStreakState = dailyDao.getStreak() ?: StreakStateEntity(updatedAtMs = nowServerMs)
            val inventory = inventoryDao.getInventory() ?: InventoryEntity(updatedAtMs = nowServerMs)
            if (alreadyCounted) {
                return LocalWinRecordResult(
                    streak = currentStreakState.currentStreak,
                    unlockedMilestones = emptyList(),
                    awardedDeltaIds = emptyList(),
                    consumedFreezes = 0,
                    bridgedDateUtc = null,
                )
            }
            val streakUpdate =
                updateStreakLocked(
                    state = currentStreakState,
                    freezesAvailable = inventory.streakFreezes,
                    submittedDateUtc = dateUtc,
                    nowMs = nowServerMs,
                )
            val consumedFreezes = (inventory.streakFreezes - streakUpdate.nextFreezes).coerceAtLeast(0)
            if (streakUpdate.nextFreezes != inventory.streakFreezes) {
                inventoryDao.upsert(
                    inventory.copy(streakFreezes = streakUpdate.nextFreezes, updatedAtMs = nowServerMs),
                )
            }
            val milestoneAward = awardEligibleMilestonesLocked(streakUpdate.nextStreak, nowServerMs)
            return LocalWinRecordResult(
                streak = streakUpdate.nextStreak,
                unlockedMilestones = milestoneAward.milestones,
                awardedDeltaIds = milestoneAward.deltaIds,
                consumedFreezes = consumedFreezes,
                bridgedDateUtc = streakUpdate.bridgedDateUtc,
            )
        }

        private suspend fun updateStreakLocked(
            state: StreakStateEntity,
            freezesAvailable: Int,
            submittedDateUtc: String,
            nowMs: Long,
        ): StreakUpdateResult {
            val submitted = LocalDate.parse(submittedDateUtc)
            val lastStr = state.lastCompletedDateUtc
            if (lastStr.isNullOrBlank()) {
                val updated =
                    state.copy(
                        currentStreak = 1,
                        bestStreak = maxOf(state.bestStreak, 1),
                        lastCompletedDateUtc = submittedDateUtc,
                        freezesAvailable = freezesAvailable,
                        updatedAtMs = nowMs,
                    )
                dailyDao.upsertStreak(updated)
                return StreakUpdateResult(1, freezesAvailable, bridgedDateUtc = null)
            }
            val lastDate = LocalDate.parse(lastStr)
            val gapDays = ChronoUnit.DAYS.between(lastDate, submitted)
            var nextStreak = state.currentStreak
            var nextFreezes = freezesAvailable
            var nextLastDate = lastStr
            var bridgedDate: String? = null
            when {
                gapDays == 0L -> Unit
                gapDays == 1L -> {
                    nextStreak += 1
                    nextLastDate = submittedDateUtc
                }
                gapDays == 2L && freezesAvailable > 0 -> {
                    nextStreak += 1
                    nextFreezes -= 1
                    nextLastDate = submittedDateUtc
                    bridgedDate = lastDate.plusDays(1).toString()
                    dailyDao.upsertResult(
                        DailyResultEntity(
                            dateUtc = bridgedDate,
                            status = DailyResultEntity.STATUS_VERIFIED,
                            isFreezeBridged = true,
                            syncedAtMs = nowMs,
                        ),
                    )
                }
                gapDays > 0L -> {
                    nextStreak = 1
                    nextLastDate = submittedDateUtc
                }
                else -> Unit
            }
            dailyDao.upsertStreak(
                state.copy(
                    currentStreak = nextStreak,
                    bestStreak = maxOf(state.bestStreak, nextStreak),
                    lastCompletedDateUtc = nextLastDate,
                    freezesAvailable = nextFreezes,
                    updatedAtMs = nowMs,
                ),
            )
            return StreakUpdateResult(nextStreak, nextFreezes, bridgedDate)
        }

        private suspend fun awardEligibleMilestonesLocked(
            streak: Int,
            nowMs: Long,
        ): MilestoneAwardResult {
            val currentInventory = inventoryDao.getInventory() ?: InventoryEntity(updatedAtMs = nowMs)
            val claimed =
                ProgressRepository
                    .decodeCsv(currentInventory.claimedMilestonesCsv)
                    .mapNotNull { it.toIntOrNull() }
                    .toMutableSet()
            val newlyUnlocked = MILESTONE_DAYS.filter { milestone -> streak >= milestone && milestone !in claimed }
            if (newlyUnlocked.isEmpty()) {
                return MilestoneAwardResult(emptyList(), emptyList())
            }
            val inventoryDeltaDao = database.inventoryDeltaDao()
            var bonusHints = 0
            val insertedDeltaIds = mutableListOf<String>()
            for (milestone in newlyUnlocked) {
                val rewardHints = milestoneHintReward(milestone)
                claimed.add(milestone)
                bonusHints += rewardHints
                val baseDeltaId = DailyRollbackHelper.milestoneDeltaId(milestone)
                val deltaId =
                    if (inventoryDeltaDao.getByIds(listOf(baseDeltaId)).isEmpty()) {
                        baseDeltaId
                    } else {
                        "$baseDeltaId:reclaim:${UUID.randomUUID()}"
                    }
                insertedDeltaIds.add(deltaId)
                inventoryDeltaDao.insert(
                    InventoryDeltaEntity(
                        deltaId = deltaId,
                        itemType = ProgressRepository.ITEM_HINTS,
                        amount = rewardHints,
                        reason = DailyRollbackHelper.milestoneReason(milestone),
                        createdAtMs = nowMs,
                        synced = false,
                    ),
                )
            }
            val sortedCsv = claimed.sorted().joinToString(",")
            inventoryDao.upsert(
                currentInventory.copy(
                    hints = currentInventory.hints + bonusHints,
                    claimedMilestonesCsv = sortedCsv,
                    updatedAtMs = nowMs,
                ),
            )
            return MilestoneAwardResult(newlyUnlocked, insertedDeltaIds)
        }

        private suspend fun applyServerVerificationOverrideLocked(
            dateUtc: String,
            resp: com.arrowflow.core.data.remote.DailySubmitResponseDto,
            nowServerMs: Long,
        ): List<Int> {
            val existing = dailyDao.getResult(dateUtc)
            dailyDao.upsertResult(
                DailyResultEntity(
                    dateUtc = dateUtc,
                    score = resp.score,
                    rank = resp.rank,
                    mistakes = resp.mistakes,
                    moves = resp.moves,
                    stars = existing?.stars ?: DailyRollbackHelper.starsFromMistakes(resp.mistakes),
                    timeMs = resp.timeMs,
                    status = DailyResultEntity.STATUS_VERIFIED,
                    replayHash = resp.replayHash,
                    syncedAtMs = nowServerMs,
                    alreadyRanked = resp.alreadyRanked,
                    isFreezeBridged = false,
                ),
            )
            val streak = dailyDao.getStreak() ?: StreakStateEntity(updatedAtMs = nowServerMs)
            val authoritativeStreak = maxOf(streak.currentStreak, resp.streak)
            dailyDao.upsertStreak(
                streak.copy(
                    currentStreak = authoritativeStreak,
                    bestStreak = maxOf(streak.bestStreak, authoritativeStreak),
                    updatedAtMs = nowServerMs,
                ),
            )
            return awardEligibleMilestonesLocked(authoritativeStreak, nowServerMs).milestones
        }

        private suspend fun handleSubmitError(
            dateUtc: String,
            tapDtos: List<DailyTapDto>,
            previewScore: Int,
            replayResult: ReplayResult,
            error: AppResult.Error,
            nowServerMs: Long,
        ): AppResult<DailySubmissionOutcome> {
            val httpCause = error.cause as? ApiHttpException
            val isExpired = httpCause?.errorCode == ApiRequestExecutor.CODE_SUBMISSION_WINDOW_EXPIRED
            val isReplayRejected =
                httpCause?.errorCode?.startsWith(ApiRequestExecutor.REPLAY_ERROR_PREFIX) == true ||
                    httpCause?.statusCode == HTTP_UNPROCESSABLE
            if (isExpired || isReplayRejected) {
                recordTerminalRejection(dateUtc, previewScore, replayResult, isExpired, httpCause, nowServerMs)
                return error
            }

            if (DailyRollbackHelper.isTransientRetryableError(error.error)) {
                return queueOfflineSubmission(
                    dateUtc = dateUtc,
                    tapDtos = tapDtos,
                    previewScore = previewScore,
                    replayResult = replayResult,
                    errorCode = httpCause?.errorCode,
                    nowServerMs = nowServerMs,
                )
            }
            return error
        }

        private suspend fun recordTerminalRejection(
            dateUtc: String,
            previewScore: Int,
            replayResult: ReplayResult,
            isExpired: Boolean,
            httpCause: ApiHttpException?,
            nowServerMs: Long,
        ) {
            val terminalDailyStatus =
                if (isExpired) DailyResultEntity.STATUS_EXPIRED else DailyResultEntity.STATUS_REJECTED
            val terminalPendingStatus =
                if (isExpired) {
                    PendingSubmissionEntity.STATUS_EXPIRED
                } else {
                    PendingSubmissionEntity.STATUS_FAILED_TERMINAL
                }
            database.withTransaction {
                val pendingForDate = pendingSubmissionDao.getPendingByDate(dateUtc)
                for (pending in pendingForDate) {
                    DailyRollbackHelper.rollbackPendingSubmissionLocked(database, dailyDao, pending, nowServerMs)
                    pendingSubmissionDao.upsert(
                        pending.copy(
                            status = terminalPendingStatus,
                            lastErrorCode = httpCause?.errorCode,
                        ),
                    )
                }
                val existing = dailyDao.getResult(dateUtc)
                if (existing?.status != DailyResultEntity.STATUS_VERIFIED) {
                    val updatedResult =
                        if (existing != null && !existing.isFreezeBridged) {
                            existing.copy(status = terminalDailyStatus)
                        } else {
                            DailyResultEntity(
                                dateUtc = dateUtc,
                                score = previewScore,
                                rank = null,
                                mistakes = replayResult.mistakes,
                                moves = replayResult.moves,
                                stars = replayResult.stars,
                                timeMs = replayResult.elapsedMs,
                                status = terminalDailyStatus,
                                replayHash = replayResult.replayHash,
                                syncedAtMs = null,
                                alreadyRanked = false,
                                isFreezeBridged = false,
                            )
                        }
                    dailyDao.upsertResult(updatedResult)
                }
            }
        }

        private suspend fun queueOfflineSubmission(
            dateUtc: String,
            tapDtos: List<DailyTapDto>,
            previewScore: Int,
            replayResult: ReplayResult,
            errorCode: String?,
            nowServerMs: Long,
        ): AppResult<DailySubmissionOutcome> {
            var localStreak = 0
            var unlockedMilestones: List<Int> = emptyList()
            var newlyQueued = false
            database.withTransaction {
                val existingPending = pendingSubmissionDao.getPendingByDate(dateUtc)
                if (existingPending.isNotEmpty()) {
                    localStreak = dailyDao.getStreak()?.currentStreak ?: 0
                } else {
                    newlyQueued = true
                    val prevStreak = dailyDao.getStreak()
                    val prevInventory = inventoryDao.getInventory()
                    val outcome =
                        recordLocalWinAndStreakLocked(
                            dateUtc = dateUtc,
                            previewScore = previewScore,
                            replayResult = replayResult,
                            nowServerMs = nowServerMs,
                        )
                    localStreak = outcome.streak
                    unlockedMilestones = outcome.unlockedMilestones
                    val rollbackSnapshot =
                        DailySubmissionRollbackSnapshot(
                            previousCurrentStreak = prevStreak?.currentStreak ?: 0,
                            previousBestStreak = prevStreak?.bestStreak ?: 0,
                            previousLastCompletedDateUtc = prevStreak?.lastCompletedDateUtc,
                            previousFreezesAvailable =
                                prevStreak?.freezesAvailable ?: (prevInventory?.streakFreezes ?: 0),
                            consumedFreezes = outcome.consumedFreezes,
                            bridgedDateUtc = outcome.bridgedDateUtc,
                            awardedMilestones = outcome.unlockedMilestones,
                            awardedDeltaIds = outcome.awardedDeltaIds,
                        )
                    pendingSubmissionDao.upsert(
                        PendingSubmissionEntity(
                            id = UUID.randomUUID().toString(),
                            dateUtc = dateUtc,
                            tapsJson = json.encodeToString(tapDtos),
                            integrityToken = null,
                            createdAtMs = nowServerMs,
                            dayEndEpochMs = dayEndEpochMs(LocalDate.parse(dateUtc)),
                            attempts = 0,
                            status = PendingSubmissionEntity.STATUS_PENDING,
                            lastErrorCode = errorCode,
                            nextRetryAtMs = nowServerMs,
                            rollbackJson = DailyRollbackHelper.encodeSnapshot(rollbackSnapshot),
                        ),
                    )
                }
            }
            if (newlyQueued) {
                analyticsTracker.track(AnalyticsEvent.StreakUpdate(streak = localStreak))
            }
            return AppResult.Success(
                DailySubmissionOutcome(
                    dateUtc = dateUtc,
                    score = previewScore,
                    rank = null,
                    streak = localStreak,
                    syncedOnline = false,
                    queuedOffline = true,
                    alreadyRanked = false,
                    unlockedMilestones = unlockedMilestones,
                ),
            )
        }

        private object NoOpAnalyticsTracker : AnalyticsTracker {
            override fun track(event: AnalyticsEvent): Unit = Unit
        }

        public companion object {
            public val MILESTONE_DAYS: List<Int> = listOf(3, 7, 14, 30, 100)
            public const val GRACE_WINDOW_MS: Long = 86_400_000L
            private const val STATUS_SYNCED: String = "SYNCED"
            private const val HTTP_UNPROCESSABLE: Int = 422
            private const val MILESTONE_3: Int = 3
            private const val MILESTONE_7: Int = 7
            private const val MILESTONE_14: Int = 14
            private const val MILESTONE_30: Int = 30
            private const val MILESTONE_100_HINTS: Int = 10
            private const val BASE_SCORE: Int = 1_000
            private const val MISTAKE_PENALTY: Int = 40
            private const val MAX_TIME_PENALTY: Int = 400
            private const val PERFECT_BONUS: Int = 150
            private const val PERCENT_SCALE: Double = 100.0
            private const val MS_PER_ARROW_EASY: Long = 1_500L
            private const val MS_PER_ARROW_MEDIUM: Long = 1_800L
            private const val MS_PER_ARROW_HARD: Long = 2_200L
            private const val MS_PER_ARROW_EXPERT: Long = 2_600L

            internal fun milestoneHintReward(milestone: Int): Int =
                when (milestone) {
                    MILESTONE_3 -> 1
                    MILESTONE_7 -> 2
                    MILESTONE_14 -> 3
                    MILESTONE_30 -> 5
                    else -> MILESTONE_100_HINTS
                }

            public fun utcDateForEpochMs(epochMs: Long): LocalDate =
                Instant.ofEpochMilli(epochMs).atOffset(ZoneOffset.UTC).toLocalDate()

            public fun dayEndEpochMs(date: LocalDate): Long =
                date
                    .plusDays(1)
                    .atStartOfDay(ZoneOffset.UTC)
                    .toInstant()
                    .toEpochMilli()

            public fun scheduleForWeekday(dayOfWeek: DayOfWeek): Pair<DifficultyBand, String> =
                when (dayOfWeek) {
                    DayOfWeek.MONDAY -> DifficultyBand.EASY to "EASY"
                    DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY -> DifficultyBand.MEDIUM to "MEDIUM"
                    DayOfWeek.THURSDAY, DayOfWeek.FRIDAY -> DifficultyBand.HARD to "HARD"
                    DayOfWeek.SATURDAY -> DifficultyBand.EXPERT to "EXPERT"
                    DayOfWeek.SUNDAY -> DifficultyBand.EXPERT to "EXPERT_SHOWCASE"
                }

            public fun bandFromDifficultyTag(tag: String): DifficultyBand =
                when (tag.uppercase()) {
                    "TUTORIAL" -> DifficultyBand.TUTORIAL
                    "EASY" -> DifficultyBand.EASY
                    "MEDIUM" -> DifficultyBand.MEDIUM
                    "HARD" -> DifficultyBand.HARD
                    "EXPERT", "EXPERT_SHOWCASE", "SHOWCASE" -> DifficultyBand.EXPERT
                    else -> DifficultyBand.MEDIUM
                }

            public fun msPerArrow(band: DifficultyBand): Long =
                when (band) {
                    DifficultyBand.TUTORIAL, DifficultyBand.EASY -> MS_PER_ARROW_EASY
                    DifficultyBand.MEDIUM -> MS_PER_ARROW_MEDIUM
                    DifficultyBand.HARD -> MS_PER_ARROW_HARD
                    DifficultyBand.EXPERT -> MS_PER_ARROW_EXPERT
                }

            public fun computeScore(
                mistakes: Int,
                timeMs: Long,
                parTimeMs: Long,
            ): Int {
                val safePar = parTimeMs.coerceAtLeast(1L)
                val rawRatio = ((timeMs - safePar).toDouble() / safePar.toDouble()) * PERCENT_SCALE
                val timePenalty = min(MAX_TIME_PENALTY, max(0, floor(rawRatio).toInt()))
                val perfectBonus = if (mistakes == 0) PERFECT_BONUS else 0
                return (BASE_SCORE - MISTAKE_PENALTY * mistakes - timePenalty + perfectBonus).coerceAtLeast(0)
            }
        }
    }
