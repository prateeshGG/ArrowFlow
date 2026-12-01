package com.arrowflow.core.data.repository

import com.arrowflow.core.common.result.AppError
import com.arrowflow.core.data.local.db.ArrowFlowDatabase
import com.arrowflow.core.data.local.db.DailyChallengeEntity
import com.arrowflow.core.data.local.db.DailyDao
import com.arrowflow.core.data.local.db.InventoryDeltaEntity
import com.arrowflow.core.data.local.db.PendingSubmissionEntity
import com.arrowflow.core.data.local.db.StreakStateEntity
import com.arrowflow.core.levelgen.GeneratorConfig
import com.arrowflow.core.levelgen.LevelGenerator
import com.arrowflow.core.levelgen.SeedHasher
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.LocalDate
import kotlin.math.max

@Serializable
internal data class DailySubmissionRollbackSnapshot(
    val previousCurrentStreak: Int,
    val previousBestStreak: Int,
    val previousLastCompletedDateUtc: String?,
    val previousFreezesAvailable: Int,
    val consumedFreezes: Int,
    val bridgedDateUtc: String?,
    val awardedMilestones: List<Int>,
    val awardedDeltaIds: List<String>,
)

internal object DailyRollbackHelper {
    private const val LOCAL_OFFLINE_SALT: String = "arrowflow-offline-fallback"
    private const val MIN_PAR_TIME_MS: Long = 5_000L
    private const val THREE_STARS: Int = 3
    private val json =
        Json {
            encodeDefaults = true
            ignoreUnknownKeys = true
        }

    fun encodeSnapshot(snapshot: DailySubmissionRollbackSnapshot): String = json.encodeToString(snapshot)

    fun milestoneDeltaId(milestone: Int): String = "streak_milestone_hints:$milestone"

    fun milestoneReason(milestone: Int): String = "streak_milestone:$milestone"

    fun isTransientRetryableError(error: AppError): Boolean =
        when (error) {
            is AppError.Network,
            is AppError.RateLimited,
            is AppError.Server,
            is AppError.Unauthorized,
            -> true
            else -> false
        }

    fun starsFromMistakes(mistakes: Int): Int =
        when {
            mistakes <= 0 -> THREE_STARS
            mistakes == 1 -> 2
            else -> 1
        }

    fun generateLocalFallbackChallenge(
        dateUtc: String,
        fetchedAtServerMs: Long,
    ): DailyChallengeEntity {
        val parsedDate = LocalDate.parse(dateUtc)
        val (band, tag) = DailyChallengeRepository.scheduleForWeekday(parsedDate.dayOfWeek)
        val seed = SeedHasher.dailySeed(dateUtc, LOCAL_OFFLINE_SALT, 1)
        val generated =
            LevelGenerator.generateFromSeed(
                seed = seed,
                band = band,
                id = "daily-$dateUtc",
                config = GeneratorConfig(generatorVersion = 1),
            )
        val parMoves = generated.level.arrows.size
        val parTimeMs = max(MIN_PAR_TIME_MS, parMoves.toLong() * DailyChallengeRepository.msPerArrow(band))
        return DailyChallengeEntity(
            dateUtc = dateUtc,
            seed = seed,
            difficultyTag = tag,
            generatorVersion = 1,
            parMoves = parMoves,
            parTimeMs = parTimeMs,
            fetchedAtServerMs = fetchedAtServerMs,
        )
    }

    fun buildChallengeData(
        entity: DailyChallengeEntity,
        fromServer: Boolean,
    ): DailyChallengeData {
        val band = DailyChallengeRepository.bandFromDifficultyTag(entity.difficultyTag)
        val generated =
            LevelGenerator.generateFromSeed(
                seed = entity.seed,
                band = band,
                id = "daily-${entity.dateUtc}",
                config = GeneratorConfig(generatorVersion = entity.generatorVersion),
            )
        return DailyChallengeData(
            dateUtc = entity.dateUtc,
            seed = entity.seed,
            difficultyTag = entity.difficultyTag,
            generatorVersion = entity.generatorVersion,
            parMoves = entity.parMoves,
            parTimeMs = entity.parTimeMs,
            level = generated.level,
            fromServer = fromServer,
        )
    }

