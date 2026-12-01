package com.arrowflow.core.data.repository

import androidx.room.withTransaction
import com.arrowflow.core.common.coroutines.DispatcherProvider
import com.arrowflow.core.common.result.AppError
import com.arrowflow.core.common.result.AppResult
import com.arrowflow.core.common.time.TimeProvider
import com.arrowflow.core.data.local.db.ArrowFlowDatabase
import com.arrowflow.core.data.local.db.InventoryDao
import com.arrowflow.core.data.local.db.InventoryDeltaDao
import com.arrowflow.core.data.local.db.InventoryDeltaEntity
import com.arrowflow.core.data.local.db.InventoryEntity
import com.arrowflow.core.data.local.db.ProgressDao
import com.arrowflow.core.data.local.db.ProgressEntity
import com.arrowflow.core.data.remote.ArrowFlowApiClient
import com.arrowflow.core.data.remote.InventoryDeltaDto
import com.arrowflow.core.data.remote.InventoryDto
import com.arrowflow.core.data.remote.ProgressGetResponseDto
import com.arrowflow.core.data.remote.ProgressSyncRequestDto
import com.arrowflow.core.data.remote.ProgressSyncResponseDto
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

public data class InventoryDeltaRequest(
    public val itemType: String,
    public val amount: Int,
    public val reason: String,
    public val deltaId: String = UUID.randomUUID().toString(),
)

