package com.arrowflow.server.domain

import com.arrowflow.core.common.time.TimeProvider
import com.arrowflow.server.config.ServerConfig
import com.arrowflow.server.persistence.DailyRepository
import com.arrowflow.server.persistence.FriendsRepository
import com.arrowflow.server.persistence.LeaderboardScope
import com.arrowflow.server.persistence.LeaderboardStore
import com.arrowflow.server.persistence.ProgressRepository
import com.arrowflow.server.persistence.UserRecord
import io.ktor.http.HttpStatusCode
import java.time.LocalDate

public class LeaderboardService(
    private val config: ServerConfig,
    private val timeProvider: TimeProvider,
    private val leaderboardStore: LeaderboardStore,
    private val friendsRepository: FriendsRepository,
    private val dailyRepository: DailyRepository,
    private val progressRepository: ProgressRepository,
) {
    public fun getDaily(
        callerUser: UserRecord,
        rawDate: String?,
        rawScope: String?,
        rawLimit: Int?,
        rawAround: String?,
    ): DailyLeaderboardResponse {
        ensureLeaderboardEnabled()
        val dateUtc =
            if (rawDate.isNullOrBlank()) {
                DailyChallengeService.currentUtcDate(timeProvider.nowEpochMs()).toString()
            } else {
                runCatching { LocalDate.parse(rawDate).toString() }.getOrElse {
                    throw ApiException(HttpStatusCode.BadRequest, "INVALID_DATE", "Invalid date: $rawDate", "date")
                }
            }
        val scope = parseScope(rawScope)
        val limit = parseLimit(rawLimit)
        val aroundMe = rawAround.equals("me", ignoreCase = true)
        val friendIds =
            if (scope == LeaderboardScope.FRIENDS) friendsRepository.getFriendIds(callerUser.id) else emptySet()

        val result =
            leaderboardStore.getDailyLeaderboard(
                dateUtc = dateUtc,
                scope = scope,
                callerUser = callerUser,
                friendIds = friendIds,
                limit = limit,
                aroundMe = aroundMe,
            )
        return DailyLeaderboardResponse(
            dateUtc = dateUtc,
            scope = scope.wireValue,
            entries = result.entries,
            myEntry = result.myEntry,
        )
    }

    public fun getAllTime(
        callerUser: UserRecord,
        rawScope: String?,
        rawLimit: Int?,
        rawAround: String?,
    ): AllTimeLeaderboardResponse {
        ensureLeaderboardEnabled()
        val scope = parseScope(rawScope)
        val limit = parseLimit(rawLimit)
        val aroundMe = rawAround.equals("me", ignoreCase = true)
        val friendIds =
            if (scope == LeaderboardScope.FRIENDS) friendsRepository.getFriendIds(callerUser.id) else emptySet()

        val result =
            leaderboardStore.getAllTimeLeaderboard(
                scope = scope,
                callerUser = callerUser,
                friendIds = friendIds,
                limit = limit,
                aroundMe = aroundMe,
            )
        return AllTimeLeaderboardResponse(
            scope = scope.wireValue,
            entries = result.entries,
            myEntry = result.myEntry,
        )
    }

    public fun rebuildFromPostgres() {
        val minDate =
            DailyChallengeService
                .currentUtcDate(timeProvider.nowEpochMs())
                .minusDays(REBUILD_DAYS_WINDOW)
                .toString()
        val dailyScores = dailyRepository.listAllPublicDailyScoresSince(minDate)
        val allTime = progressRepository.listPublicAllTimeRanks()
        leaderboardStore.rebuildFromPostgres(dailyScores, allTime)
    }

    private fun ensureLeaderboardEnabled() {
        if (config.leaderboardKillSwitch) {
            throw ApiException(
                HttpStatusCode.ServiceUnavailable,
                "FEATURE_DISABLED",
                "Leaderboards are temporarily disabled",
            )
        }
    }

    private fun parseScope(rawScope: String?): LeaderboardScope =
        LeaderboardScope.fromWire(rawScope)
            ?: throw ApiException(
                HttpStatusCode.BadRequest,
                "INVALID_SCOPE",
                "scope must be one of global, country, friends",
                field = "scope",
            )

    private fun parseLimit(rawLimit: Int?): Int {
        val limit = rawLimit ?: DEFAULT_LIMIT
        if (limit !in MIN_LIMIT..MAX_LIMIT) {
            throw ApiException(
                HttpStatusCode.BadRequest,
                "INVALID_REQUEST",
                "limit must be between $MIN_LIMIT and $MAX_LIMIT",
                field = "limit",
            )
        }
        return limit
    }

    public companion object {
        public const val DEFAULT_LIMIT: Int = 50
        public const val MIN_LIMIT: Int = 1
        public const val MAX_LIMIT: Int = 100
        private const val REBUILD_DAYS_WINDOW: Long = 35L
    }
}
