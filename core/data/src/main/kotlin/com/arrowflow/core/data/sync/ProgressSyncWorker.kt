package com.arrowflow.core.data.sync

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequest
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.arrowflow.core.common.result.AppError
import com.arrowflow.core.common.result.AppResult
import com.arrowflow.core.data.repository.ProgressRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.util.concurrent.TimeUnit

@HiltWorker
public class ProgressSyncWorker
    @AssistedInject
    constructor(
        @Assisted appContext: Context,
        @Assisted params: WorkerParameters,
        private val progressRepository: ProgressRepository,
    ) : CoroutineWorker(appContext, params) {
        override suspend fun doWork(): Result =
            when (val syncResult = progressRepository.syncProgress()) {
                is AppResult.Success -> Result.success()
                is AppResult.Error ->
                    when (syncResult.error) {
                        is AppError.Network,
                        is AppError.RateLimited,
                        is AppError.Server,
                        is AppError.Unauthorized,
                        -> Result.retry()
                        else -> Result.failure()
                    }
            }

        public companion object {
            public const val UNIQUE_WORK_NAME: String = "arrowflow_progress_sync"
            private const val WORK_BACKOFF_SECONDS: Long = 30L

            public fun buildWorkRequest(): OneTimeWorkRequest =
                OneTimeWorkRequestBuilder<ProgressSyncWorker>()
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
                    ExistingWorkPolicy.KEEP,
                    buildWorkRequest(),
                )
            }
        }
    }
