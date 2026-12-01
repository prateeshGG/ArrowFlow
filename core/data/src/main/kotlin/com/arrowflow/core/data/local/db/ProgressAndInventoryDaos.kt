package com.arrowflow.core.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
public interface ProgressDao {
    @Query("SELECT * FROM progress ORDER BY level_index ASC")
    public fun observeAll(): Flow<List<ProgressEntity>>

    @Query("SELECT * FROM progress ORDER BY level_index ASC")
    public suspend fun getAll(): List<ProgressEntity>

    @Query("SELECT * FROM progress WHERE level_index = :levelIndex")
    public suspend fun getByLevel(levelIndex: Int): ProgressEntity?

    @Query("SELECT * FROM progress WHERE dirty = 1")
    public suspend fun getDirty(): List<ProgressEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    public suspend fun upsert(entity: ProgressEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    public suspend fun upsertAll(entities: List<ProgressEntity>)

    @Query("UPDATE progress SET dirty = 0, last_synced_at_ms = :syncedAtMs WHERE level_index IN (:levelIndices)")
    public suspend fun markSynced(
        levelIndices: List<Int>,
        syncedAtMs: Long,
    )

    @Query("DELETE FROM progress")
    public suspend fun clearAll()
}

@Dao
public interface InventoryDao {
    @Query("SELECT * FROM inventory WHERE id = 1")
    public fun observeInventory(): Flow<InventoryEntity?>

    @Query("SELECT * FROM inventory WHERE id = 1")
    public suspend fun getInventory(): InventoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    public suspend fun upsert(entity: InventoryEntity)

    @Query("DELETE FROM inventory")
    public suspend fun clearAll()
}

@Dao
public interface InventoryDeltaDao {
    @Query("SELECT * FROM inventory_deltas WHERE synced = 0 ORDER BY created_at_ms ASC")
    public suspend fun getUnsynced(): List<InventoryDeltaEntity>

    @Query("SELECT * FROM inventory_deltas ORDER BY created_at_ms DESC")
    public suspend fun getAll(): List<InventoryDeltaEntity>

    @Query("SELECT * FROM inventory_deltas WHERE item_type = :itemType ORDER BY created_at_ms ASC")
    public suspend fun getByItemType(itemType: String): List<InventoryDeltaEntity>

    @Query("SELECT * FROM inventory_deltas WHERE delta_id IN (:deltaIds)")
    public suspend fun getByIds(deltaIds: List<String>): List<InventoryDeltaEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    public suspend fun insert(entity: InventoryDeltaEntity)

    @Query("UPDATE inventory_deltas SET synced = 1 WHERE delta_id IN (:deltaIds)")
    public suspend fun markSynced(deltaIds: List<String>)

    @Query("DELETE FROM inventory_deltas WHERE delta_id IN (:deltaIds)")
    public suspend fun deleteByIds(deltaIds: List<String>)

    @Query("DELETE FROM inventory_deltas")
    public suspend fun clearAll()
}
