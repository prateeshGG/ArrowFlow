package com.arrowflow.server.domain

import com.arrowflow.core.common.time.TimeProvider
import com.arrowflow.server.persistence.LeaderboardStore
import com.arrowflow.server.persistence.ProgressRepository
import com.arrowflow.server.persistence.UserRecord

public class ProgressService(
    private val timeProvider: TimeProvider,
    private val progressRepository: ProgressRepository,
    private val leaderboardStore: LeaderboardStore,
) {
    public fun getProgress(user: UserRecord): ProgressGetResponse {
        val record = progressRepository.getProgress(user.id)
        return ProgressGetResponse(
            maxLevel = record.maxLevel,
            levelStars = record.levelStars,
            inventory = record.inventory,
            streak = record.streak,
        )
    }

    public fun syncProgress(
        user: UserRecord,
        request: ProgressSyncRequest,
    ): ProgressSyncResponse {
        require(request.maxLevel >= 0) { "maxLevel must be >= 0" }
        request.levelStars.forEach { (levelIdx, stars) ->
            require(levelIdx >= 1 && stars in 0..MAX_STARS_PER_LEVEL) {
                "Invalid levelStars entry ($levelIdx -> $stars)"
            }
        }
        request.inventoryDeltas.forEach { delta ->
            require(delta.deltaId.isNotBlank()) { "deltaId must not be blank" }
        }

        val nowMs = timeProvider.nowEpochMs()
        val outcome =
            progressRepository.syncProgress(
                userId = user.id,
                maxLevel = request.maxLevel,
                levelStars = request.levelStars,
                inventoryDeltas = request.inventoryDeltas,
                nowMs = nowMs,
            )
        if (!user.shadowBanned && !user.banned) {
            leaderboardStore.recordAllTimeStars(user.id, outcome.totalStars, nowMs)
        }
        return ProgressSyncResponse(
            mergedMaxLevel = outcome.mergedMaxLevel,
            mergedLevelStars = outcome.mergedLevelStars,
            inventory = outcome.inventory,
        )
    }

    private companion object {
        private const val MAX_STARS_PER_LEVEL: Int = 3
    }
}
