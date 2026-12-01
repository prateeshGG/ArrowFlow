package com.arrowflow.core.data.local.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "progress")
public data class ProgressEntity(
    @PrimaryKey
    @ColumnInfo(name = "level_index")
    public val levelIndex: Int,
    @ColumnInfo(name = "best_stars")
    public val bestStars: Int,
    @ColumnInfo(name = "best_mistakes")
    public val bestMistakes: Int = 0,
    @ColumnInfo(name = "best_time_ms")
    public val bestTimeMs: Long = 0L,
    @ColumnInfo(name = "completed_at_ms")
    public val completedAtMs: Long = 0L,
    @ColumnInfo(name = "generator_version")
    public val generatorVersion: Int = 1,
    @ColumnInfo(name = "dirty")
    public val dirty: Boolean = true,
    @ColumnInfo(name = "last_synced_at_ms")
    public val lastSyncedAtMs: Long? = null,
)

@Entity(tableName = "inventory")
public data class InventoryEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    public val id: Int = SINGLETON_ROW_ID,
    @ColumnInfo(name = "coins")
    public val coins: Int = 0,
    @ColumnInfo(name = "hints")
    public val hints: Int = DEFAULT_HINTS,
    @ColumnInfo(name = "undos")
    public val undos: Int = DEFAULT_UNDOS,
    @ColumnInfo(name = "lives")
    public val lives: Int = DEFAULT_LIVES,
    @ColumnInfo(name = "streak_freezes")
    public val streakFreezes: Int = 0,
    @ColumnInfo(name = "unlocked_themes_csv")
    public val unlockedThemesCsv: String = DEFAULT_THEME,
    @ColumnInfo(name = "selected_theme")
    public val selectedTheme: String = DEFAULT_THEME,
    @ColumnInfo(name = "remove_ads")
    public val removeAds: Boolean = false,
    @ColumnInfo(name = "starter_pack_owned")
    public val starterPackOwned: Boolean = false,
    @ColumnInfo(name = "max_level")
    public val maxLevel: Int = 1,
    @ColumnInfo(name = "claimed_milestones_csv")
    public val claimedMilestonesCsv: String = "",
    @ColumnInfo(name = "updated_at_ms")
    public val updatedAtMs: Long = 0L,
) {
    public companion object {
        public const val SINGLETON_ROW_ID: Int = 1
        public const val DEFAULT_HINTS: Int = 3
        public const val DEFAULT_UNDOS: Int = 3
        public const val DEFAULT_LIVES: Int = 3
        public const val DEFAULT_THEME: String = "default"
    }
}

@Entity(
    tableName = "inventory_deltas",
    indices = [Index(value = ["synced", "created_at_ms"])],
)
public data class InventoryDeltaEntity(
    @PrimaryKey
    @ColumnInfo(name = "delta_id")
    public val deltaId: String,
    @ColumnInfo(name = "item_type")
    public val itemType: String,
    @ColumnInfo(name = "amount")
    public val amount: Int,
    @ColumnInfo(name = "reason")
    public val reason: String,
    @ColumnInfo(name = "created_at_ms")
    public val createdAtMs: Long,
    @ColumnInfo(name = "synced")
    public val synced: Boolean = false,
)

@Entity(tableName = "daily_challenges")
public data class DailyChallengeEntity(
    @PrimaryKey
    @ColumnInfo(name = "date_utc")
    public val dateUtc: String,
    @ColumnInfo(name = "seed")
    public val seed: Long,
    @ColumnInfo(name = "difficulty_tag")
    public val difficultyTag: String,
    @ColumnInfo(name = "generator_version")
    public val generatorVersion: Int = 1,
    @ColumnInfo(name = "par_moves")
    public val parMoves: Int = 0,
    @ColumnInfo(name = "par_time_ms")
    public val parTimeMs: Long = 0L,
    @ColumnInfo(name = "fetched_at_server_ms")
    public val fetchedAtServerMs: Long = 0L,
)

@Entity(tableName = "daily_results")
public data class DailyResultEntity(
    @PrimaryKey
    @ColumnInfo(name = "date_utc")
    public val dateUtc: String,
    @ColumnInfo(name = "score")
    public val score: Int = 0,
    @ColumnInfo(name = "rank")
    public val rank: Int? = null,
    @ColumnInfo(name = "mistakes")
    public val mistakes: Int = 0,
    @ColumnInfo(name = "moves")
    public val moves: Int = 0,
    @ColumnInfo(name = "stars")
    public val stars: Int = 0,
    @ColumnInfo(name = "time_ms")
    public val timeMs: Long = 0L,
    @ColumnInfo(name = "status")
    public val status: String = STATUS_LOCAL_PENDING,
    @ColumnInfo(name = "replay_hash")
    public val replayHash: String = "",
    @ColumnInfo(name = "synced_at_ms")
    public val syncedAtMs: Long? = null,
    @ColumnInfo(name = "already_ranked")
    public val alreadyRanked: Boolean = false,
    @ColumnInfo(name = "is_freeze_bridged")
    public val isFreezeBridged: Boolean = false,
) {
    public companion object {
        public const val STATUS_LOCAL_PENDING: String = "LOCAL_PENDING"
        public const val STATUS_VERIFIED: String = "VERIFIED"
        public const val STATUS_EXPIRED: String = "EXPIRED"
        public const val STATUS_REJECTED: String = "REJECTED"
    }
}

