package com.arrowflow.core.data.local.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ProgressEntity::class,
        InventoryEntity::class,
        InventoryDeltaEntity::class,
        DailyChallengeEntity::class,
        DailyResultEntity::class,
        PendingSubmissionEntity::class,
        ActiveSessionEntity::class,
        StreakStateEntity::class,
        FriendCacheEntity::class,
        ProfileCacheEntity::class,
        LocalPurchaseEntity::class,
    ],
    version = 3,
    exportSchema = true,
)
public abstract class ArrowFlowDatabase : RoomDatabase() {
    public abstract fun progressDao(): ProgressDao

    public abstract fun inventoryDao(): InventoryDao

    public abstract fun inventoryDeltaDao(): InventoryDeltaDao

    public abstract fun dailyDao(): DailyDao

    public abstract fun pendingSubmissionDao(): PendingSubmissionDao

    public abstract fun activeSessionDao(): ActiveSessionDao

    public abstract fun socialAndPurchaseDao(): SocialAndPurchaseDao

    public companion object {
        public const val DATABASE_NAME: String = "arrowflow.db"

        public val MIGRATION_1_2: Migration =
            object : Migration(1, 2) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE progress ADD COLUMN last_synced_at_ms INTEGER DEFAULT NULL")
                }
            }

        public val MIGRATION_2_3: Migration =
            object : Migration(2, 3) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE pending_submissions ADD COLUMN rollback_json TEXT DEFAULT NULL")
                }
            }
    }
}
