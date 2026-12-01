package com.arrowflow.server.persistence

import com.arrowflow.server.domain.InventoryDeltaDto
import com.arrowflow.server.domain.InventoryDto
import com.arrowflow.server.domain.LeaderboardEntryDto
import com.arrowflow.server.domain.StreakDto

public data class UserRecord(
    public val id: String,
    public val firebaseUid: String,
    public val displayName: String,
    public val avatarId: Int,
    public val country: String,
    public val friendCode: String,
    public val shadowBanned: Boolean,
    public val banned: Boolean,
    public val createdAtMs: Long,
    public val updatedAtMs: Long,
)

public data class DailyChallengeRecord(
    public val dateUtc: String,
    public val seed: Long,
    public val difficultyTag: String,
    public val generatorVersion: Int,
    public val parMoves: Int,
    public val parTimeMs: Long,
)

public data class DailyScoreRecord(
    public val dateUtc: String,
    public val userId: String,
    public val score: Int,
    public val mistakes: Int,
    public val moves: Int,
    public val stars: Int,
    public val timeMs: Long,
    public val replayHash: String,
    public val submittedAtMs: Long,
)

public data class DailySubmissionOutcome(
    public val alreadyRanked: Boolean,
    public val record: DailyScoreRecord,
    public val currentStreak: Int,
    public val totalStars: Int,
)

public enum class LeaderboardScope(
    public val wireValue: String,
) {
    GLOBAL("global"),
    COUNTRY("country"),
    FRIENDS("friends"),
    ;

    public companion object {
        public fun fromWire(raw: String?): LeaderboardScope? =
            when (raw?.lowercase()) {
                null, "", "global" -> GLOBAL
                "country" -> COUNTRY
                "friends" -> FRIENDS
                else -> null
            }
    }
}

public data class DailyScoreRankRow(
    public val dateUtc: String,
    public val userId: String,
    public val displayName: String,
    public val avatarId: Int,
    public val country: String,
    public val score: Int,
    public val submittedAtMs: Long,
)

public data class AllTimeRankRow(
    public val userId: String,
    public val displayName: String,
    public val avatarId: Int,
    public val country: String,
    public val totalStars: Int,
    public val updatedAtMs: Long,
)

public data class LeaderboardQueryResult(
    public val entries: List<LeaderboardEntryDto>,
    public val myEntry: LeaderboardEntryDto?,
)

public data class UserProgressRecord(
    public val maxLevel: Int,
    public val levelStars: Map<Int, Int>,
    public val inventory: InventoryDto,
    public val streak: StreakDto,
    public val totalStars: Int,
    public val removeAds: Boolean,
    public val starterPackOwned: Boolean,
)

public data class ProgressSyncOutcome(
    public val mergedMaxLevel: Int,
    public val mergedLevelStars: Map<Int, Int>,
    public val inventory: InventoryDto,
    public val totalStars: Int,
)

public enum class BillingState {
    PURCHASED,
    PENDING,
    VOIDED,
}

public data class PurchaseRecord(
    public val id: String,
    public val userId: String,
    public val productId: String,
    public val purchaseToken: String,
    public val state: BillingState,
    public val grantedAtMs: Long,
    public val updatedAtMs: Long,
)

public data class BillingApplyOutcome(
    public val verified: Boolean,
    public val state: BillingState,
    public val grantedEntitlements: List<String>,
    public val coinsGranted: Int,
)

public data class FriendRecord(
    public val userId: String,
    public val displayName: String,
    public val avatarId: Int,
    public val country: String,
    public val todayScore: Int?,
    public val totalStars: Int,
)

public interface UserRepository {
    public fun ensureUser(
        uid: String,
        nowMs: Long,
    ): UserRecord

    public fun findById(userId: String): UserRecord?

    public fun findByIds(userIds: Collection<String>): Map<String, UserRecord>

    public fun findByFriendCode(friendCode: String): UserRecord?

    public fun updateProfile(
        userId: String,
        displayName: String,
        avatarId: Int,
        country: String,
        nowMs: Long,
    ): UserRecord

    public fun markShadowBanned(
        userId: String,
        nowMs: Long,
    )

    public fun deleteUser(userId: String): Boolean
}

public interface DailyRepository {
    public fun getOrCreateChallenge(challenge: DailyChallengeRecord): DailyChallengeRecord

    public fun findChallenge(dateUtc: String): DailyChallengeRecord?

    public fun findUserScore(
        dateUtc: String,
        userId: String,
    ): DailyScoreRecord?

    public fun recordDailySubmission(
        score: DailyScoreRecord,
        nowMs: Long,
    ): DailySubmissionOutcome

    public fun listPublicDailyScores(
        dateUtc: String,
        countryFilter: String? = null,
        userIdsFilter: Set<String>? = null,
    ): List<DailyScoreRankRow>

    public fun listAllPublicDailyScoresSince(minDateUtc: String): List<DailyScoreRankRow>
}

public interface ProgressRepository {
    public fun getProgress(userId: String): UserProgressRecord

    public fun syncProgress(
        userId: String,
        maxLevel: Int,
        levelStars: Map<Int, Int>,
        inventoryDeltas: List<InventoryDeltaDto>,
        nowMs: Long,
    ): ProgressSyncOutcome

    public fun listPublicAllTimeRanks(
        countryFilter: String? = null,
        userIdsFilter: Set<String>? = null,
    ): List<AllTimeRankRow>
}

public interface BillingRepository {
    public fun findPurchaseByToken(purchaseToken: String): PurchaseRecord?

    public fun applyVerification(
        userId: String,
        productId: String,
        purchaseToken: String,
        newState: BillingState,
        nowMs: Long,
    ): BillingApplyOutcome
}

public interface FriendsRepository {
    public fun listFriends(
        userId: String,
        todayUtc: String,
    ): List<FriendRecord>

    public fun getFriendIds(userId: String): Set<String>

    public fun addFriendBidirectional(
        userId: String,
        friendId: String,
        nowMs: Long,
    ): Boolean

    public fun removeFriendBidirectional(
        userId: String,
        friendId: String,
    ): Boolean
}

public interface ReportRepository {
    public fun recordReport(
        reporterId: String,
        targetUserId: String,
        reason: String,
        nowMs: Long,
    ): Int
}

public interface LeaderboardStore {
    public fun recordDailyScore(
        dateUtc: String,
        userId: String,
        score: Int,
        submittedAtMs: Long,
    )

    public fun recordAllTimeStars(
        userId: String,
        totalStars: Int,
        updatedAtMs: Long,
    )

    public fun getDailyLeaderboard(
        dateUtc: String,
        scope: LeaderboardScope,
        callerUser: UserRecord,
        friendIds: Set<String>,
        limit: Int,
        aroundMe: Boolean,
    ): LeaderboardQueryResult

    public fun getAllTimeLeaderboard(
        scope: LeaderboardScope,
        callerUser: UserRecord,
        friendIds: Set<String>,
        limit: Int,
        aroundMe: Boolean,
    ): LeaderboardQueryResult

    public fun removeUser(userId: String)

    public fun invalidateReadCaches()

    public fun rebuildFromPostgres(
        dailyScores: List<DailyScoreRankRow>,
        allTimeRows: List<AllTimeRankRow>,
    )

    public fun isHealthy(): Boolean
}