    suspend fun rollbackPendingSubmissionLocked(
        database: ArrowFlowDatabase,
        dailyDao: DailyDao,
        submission: PendingSubmissionEntity,
        nowMs: Long,
    ) {
        val rawSnapshot = submission.rollbackJson ?: return
        val snapshot =
            runCatching { json.decodeFromString<DailySubmissionRollbackSnapshot>(rawSnapshot) }.getOrNull()
                ?: return

        removeBridgedDayIfPresent(dailyDao, snapshot.bridgedDateUtc)
        rollbackInventoryAndDeltasLocked(database, submission.dateUtc, snapshot, nowMs)
        rollbackStreakLocked(dailyDao, submission.dateUtc, snapshot, nowMs)
    }

    private suspend fun removeBridgedDayIfPresent(
        dailyDao: DailyDao,
        bridgedDateUtc: String?,
    ) {
        if (bridgedDateUtc == null) return
        val bridged = dailyDao.getResult(bridgedDateUtc)
        if (bridged != null && bridged.isFreezeBridged) {
            dailyDao.deleteResult(bridgedDateUtc)
        }
    }

    private suspend fun rollbackInventoryAndDeltasLocked(
        database: ArrowFlowDatabase,
        dateUtc: String,
        snapshot: DailySubmissionRollbackSnapshot,
        nowMs: Long,
    ) {
        val inventoryDao = database.inventoryDao()
        val inventoryDeltaDao = database.inventoryDeltaDao()
        val current = inventoryDao.getInventory() ?: return

        val claimed =
            ProgressRepository
                .decodeCsv(current.claimedMilestonesCsv)
                .mapNotNull { it.toIntOrNull() }
                .toMutableSet()
        var hintsToDeduct = 0
        for (milestone in snapshot.awardedMilestones) {
            if (claimed.remove(milestone)) {
                hintsToDeduct += DailyChallengeRepository.milestoneHintReward(milestone)
            }
        }
        val updatedClaimedCsv = claimed.sorted().joinToString(",")
        inventoryDao.upsert(
            current.copy(
                streakFreezes = current.streakFreezes + snapshot.consumedFreezes,
                hints = (current.hints - hintsToDeduct).coerceAtLeast(0),
                claimedMilestonesCsv = updatedClaimedCsv,
                updatedAtMs = nowMs,
            ),
        )

        if (snapshot.awardedDeltaIds.isNotEmpty()) {
            val deltas = inventoryDeltaDao.getByIds(snapshot.awardedDeltaIds)
            val unsyncedIds = deltas.filter { !it.synced }.map { it.deltaId }
            if (unsyncedIds.isNotEmpty()) {
                inventoryDeltaDao.deleteByIds(unsyncedIds)
            }
            for (syncedDelta in deltas.filter { it.synced }) {
                inventoryDeltaDao.insert(
                    InventoryDeltaEntity(
                        deltaId = "${syncedDelta.deltaId}:revert:$dateUtc",
                        itemType = syncedDelta.itemType,
                        amount = -syncedDelta.amount,
                        reason = "revert:${syncedDelta.reason}",
                        createdAtMs = nowMs,
                        synced = false,
                    ),
                )
            }
        }
    }

    private suspend fun rollbackStreakLocked(
        dailyDao: DailyDao,
        dateUtc: String,
        snapshot: DailySubmissionRollbackSnapshot,
        nowMs: Long,
    ) {
        val current = dailyDao.getStreak() ?: return
        if (current.lastCompletedDateUtc == dateUtc) {
            dailyDao.upsertStreak(
                StreakStateEntity(
                    id = current.id,
                    currentStreak = snapshot.previousCurrentStreak,
                    bestStreak = snapshot.previousBestStreak,
                    lastCompletedDateUtc = snapshot.previousLastCompletedDateUtc,
                    freezesAvailable = snapshot.previousFreezesAvailable,
                    updatedAtMs = nowMs,
                ),
            )
        }
    }
}
