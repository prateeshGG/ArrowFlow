package com.arrowflow.core.data.di

import android.content.Context
import androidx.room.Room
import androidx.work.WorkManager
import com.arrowflow.core.common.coroutines.DispatcherProvider
import com.arrowflow.core.data.local.db.ActiveSessionDao
import com.arrowflow.core.data.local.db.ArrowFlowDatabase
import com.arrowflow.core.data.local.db.DailyDao
import com.arrowflow.core.data.local.db.InventoryDao
import com.arrowflow.core.data.local.db.InventoryDeltaDao
import com.arrowflow.core.data.local.db.PendingSubmissionDao
import com.arrowflow.core.data.local.db.ProgressDao
import com.arrowflow.core.data.local.db.SocialAndPurchaseDao
import com.arrowflow.core.data.remote.ArrowFlowApiClient
import com.arrowflow.core.data.security.AuthTokenProvider
import com.arrowflow.core.data.security.FirebaseAuthTokenProvider
import com.arrowflow.core.data.security.IntegrityTokenProvider
import com.arrowflow.core.data.security.PlayIntegrityTokenProvider
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
public object DataHiltModule {
    private const val CONNECT_TIMEOUT_MS: Long = 10_000L
    private const val REQUEST_TIMEOUT_MS: Long = 20_000L

    @Provides
    @Singleton
    public fun provideDatabase(
        @ApplicationContext context: Context,
    ): ArrowFlowDatabase =
        Room
            .databaseBuilder(
                context,
                ArrowFlowDatabase::class.java,
                ArrowFlowDatabase.DATABASE_NAME,
            ).addMigrations(ArrowFlowDatabase.MIGRATION_1_2, ArrowFlowDatabase.MIGRATION_2_3)
            .build()

    @Provides
    public fun provideProgressDao(db: ArrowFlowDatabase): ProgressDao = db.progressDao()

    @Provides
    public fun provideInventoryDao(db: ArrowFlowDatabase): InventoryDao = db.inventoryDao()

    @Provides
    public fun provideInventoryDeltaDao(db: ArrowFlowDatabase): InventoryDeltaDao = db.inventoryDeltaDao()

    @Provides
    public fun provideDailyDao(db: ArrowFlowDatabase): DailyDao = db.dailyDao()

    @Provides
    public fun providePendingSubmissionDao(db: ArrowFlowDatabase): PendingSubmissionDao = db.pendingSubmissionDao()

    @Provides
    public fun provideActiveSessionDao(db: ArrowFlowDatabase): ActiveSessionDao = db.activeSessionDao()

    @Provides
    public fun provideSocialAndPurchaseDao(db: ArrowFlowDatabase): SocialAndPurchaseDao = db.socialAndPurchaseDao()

    @Provides
    @Singleton
    public fun provideHttpClient(): HttpClient =
        HttpClient(OkHttp) {
            install(ContentNegotiation) {
                json(ArrowFlowApiClient.DEFAULT_JSON)
            }
            install(HttpTimeout) {
                connectTimeoutMillis = CONNECT_TIMEOUT_MS
                requestTimeoutMillis = REQUEST_TIMEOUT_MS
                socketTimeoutMillis = REQUEST_TIMEOUT_MS
            }
        }

    @Provides
    @Singleton
    public fun provideApiClient(
        httpClient: HttpClient,
        authTokenProvider: AuthTokenProvider,
        integrityTokenProvider: IntegrityTokenProvider,
        dispatchers: DispatcherProvider,
    ): ArrowFlowApiClient =
        ArrowFlowApiClient(
            httpClient = httpClient,
            baseUrl = ArrowFlowApiClient.DEFAULT_BASE_URL,
            authTokenProvider = authTokenProvider,
            integrityTokenProvider = integrityTokenProvider,
            dispatchers = dispatchers,
        )

    @Provides
    @Singleton
    public fun provideWorkManager(
        @ApplicationContext context: Context,
    ): WorkManager = WorkManager.getInstance(context)
}

@Module
@InstallIn(SingletonComponent::class)
public abstract class DataSecurityBindingsModule {
    @Binds
    @Singleton
    public abstract fun bindAuthTokenProvider(impl: FirebaseAuthTokenProvider): AuthTokenProvider

    @Binds
    @Singleton
    public abstract fun bindIntegrityTokenProvider(impl: PlayIntegrityTokenProvider): IntegrityTokenProvider
}