@Singleton
public class ProgressRepository
    @Inject
    constructor(
        private val database: ArrowFlowDatabase,
        private val progressDao: ProgressDao,
        private val inventoryDao: InventoryDao,
        private val inventoryDeltaDao: InventoryDeltaDao,
        private val apiClient: ArrowFlowApiClient,
        private val dispatchers: DispatcherProvider,
        private val timeProvider: TimeProvider,
    ) {
        public fun observeProgress(): Flow<List<ProgressEntity>> = progressDao.observeAll()

        public fun observeInventory(): Flow<InventoryEntity> =
            inventoryDao.observeInventory().map { it ?: InventoryEntity() }

        public suspend fun getOrCreateInventory(): InventoryEntity =
            withContext(dispatchers.io) {
                inventoryDao.getInventory()
                    ?: InventoryEntity(updatedAtMs = timeProvider.nowEpochMs()).also {
                        inventoryDao.upsert(it)
                    }
            }

        public suspend fun recordLevelWin(
            levelIndex: Int,
            stars: Int,
            mistakes: Int,
            timeMs: Long,
            generatorVersion: Int = 1,
        ) {
            require(levelIndex >= 1) { "levelIndex must be >= 1" }
            require(stars in 1..MAX_STARS) { "stars must be in 1..3" }
            withContext(dispatchers.io) {
                val now = timeProvider.nowEpochMs()
                database.withTransaction {
                    val existing = progressDao.getByLevel(levelIndex)
                    val mergedStars = maxOf(existing?.bestStars ?: 0, stars)
                    val mergedMistakes =
                        if (existing == null) mistakes else minOf(existing.bestMistakes, mistakes)
                    val mergedTime =
                        if (existing == null) timeMs else minOf(existing.bestTimeMs, timeMs)
                    progressDao.upsert(
                        ProgressEntity(
                            levelIndex = levelIndex,
                            bestStars = mergedStars,
                            bestMistakes = mergedMistakes,
                            bestTimeMs = mergedTime,
                            completedAtMs = existing?.completedAtMs ?: now,
                            generatorVersion = generatorVersion,
                            dirty = true,
                        ),
                    )
                    val inventory =
                        inventoryDao.getInventory() ?: InventoryEntity(updatedAtMs = now)
                    val updatedMax = maxOf(inventory.maxLevel, levelIndex + 1)
                    if (updatedMax != inventory.maxLevel) {
                        inventoryDao.upsert(inventory.copy(maxLevel = updatedMax, updatedAtMs = now))
                    } else if (inventoryDao.getInventory() == null) {
                        inventoryDao.upsert(inventory)
                    }
                }
            }
        }

        public suspend fun applyInventoryDelta(
            itemType: String,
            amount: Int,
            reason: String,
            deltaId: String = UUID.randomUUID().toString(),
        ): AppResult<InventoryEntity> =
            applyInventoryDeltasAtomic(
                deltas =
                    listOf(
                        InventoryDeltaRequest(
                            itemType = itemType,
                            amount = amount,
                            reason = reason,
                            deltaId = deltaId,
                        ),
                    ),
            )

        public suspend fun applyInventoryDeltasAtomic(
            deltas: List<InventoryDeltaRequest>,
            selectedTheme: String? = null,
        ): AppResult<InventoryEntity> =
            withContext(dispatchers.io) {
                val now = timeProvider.nowEpochMs()
                database.withTransaction {
                    var working = inventoryDao.getInventory() ?: InventoryEntity(updatedAtMs = now)
                    var failure: AppResult.Error? = null
                    for (req in deltas) {
                        val next = applyDeltaToEntity(working, req.itemType, req.amount, req.reason, now)
                        if (next == null) {
                            failure =
                                AppResult.Error(
                                    AppError.Validation(
                                        field = req.itemType,
                                        message = "Insufficient ${req.itemType} balance or unsupported type",
                                    ),
                                )
                            break
                        }
                        working = next
                    }
                    if (failure != null) {
                        failure
                    } else {
                        if (selectedTheme != null) {
                            working = working.copy(selectedTheme = selectedTheme, updatedAtMs = now)
                        }
                        inventoryDao.upsert(working)
                        for (req in deltas) {
                            inventoryDeltaDao.insert(
                                InventoryDeltaEntity(
                                    deltaId = req.deltaId,
                                    itemType = req.itemType.uppercase(),
                                    amount = req.amount,
                                    reason = req.reason,
                                    createdAtMs = now,
                                    synced = false,
                                ),
                            )
                        }
                        AppResult.Success(working)
                    }
                }
            }

        public suspend fun updateEntitlements(
            removeAds: Boolean? = null,
            starterPackOwned: Boolean? = null,
            unlockedThemes: Set<String>? = null,
            selectedTheme: String? = null,
        ): InventoryEntity =
            withContext(dispatchers.io) {
                val now = timeProvider.nowEpochMs()
                database.withTransaction {
                    val current = inventoryDao.getInventory() ?: InventoryEntity(updatedAtMs = now)
                    val updated =
                        current.copy(
                            removeAds = removeAds ?: current.removeAds,
                            starterPackOwned = starterPackOwned ?: current.starterPackOwned,
                            unlockedThemesCsv = unlockedThemes?.let(::encodeCsv) ?: current.unlockedThemesCsv,
                            selectedTheme = selectedTheme ?: current.selectedTheme,
                            updatedAtMs = now,
                        )
                    inventoryDao.upsert(updated)
                    updated
                }
            }

        public suspend fun syncProgress(): AppResult<ProgressSyncResponseDto> =
            withContext(dispatchers.io) {
                val inventory = getOrCreateInventory()
                val allProgress = progressDao.getAll()
                val dirtyLevels = allProgress.filter { it.dirty }.map { it.levelIndex }
                val unsyncedDeltas = inventoryDeltaDao.getUnsynced()
                val request =
                    ProgressSyncRequestDto(
                        maxLevel = inventory.maxLevel,
                        levelStars = allProgress.associate { it.levelIndex to it.bestStars },
                        inventoryDeltas =
                            unsyncedDeltas.map {
                                InventoryDeltaDto(
                                    deltaId = it.deltaId,
                                    itemType = it.itemType,
                                    amount = it.amount,
                                    reason = it.reason,
                                    createdAtMs = it.createdAtMs,
                                )
                            },
                    )
                val result = apiClient.syncProgress(request)
                if (result is AppResult.Success) {
                    applySyncedServerState(
                        mergedMaxLevel = result.value.mergedMaxLevel,
                        mergedStars = result.value.mergedLevelStars,
                        serverInventory = result.value.inventory,
                        syncedLevels = dirtyLevels,
                        syncedDeltaIds = unsyncedDeltas.map { it.deltaId },
                    )
                }
                result
            }

        public suspend fun fetchRemoteProgress(): AppResult<ProgressGetResponseDto> =
            withContext(dispatchers.io) {
                val result = apiClient.getProgress()
                if (result is AppResult.Success) {
                    applySyncedServerState(
                        mergedMaxLevel = result.value.maxLevel,
                        mergedStars = result.value.levelStars,
                        serverInventory = result.value.inventory,
                        syncedLevels = emptyList(),
                        syncedDeltaIds = emptyList(),
                    )
                }
                result
            }

        private suspend fun applySyncedServerState(
            mergedMaxLevel: Int,
            mergedStars: Map<Int, Int>,
            serverInventory: InventoryDto,
            syncedLevels: List<Int>,
            syncedDeltaIds: List<String>,
        ) {
            val now = timeProvider.nowEpochMs()
            database.withTransaction {
                if (syncedLevels.isNotEmpty()) {
                    progressDao.markSynced(syncedLevels, now)
                }
                if (syncedDeltaIds.isNotEmpty()) {
                    inventoryDeltaDao.markSynced(syncedDeltaIds)
                }
                val mergedEntities =
                    mergedStars.map { (levelIdx, stars) ->
                        val existing = progressDao.getByLevel(levelIdx)
                        ProgressEntity(
                            levelIndex = levelIdx,
                            bestStars = maxOf(existing?.bestStars ?: 0, stars),
                            bestMistakes = existing?.bestMistakes ?: 0,
                            bestTimeMs = existing?.bestTimeMs ?: 0L,
                            completedAtMs = existing?.completedAtMs ?: now,
                            generatorVersion = existing?.generatorVersion ?: 1,
                            dirty = existing?.dirty == true && levelIdx !in syncedLevels,
                            lastSyncedAtMs =
                                if (levelIdx in syncedLevels) now else existing?.lastSyncedAtMs,
                        )
                    }
                if (mergedEntities.isNotEmpty()) {
                    progressDao.upsertAll(mergedEntities)
                }
                val current = inventoryDao.getInventory() ?: InventoryEntity(updatedAtMs = now)
                val mergedThemes =
                    (decodeCsv(current.unlockedThemesCsv) + serverInventory.unlockedThemes)
                        .ifEmpty { setOf(InventoryEntity.DEFAULT_THEME) }
                val serverBase =
                    current.copy(
                        coins = serverInventory.coins,
                        hints = serverInventory.hints,
                        undos = serverInventory.undos,
                        lives = serverInventory.lives,
                        streakFreezes = serverInventory.streakFreezes,
                        unlockedThemesCsv = encodeCsv(mergedThemes),
                        maxLevel = maxOf(current.maxLevel, mergedMaxLevel),
                        updatedAtMs = now,
                    )
                val remainingUnsynced = inventoryDeltaDao.getUnsynced()
                val reconciled = reapplyUnsyncedDeltasOntoServerInventory(serverBase, remainingUnsynced, now)
                inventoryDao.upsert(reconciled)
            }
        }

        private fun reapplyUnsyncedDeltasOntoServerInventory(
            serverBase: InventoryEntity,
            unsynced: List<InventoryDeltaEntity>,
            nowMs: Long,
        ): InventoryEntity {
            if (unsynced.isEmpty()) {
                return serverBase
            }
            var coinsDelta = 0
            var hintsDelta = 0
            var undosDelta = 0
            var livesDelta = 0
            var freezesDelta = 0
            val themes = decodeCsv(serverBase.unlockedThemesCsv).toMutableSet()
            for (delta in unsynced) {
                when (delta.itemType.uppercase()) {
                    ITEM_COINS -> coinsDelta += delta.amount
                    ITEM_HINTS -> hintsDelta += delta.amount
                    ITEM_UNDOS -> undosDelta += delta.amount
                    ITEM_LIVES -> livesDelta += delta.amount
                    ITEM_STREAK_FREEZES -> freezesDelta += delta.amount
                    ITEM_THEME_UNLOCK -> {
                        val themeId = delta.reason.removePrefix("theme:").trim()
                        if (themeId.isNotEmpty() && delta.amount > 0) {
                            themes.add(themeId)
                        }
                    }
                }
            }
            return serverBase.copy(
                coins = (serverBase.coins + coinsDelta).coerceAtLeast(0),
                hints = (serverBase.hints + hintsDelta).coerceAtLeast(0),
                undos = (serverBase.undos + undosDelta).coerceAtLeast(0),
                lives = (serverBase.lives + livesDelta).coerceAtLeast(0),
                streakFreezes = (serverBase.streakFreezes + freezesDelta).coerceAtLeast(0),
                unlockedThemesCsv = encodeCsv(themes.ifEmpty { setOf(InventoryEntity.DEFAULT_THEME) }),
                updatedAtMs = nowMs,
            )
        }

        private fun applyDeltaToEntity(
            current: InventoryEntity,
            itemType: String,
            amount: Int,
            reason: String,
            nowMs: Long,
        ): InventoryEntity? {
            val normalized = itemType.uppercase()
            val candidate =
                when (normalized) {
                    ITEM_COINS -> current.copy(coins = current.coins + amount, updatedAtMs = nowMs)
                    ITEM_HINTS -> current.copy(hints = current.hints + amount, updatedAtMs = nowMs)
                    ITEM_UNDOS -> current.copy(undos = current.undos + amount, updatedAtMs = nowMs)
                    ITEM_LIVES -> current.copy(lives = current.lives + amount, updatedAtMs = nowMs)
                    ITEM_STREAK_FREEZES ->
                        current.copy(streakFreezes = current.streakFreezes + amount, updatedAtMs = nowMs)
                    ITEM_THEME_UNLOCK -> {
                        val themeId = reason.removePrefix("theme:").trim().ifEmpty { return null }
                        val themes = decodeCsv(current.unlockedThemesCsv) + themeId
                        current.copy(unlockedThemesCsv = encodeCsv(themes), updatedAtMs = nowMs)
                    }
                    else -> return null
                }
            val balances =
                listOf(
                    candidate.coins,
                    candidate.hints,
                    candidate.undos,
                    candidate.lives,
                    candidate.streakFreezes,
                )
            return if (balances.any { it < 0 }) null else candidate
        }

        public companion object {
            public const val ITEM_COINS: String = "COINS"
            public const val ITEM_HINTS: String = "HINTS"
            public const val ITEM_UNDOS: String = "UNDOS"
            public const val ITEM_LIVES: String = "LIVES"
            public const val ITEM_STREAK_FREEZES: String = "STREAK_FREEZES"
            public const val ITEM_THEME_UNLOCK: String = "THEME_UNLOCK"
            private const val MAX_STARS: Int = 3

            public fun decodeCsv(raw: String): Set<String> =
                raw
                    .split(',')
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .toSet()

            public fun encodeCsv(values: Set<String>): String = values.filter { it.isNotBlank() }.joinToString(",")
        }
    }