@Entity(
    tableName = "pending_submissions",
    indices = [Index(value = ["status", "next_retry_at_ms"])],
)
public data class PendingSubmissionEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    public val id: String,
    @ColumnInfo(name = "date_utc")
    public val dateUtc: String,
    @ColumnInfo(name = "taps_json")
    public val tapsJson: String,
    @ColumnInfo(name = "integrity_token")
    public val integrityToken: String? = null,
    @ColumnInfo(name = "created_at_ms")
    public val createdAtMs: Long = 0L,
    @ColumnInfo(name = "day_end_epoch_ms")
    public val dayEndEpochMs: Long = 0L,
    @ColumnInfo(name = "attempts")
    public val attempts: Int = 0,
    @ColumnInfo(name = "status")
    public val status: String = STATUS_PENDING,
    @ColumnInfo(name = "last_error_code")
    public val lastErrorCode: String? = null,
    @ColumnInfo(name = "next_retry_at_ms")
    public val nextRetryAtMs: Long = 0L,
    @ColumnInfo(name = "rollback_json")
    public val rollbackJson: String? = null,
) {
    public companion object {
        public const val STATUS_PENDING: String = "PENDING"
        public const val STATUS_FAILED_TERMINAL: String = "FAILED_TERMINAL"
        public const val STATUS_EXPIRED: String = "EXPIRED"
    }
}

@Entity(tableName = "active_session")
public data class ActiveSessionEntity(
    @PrimaryKey
    @ColumnInfo(name = "session_key")
    public val sessionKey: String,
    @ColumnInfo(name = "mode")
    public val mode: String = MODE_CAMPAIGN,
    @ColumnInfo(name = "level_id")
    public val levelId: String = "",
    @ColumnInfo(name = "level_index")
    public val levelIndex: Int? = null,
    @ColumnInfo(name = "daily_date_utc")
    public val dailyDateUtc: String? = null,
    @ColumnInfo(name = "seed")
    public val seed: Long = 0L,
    @ColumnInfo(name = "generator_version")
    public val generatorVersion: Int = 1,
    @ColumnInfo(name = "snapshot_json")
    public val snapshotJson: String = "",
    @ColumnInfo(name = "taps_json")
    public val tapsJson: String = "[]",
    @ColumnInfo(name = "elapsed_ms")
    public val elapsedMs: Long = 0L,
    @ColumnInfo(name = "is_ranked_attempt")
    public val isRankedAttempt: Boolean = true,
    @ColumnInfo(name = "updated_at_ms")
    public val updatedAtMs: Long = 0L,
) {
    public companion object {
        public const val KEY_CAMPAIGN: String = "campaign"
        public const val KEY_DAILY: String = "daily"
        public const val MODE_CAMPAIGN: String = "CAMPAIGN"
        public const val MODE_DAILY: String = "DAILY"
    }
}

@Entity(tableName = "streak_state")
public data class StreakStateEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    public val id: Int = InventoryEntity.SINGLETON_ROW_ID,
    @ColumnInfo(name = "current_streak")
    public val currentStreak: Int = 0,
    @ColumnInfo(name = "best_streak")
    public val bestStreak: Int = 0,
    @ColumnInfo(name = "last_completed_date_utc")
    public val lastCompletedDateUtc: String? = null,
    @ColumnInfo(name = "freezes_available")
    public val freezesAvailable: Int = 0,
    @ColumnInfo(name = "updated_at_ms")
    public val updatedAtMs: Long = 0L,
)

@Entity(tableName = "friends_cache")
public data class FriendCacheEntity(
    @PrimaryKey
    @ColumnInfo(name = "user_id")
    public val userId: String,
    @ColumnInfo(name = "display_name")
    public val displayName: String,
    @ColumnInfo(name = "avatar_id")
    public val avatarId: Int = 0,
    @ColumnInfo(name = "country")
    public val country: String = "",
    @ColumnInfo(name = "today_score")
    public val todayScore: Int? = null,
    @ColumnInfo(name = "total_stars")
    public val totalStars: Int = 0,
    @ColumnInfo(name = "cached_at_ms")
    public val cachedAtMs: Long = 0L,
)

@Entity(tableName = "profile_cache")
public data class ProfileCacheEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    public val id: Int = InventoryEntity.SINGLETON_ROW_ID,
    @ColumnInfo(name = "user_id")
    public val userId: String = "",
    @ColumnInfo(name = "display_name")
    public val displayName: String = "",
    @ColumnInfo(name = "avatar_id")
    public val avatarId: Int = 0,
    @ColumnInfo(name = "country")
    public val country: String = "",
    @ColumnInfo(name = "friend_code")
    public val friendCode: String = "",
    @ColumnInfo(name = "invite_url")
    public val inviteUrl: String = "",
    @ColumnInfo(name = "cached_at_ms")
    public val cachedAtMs: Long = 0L,
)

@Entity(tableName = "local_purchases")
public data class LocalPurchaseEntity(
    @PrimaryKey
    @ColumnInfo(name = "purchase_token")
    public val purchaseToken: String,
    @ColumnInfo(name = "product_id")
    public val productId: String,
    @ColumnInfo(name = "state")
    public val state: String,
    @ColumnInfo(name = "verified_with_server")
    public val verifiedWithServer: Boolean = false,
    @ColumnInfo(name = "updated_at_ms")
    public val updatedAtMs: Long = 0L,
)
