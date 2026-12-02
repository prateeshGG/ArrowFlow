package com.arrowflow.app

import android.app.Application
import android.os.StrictMode
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import androidx.work.WorkManager
import com.arrowflow.core.data.sync.DailySyncWorker
import com.arrowflow.core.data.sync.ProgressSyncWorker
import com.arrowflow.core.analytics.AnalyticsEvent
import com.arrowflow.core.analytics.AnalyticsTracker
import com.arrowflow.core.common.coroutines.DispatcherProvider
import com.arrowflow.core.data.local.settings.UserSettingsRepository
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

@HiltAndroidApp
public class ArrowFlowApplication :
    Application(),
    Configuration.Provider {
    @Inject
    public lateinit var workerFactory: HiltWorkerFactory

    @Inject
    public lateinit var analyticsTracker: AnalyticsTracker

    @Inject
    public lateinit var userSettingsRepository: UserSettingsRepository

    @Inject
    public lateinit var dispatchers: DispatcherProvider

    @Inject
    public lateinit var workManager: WorkManager

    private val applicationScope: CoroutineScope by lazy {
        CoroutineScope(SupervisorJob() + dispatchers.io)
    }

    override val workManagerConfiguration: Configuration
        get() =
            Configuration
                .Builder()
                .setWorkerFactory(workerFactory)
                .build()

    override fun onCreate() {
        super.onCreate()
        if (BuildConfig.DEBUG) {
            StrictMode.setThreadPolicy(
                StrictMode.ThreadPolicy
                    .Builder()
                    .detectAll()
                    .penaltyLog()
                    .build(),
            )
            StrictMode.setVmPolicy(
                StrictMode.VmPolicy
                    .Builder()
                    .detectActivityLeaks()
                    .detectLeakedClosableObjects()
                    .detectLeakedSqlLiteObjects()
                    .penaltyLog()
                    .build(),
            )
        }
        analyticsTracker.track(AnalyticsEvent.AppOpen(sessionId = UUID.randomUUID().toString()))
        applicationScope.launch {
            userSettingsRepository.recordSessionStart()
            runCatching {
                DailySyncWorker.enqueue(workManager)
                ProgressSyncWorker.enqueue(workManager)
            }
        }
    }
}
