package com.arrowflow.core.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
public interface DailyDao {
    @Query("SELECT * FROM daily_challenges WHERE date_utc = :dateUtc")
    public suspend fun getChallenge(dateUtc: String): DailyChallengeEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    public suspend fun upsertChallenge(entity: DailyChallengeEntity)

    @Query("SELECT * FROM daily_results ORDER BY date_utc DESC")
    public fun observeResults(): Flow<List<DailyResultEntity>>

    @Query("SELECT * FROM daily_results WHERE date_utc = :dateUtc")
    public suspend fun getResult(dateUtc: String): DailyResultEntity?

    @Query("SELECT * FROM daily_results ORDER BY date_utc DESC")
    public suspend fun getAllResults(): List<DailyResultEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    public suspend fun upsertResult(entity: DailyResultEntity)

    @Query("DELETE FROM daily_results WHERE date_utc = :dateUtc")
    public suspend fun deleteResult(dateUtc: String)

    @Query("SELECT * FROM streak_state WHERE id = 1")
    public fun observeStreak(): Flow<StreakStateEntity?>

    @Query("SELECT * FROM streak_state WHERE id = 1")
    public suspend fun getStreak(): StreakStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    public suspend fun upsertStreak(entity: StreakStateEntity)

    @Query("DELETE FROM daily_challenges")
    public suspend fun clearChallenges()

    @Query("DELETE FROM daily_results")
    public suspend fun clearResults()

    @Query("DELETE FROM streak_state")
    public suspend fun clearStreak()
}

@Dao
public interface PendingSubmissionDao {
    @Query("SELECT * FROM pending_submissions WHERE status = 'PENDING' ORDER BY created_at_ms ASC")
    public suspend fun getPending(): List<PendingSubmissionEntity>

    @Query("SELECT * FROM pending_submissions WHERE status = 'PENDING' AND date_utc = :dateUtc")
    public suspend fun getPendingByDate(dateUtc: String): List<PendingSubmissionEntity>

    @Query("SELECT COUNT(*) FROM pending_submissions WHERE status = 'PENDING'")
    public fun observePendingCount(): Flow<Int>

    @Query("SELECT * FROM pending_submissions WHERE id = :id")
    public suspend fun getById(id: String): PendingSubmissionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    public suspend fun upsert(entity: PendingSubmissionEntity)

    @Query("DELETE FROM pending_submissions")
    public suspend fun clearAll()
}

@Dao
public interface ActiveSessionDao {
    @Query("SELECT * FROM active_session WHERE session_key = :sessionKey")
    public suspend fun get(sessionKey: String): ActiveSessionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    public suspend fun upsert(entity: ActiveSessionEntity)

    @Query("DELETE FROM active_session WHERE session_key = :sessionKey")
    public suspend fun delete(sessionKey: String)

    @Query("DELETE FROM active_session")
    public suspend fun clearAll()
}

@Dao
public interface SocialAndPurchaseDao {
    @Query("SELECT * FROM friends_cache ORDER BY total_stars DESC")
    public fun observeFriends(): Flow<List<FriendCacheEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    public suspend fun upsertFriends(friends: List<FriendCacheEntity>)

    @Query("DELETE FROM friends_cache WHERE user_id = :userId")
    public suspend fun deleteFriend(userId: String)

    @Query("DELETE FROM friends_cache")
    public suspend fun clearFriends()

    @Query("SELECT * FROM profile_cache WHERE id = 1")
    public fun observeProfile(): Flow<ProfileCacheEntity?>

    @Query("SELECT * FROM profile_cache WHERE id = 1")
    public suspend fun getProfile(): ProfileCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    public suspend fun upsertProfile(profile: ProfileCacheEntity)

    @Query("DELETE FROM profile_cache")
    public suspend fun clearProfile()

    @Query("SELECT * FROM local_purchases ORDER BY updated_at_ms DESC")
    public fun observePurchases(): Flow<List<LocalPurchaseEntity>>

    @Query("SELECT * FROM local_purchases WHERE state = 'PURCHASED'")
    public suspend fun getPurchased(): List<LocalPurchaseEntity>

    @Query("SELECT * FROM local_purchases WHERE purchase_token = :token")
    public suspend fun getPurchaseByToken(token: String): LocalPurchaseEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    public suspend fun upsertPurchase(entity: LocalPurchaseEntity)

    @Query("DELETE FROM local_purchases")
    public suspend fun clearPurchases()
}
