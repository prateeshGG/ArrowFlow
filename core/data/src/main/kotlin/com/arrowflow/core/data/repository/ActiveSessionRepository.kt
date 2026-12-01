package com.arrowflow.core.data.repository

import com.arrowflow.core.common.coroutines.DispatcherProvider
import com.arrowflow.core.common.time.TimeProvider
import com.arrowflow.core.data.local.db.ActiveSessionDao
import com.arrowflow.core.data.local.db.ActiveSessionEntity
import com.arrowflow.core.engine.EngineJson
import com.arrowflow.core.engine.GameSnapshot
import com.arrowflow.core.engine.GameState
import com.arrowflow.core.engine.Level
import com.arrowflow.core.engine.TapEvent
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

public enum class SessionMode {
    CAMPAIGN,
    DAILY,
}

public data class RestoredSession(
    public val mode: SessionMode,
    public val levelIndex: Int?,
    public val dailyDateUtc: String?,
    public val seed: Long,
    public val generatorVersion: Int,
    public val gameState: GameState,
    public val taps: List<TapEvent>,
    public val elapsedMs: Long,
    public val isRankedAttempt: Boolean,
)

@Singleton
public class ActiveSessionRepository
    @Inject
    constructor(
        private val activeSessionDao: ActiveSessionDao,
        private val dispatchers: DispatcherProvider,
        private val timeProvider: TimeProvider,
    ) {
        public suspend fun saveSession(
            mode: SessionMode,
            levelIndex: Int?,
            dailyDateUtc: String?,
            seed: Long,
            generatorVersion: Int,
            gameState: GameState,
            taps: List<TapEvent>,
            elapsedMs: Long,
            isRankedAttempt: Boolean = true,
        ) {
            withContext(dispatchers.io) {
                val key = sessionKeyFor(mode)
                val entity =
                    ActiveSessionEntity(
                        sessionKey = key,
                        mode = mode.name,
                        levelId = gameState.level.id,
                        levelIndex = levelIndex,
                        dailyDateUtc = dailyDateUtc,
                        seed = seed,
                        generatorVersion = generatorVersion,
                        snapshotJson = EngineJson.encodeSnapshot(gameState.snapshot()),
                        tapsJson = EngineJson.encodeTapEvents(taps),
                        elapsedMs = elapsedMs.coerceAtLeast(0L),
                        isRankedAttempt = isRankedAttempt,
                        updatedAtMs = timeProvider.nowEpochMs(),
                    )
                activeSessionDao.upsert(entity)
            }
        }

        public suspend fun getRawSession(mode: SessionMode): ActiveSessionEntity? =
            withContext(dispatchers.io) {
                activeSessionDao.get(sessionKeyFor(mode))
            }

        @Suppress("TooGenericExceptionCaught")
        public suspend fun restoreSession(
            mode: SessionMode,
            levelProvider: suspend (ActiveSessionEntity) -> Level?,
        ): RestoredSession? =
            withContext(dispatchers.io) {
                val key = sessionKeyFor(mode)
                val entity = activeSessionDao.get(key) ?: return@withContext null
                try {
                    val level = levelProvider(entity)
                    if (level == null) {
                        activeSessionDao.delete(key)
                        return@withContext null
                    }
                    val snapshot: GameSnapshot = EngineJson.decodeSnapshot(entity.snapshotJson)
                    val taps: List<TapEvent> = EngineJson.decodeTapEvents(entity.tapsJson)
                    val restoredState = GameState.fromSnapshot(level, snapshot)
                    RestoredSession(
                        mode = mode,
                        levelIndex = entity.levelIndex,
                        dailyDateUtc = entity.dailyDateUtc,
                        seed = entity.seed,
                        generatorVersion = entity.generatorVersion,
                        gameState = restoredState,
                        taps = taps,
                        elapsedMs = entity.elapsedMs,
                        isRankedAttempt = entity.isRankedAttempt,
                    )
                } catch (_: Exception) {
                    activeSessionDao.delete(key)
                    null
                }
            }

        public suspend fun clearSession(mode: SessionMode) {
            withContext(dispatchers.io) {
                activeSessionDao.delete(sessionKeyFor(mode))
            }
        }

        private fun sessionKeyFor(mode: SessionMode): String =
            when (mode) {
                SessionMode.CAMPAIGN -> ActiveSessionEntity.KEY_CAMPAIGN
                SessionMode.DAILY -> ActiveSessionEntity.KEY_DAILY
            }
    }
