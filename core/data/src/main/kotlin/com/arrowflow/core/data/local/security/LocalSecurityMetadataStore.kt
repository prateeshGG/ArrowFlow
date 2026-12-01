package com.arrowflow.core.data.local.security

import android.content.Context
import com.arrowflow.core.common.coroutines.DispatcherProvider
import com.arrowflow.core.common.time.TimeProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
public data class SecurityMetadataSnapshot(
    public val serverTimeAnchorMs: Long? = null,
    public val serverElapsedAnchorMs: Long? = null,
    public val cachedUid: String? = null,
    public val lastInterstitialElapsedMs: Long? = null,
    public val levelsSinceLastInterstitial: Int = 0,
    public val lastDailyNotificationEpochDay: Long? = null,
)

/**
 * Stores non-backed-up local security and monotonic clock-anchor state strictly inside
 * [Context.getNoBackupFilesDir] so Auto Backup (`datastore/` only) never backs up sensitive
 * identifiers or server-clock anti-tamper anchors.
 */
@Singleton
public class LocalSecurityMetadataStore
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val dispatchers: DispatcherProvider,
        private val timeProvider: TimeProvider,
    ) {
        private val mutex = Mutex()
        private val json =
            Json {
                encodeDefaults = true
                ignoreUnknownKeys = true
            }
        private val file: File
            get() = File(context.noBackupFilesDir, FILE_NAME)

        public suspend fun read(): SecurityMetadataSnapshot =
            mutex.withLock {
                withContext(dispatchers.io) {
                    readFromDisk()
                }
            }

        public suspend fun update(
            transform: (SecurityMetadataSnapshot) -> SecurityMetadataSnapshot,
        ): SecurityMetadataSnapshot =
            mutex.withLock {
                withContext(dispatchers.io) {
                    val current = readFromDisk()
                    val updated = transform(current)
                    writeToDisk(updated)
                    updated
                }
            }

        public suspend fun recordServerClockAnchor(serverTimeMs: Long): SecurityMetadataSnapshot =
            update { current ->
                current.copy(
                    serverTimeAnchorMs = serverTimeMs,
                    serverElapsedAnchorMs = timeProvider.elapsedRealtimeMs(),
                )
            }

        public suspend fun currentServerEpochMs(): Long {
            val snapshot = read()
            val anchorServer = snapshot.serverTimeAnchorMs
            val anchorElapsed = snapshot.serverElapsedAnchorMs
            return if (anchorServer != null && anchorElapsed != null) {
                val delta = (timeProvider.elapsedRealtimeMs() - anchorElapsed).coerceAtLeast(0L)
                anchorServer + delta
            } else {
                timeProvider.nowEpochMs()
            }
        }

        public suspend fun clear(): Unit =
            mutex.withLock {
                withContext(dispatchers.io) {
                    if (file.exists()) {
                        file.delete()
                    }
                }
            }

        private fun readFromDisk(): SecurityMetadataSnapshot {
            val target = file
            if (!target.exists()) {
                return SecurityMetadataSnapshot()
            }
            return runCatching {
                json.decodeFromString<SecurityMetadataSnapshot>(target.readText())
            }.getOrDefault(SecurityMetadataSnapshot())
        }

        private fun writeToDisk(snapshot: SecurityMetadataSnapshot) {
            val target = file
            target.parentFile?.mkdirs()
            val temp = File(target.parentFile, "$FILE_NAME.tmp")
            temp.writeText(json.encodeToString(snapshot))
            if (!temp.renameTo(target)) {
                target.writeText(temp.readText())
                temp.delete()
            }
        }

        public companion object {
            public const val FILE_NAME: String = "arrowflow_security_meta.json"
        }
    }
