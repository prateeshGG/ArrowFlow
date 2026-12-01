package com.arrowflow.core.data.sync

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.room.withTransaction
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequest
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.arrowflow.core.analytics.AnalyticsEvent
import com.arrowflow.core.analytics.AnalyticsTracker
import com.arrowflow.core.common.result.AppError
import com.arrowflow.core.common.result.AppResult
import com.arrowflow.core.data.local.db.ArrowFlowDatabase
import com.arrowflow.core.data.local.db.DailyDao
import com.arrowflow.core.data.local.db.DailyResultEntity
import com.arrowflow.core.data.local.db.PendingSubmissionDao
import com.arrowflow.core.data.local.db.PendingSubmissionEntity
import com.arrowflow.core.data.local.db.StreakStateEntity
import com.arrowflow.core.data.local.security.LocalSecurityMetadataStore
import com.arrowflow.core.data.remote.ApiHttpException
import com.arrowflow.core.data.remote.ApiRequestExecutor
import com.arrowflow.core.data.remote.ArrowFlowApiClient
import com.arrowflow.core.data.remote.DailySubmitRequestDto
import com.arrowflow.core.data.remote.DailySubmitResponseDto
import com.arrowflow.core.data.remote.DailyTapDto
import com.arrowflow.core.data.repository.DailyChallengeRepository
import com.arrowflow.core.data.repository.DailyRollbackHelper
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.serialization.json.Json
import java.util.concurrent.TimeUnit
import kotlin.math.min

@HiltWorker
public class DailySyncWorker
    @AssistedInject
    constructor(
        @Assisted appContext: Context,
        @Assisted params: WorkerParameters,
        private val database: ArrowFlowDatabase,
        private val pendingSubmissionDao: PendingSubmissionDao,
        private val dailyDao: DailyDao,
        private val apiClient: ArrowFlowApiClient,
        private val securityMetadataStore: LocalSecurityMetadataStore,
        private val analyticsTracker: AnalyticsTracker,
    ) : CoroutineWorker(appContext, params) {
        internal constructor(
            appContext: Context,
            params: WorkerParameters,
            database: ArrowFlowDatabase,
            pendingSubmissionDao: PendingSubmissionDao,
            dailyDao: DailyDao,
            apiClient: ArrowFlowApiClient,
            securityMetadataStore: LocalSecurityMetadataStore,
        ) : this(
            appContext = appContext,
            params = params,
            database = database,
            pendingSubmissionDao = pendingSubmissionDao,
            dailyDao = dailyDao,
            apiClient = apiClient,
            securityMetadataStore = securityMetadataStore,
            analyticsTracker = NoOpAnalyticsTracker,
        )

        private val json =
            Json {
                encodeDefaults = true
                ignoreUnknownKeys = true
            }

        override suspend fun doWork(): Result {
            val pending = pendingSubmissionDao.getPending()
            if (pending.isEmpty()) {
                return Result.success()
            }
            var shouldRetry = false
            for (submission in pending) {
                if (handlePendingSubmission(submission)) {
                    shouldRetry = true
                }
            }
            return if (shouldRetry) Result.retry() else Result.success()
        }

        private suspend fun handlePendingSubmission(submission: PendingSubmissionEntity): Boolean {
            val nowServerMs = securityMetadataStore.currentServerEpochMs()
            return when {
                nowServerMs > submission.dayEndEpochMs + DailyChallengeRepository.GRACE_WINDOW_MS -> {
                    markExpired(submission, ApiRequestExecutor.CODE_SUBMISSION_WINDOW_EXPIRED, nowServerMs)
                    false
                }
                nowServerMs < submission.nextRetryAtMs -> true
                else -> processSubmission(submission, nowServerMs)
            }
        }

        private suspend fun processSubmission(
            submission: PendingSubmissionEntity,
            nowServerMs: Long,
        ): Boolean {
            val taps =
                runCatching { json.decodeFromString<List<DailyTapDto>>(submission.tapsJson) }
                    .getOrNull()
            if (taps == null) {
                markTerminalFailed(submission, "CORRUPT_TAPS_JSON", nowServerMs)
                return false
            }
            val request =
                DailySubmitRequestDto(
                    dateUtc = submission.dateUtc,
                    taps = taps,
                    integrityToken = submission.integrityToken,
                )
            return when (val result = apiClient.submitDaily(request)) {
                is AppResult.Success -> {
                    handleSuccess(submission, result.value, nowServerMs)
                    false
                }
                is AppResult.Error -> handleFailure(submission, result, nowServerMs)
            }
        }

        private suspend fun handleSuccess(
            submission: PendingSubmissionEntity,
            response: DailySubmitResponseDto,
            nowServerMs: Long,
        ) {
            database.withTransaction {
                val existing = dailyDao.getResult(submission.dateUtc)
                dailyDao.upsertResult(
                    DailyResultEntity(
                        dateUtc = submission.dateUtc,
                        score = response.score,
                        rank = response.rank,
                        mistakes = response.mistakes,
                        moves = response.moves,
                        stars = existing?.stars ?: DEFAULT_FALLBACK_STARS,
                        timeMs = response.timeMs,
                        status = DailyResultEntity.STATUS_VERIFIED,
                        replayHash = response.replayHash,
                        syncedAtMs = nowServerMs,
                        alreadyRanked = response.alreadyRanked,
                        isFreezeBridged = false,
                    ),
                )
                val streak = dailyDao.getStreak() ?: StreakStateEntity(updatedAtMs = nowServerMs)
                dailyDao.upsertStreak(
                    streak.copy(
                        currentStreak = maxOf(streak.currentStreak, response.streak),
                        bestStreak = maxOf(streak.bestStreak, response.streak),
                        updatedAtMs = nowServerMs,
                    ),
                )
                pendingSubmissionDao.upsert(submission.copy(status = STATUS_SYNCED))
            }
            analyticsTracker.track(AnalyticsEvent.DailySubmit(score = response.score, rank = response.rank))
            analyticsTracker.track(AnalyticsEvent.StreakUpdate(streak = response.streak))
        }

        private suspend fun handleFailure(
            submission: PendingSubmissionEntity,
            error: AppResult.Error,
            nowServerMs: Long,
        ): Boolean {
            val httpCause = error.cause as? ApiHttpException
            val errorCode = httpCause?.errorCode ?: error.error::class.simpleName.orEmpty()
            return when {
                errorCode == ApiRequestExecutor.CODE_SUBMISSION_WINDOW_EXPIRED -> {
                    markExpired(submission, errorCode, nowServerMs)
                    false
                }
                errorCode.startsWith(ApiRequestExecutor.REPLAY_ERROR_PREFIX) ||
                    httpCause?.statusCode == HTTP_UNPROCESSABLE -> {
                    markTerminalFailed(submission, errorCode, nowServerMs)
                    false
                }
                error.error is AppError.Network ||
                    error.error is AppError.RateLimited ||
                    error.error is AppError.Server ||
                    error.error is AppError.Unauthorized -> {
                    val attempts = submission.attempts + 1
                    val retryDelayMs =
                        (error.error as? AppError.RateLimited)?.retryAfterSeconds?.times(MILLIS_PER_SECOND)
                            ?: computeBackoffMs(attempts)
                    pendingSubmissionDao.upsert(
                        submission.copy(
                            attempts = attempts,
                            lastErrorCode = errorCode,
                            nextRetryAtMs = nowServerMs + retryDelayMs,
                        ),
                    )
                    true
                }
                else -> {
                    markTerminalFailed(submission, errorCode, nowServerMs)
                    false
                }
            }
        }

        private suspend fun markExpired(
            submission: PendingSubmissionEntity,
            errorCode: String,
            nowServerMs: Long,
        ) {
            database.withTransaction {
                DailyRollbackHelper.rollbackPendingSubmissionLocked(database, dailyDao, submission, nowServerMs)
                pendingSubmissionDao.upsert(
                    submission.copy(
                        status = PendingSubmissionEntity.STATUS_EXPIRED,
                        lastErrorCode = errorCode,
                    ),
                )
                val existing = dailyDao.getResult(submission.dateUtc)
                if (existing != null) {
                    dailyDao.upsertResult(existing.copy(status = DailyResultEntity.STATUS_EXPIRED))
                }
            }
        }

        private suspend fun markTerminalFailed(
            submission: PendingSubmissionEntity,
            errorCode: String,
            nowServerMs: Long,
        ) {
            database.withTransaction {
                DailyRollbackHelper.rollbackPendingSubmissionLocked(database, dailyDao, submission, nowServerMs)
                pendingSubmissionDao.upsert(
                    submission.copy(
                        status = PendingSubmissionEntity.STATUS_FAILED_TERMINAL,
                        lastErrorCode = errorCode,
                    ),
                )
                val existing = dailyDao.getResult(submission.dateUtc)
                if (existing != null) {
                    dailyDao.upsertResult(existing.copy(status = DailyResultEntity.STATUS_REJECTED))
                }
            }
        }

        private fun computeBackoffMs(attempts: Int): Long {
            val exponent = min(attempts - 1, MAX_BACKOFF_SHIFT)
            return BASE_RETRY_DELAY_MS shl exponent
        }

        private object NoOpAnalyticsTracker : AnalyticsTracker {
            override fun track(event: AnalyticsEvent): Unit = Unit
        }

        public companion object {
            public const val UNIQUE_WORK_NAME: String = "arrowflow_daily_sync"
            private const val STATUS_SYNCED: String = "SYNCED"
            private const val HTTP_UNPROCESSABLE: Int = 422
            private const val DEFAULT_FALLBACK_STARS: Int = 1
            private const val MILLIS_PER_SECOND: Long = 1_000L
            private const val BASE_RETRY_DELAY_MS: Long = 30_000L
            private const val MAX_BACKOFF_SHIFT: Int = 6
            private const val WORK_BACKOFF_SECONDS: Long = 30L

            public fun buildWorkRequest(): OneTimeWorkRequest =
                OneTimeWorkRequestBuilder<DailySyncWorker>()
                    .setConstraints(
                        Constraints
                            .Builder()
                            .setRequiredNetworkType(NetworkType.CONNECTED)
                            .build(),
                    ).setBackoffCriteria(BackoffPolicy.EXPONENTIAL, WORK_BACKOFF_SECONDS, TimeUnit.SECONDS)
                    .build()

            public fun enqueue(workManager: WorkManager) {
                workManager.enqueueUniqueWork(
                    UNIQUE_WORK_NAME,
                    ExistingWorkPolicy.REPLACE,
                    buildWorkRequest(),
                )
            }
        }
    }
