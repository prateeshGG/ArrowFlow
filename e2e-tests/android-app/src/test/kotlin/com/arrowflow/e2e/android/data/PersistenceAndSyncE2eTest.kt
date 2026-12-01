package com.arrowflow.e2e.android.data

import android.content.Context
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.TestListenableWorkerBuilder
import com.arrowflow.core.analytics.AnalyticsEvent
import com.arrowflow.core.analytics.FakeAnalyticsTracker
import com.arrowflow.core.common.coroutines.TestDispatcherProvider
import com.arrowflow.core.common.result.AppResult
import com.arrowflow.core.common.time.FakeTimeProvider
import com.arrowflow.core.data.local.db.ArrowFlowDatabase
import com.arrowflow.core.data.local.db.DailyResultEntity
import com.arrowflow.core.data.local.security.LocalSecurityMetadataStore
import com.arrowflow.core.data.local.settings.ColorblindMode
import com.arrowflow.core.data.local.settings.UserSettingsRepository
import com.arrowflow.core.data.remote.ArrowFlowApiClient
import com.arrowflow.core.data.remote.DailySubmitResponseDto
import com.arrowflow.core.data.remote.DailyTodayResponseDto
import com.arrowflow.core.data.remote.ErrorDetailDto
import com.arrowflow.core.data.remote.ErrorResponseDto
import com.arrowflow.core.data.remote.InventoryDto
import com.arrowflow.core.data.remote.ProgressSyncResponseDto
import com.arrowflow.core.data.repository.ActiveSessionRepository
import com.arrowflow.core.data.repository.DailyChallengeRepository
import com.arrowflow.core.data.repository.ProgressRepository
import com.arrowflow.core.data.repository.SessionMode
import com.arrowflow.core.data.security.FakeAuthTokenProvider
import com.arrowflow.core.data.security.FakeIntegrityTokenProvider
import com.arrowflow.core.data.sync.DailySyncWorker
import com.arrowflow.core.data.sync.ProgressSyncWorker
import com.arrowflow.core.engine.GameState
import com.arrowflow.core.engine.MoveResult
import com.arrowflow.core.engine.ReplayValidator
import com.arrowflow.core.engine.TapEvent
import com.arrowflow.core.levelgen.DifficultyBand
import com.arrowflow.core.levelgen.LevelGenerator
import com.google.common.truth.Truth.assertThat
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PersistenceAndSyncE2eTest {
    @get:Rule
    val migrationHelper: MigrationTestHelper =
        MigrationTestHelper(
            InstrumentationRegistry.getInstrumentation(),
            ArrowFlowDatabase::class.java,
            emptyList(),
            windowsAwareOpenHelperFactory(),
        )

    private lateinit var context: Context
    private lateinit var database: ArrowFlowDatabase
    private lateinit var securityStore: LocalSecurityMetadataStore
    private lateinit var progressRepo: ProgressRepository
    private lateinit var dailyRepo: DailyChallengeRepository
    private lateinit var activeSessionRepo: ActiveSessionRepository
    private lateinit var apiClient: ArrowFlowApiClient

    private val analyticsTracker = FakeAnalyticsTracker()
    private val dispatchers = TestDispatcherProvider()
    private val timeProvider = FakeTimeProvider(initialEpochMs = DEC_01_EPOCH_MS, initialElapsedMs = INITIAL_ELAPSED_MS)
    private val json = ArrowFlowApiClient.DEFAULT_JSON
    private val jsonHeaders = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())

    private var offlineMode = false
    private var transientServerError = false
    private var serverScore = SERVER_SCORE_DEFAULT
    private var serverRank = SERVER_RANK_DEFAULT
    private var serverStreak = 1

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        database =
            Room
                .inMemoryDatabaseBuilder(context, ArrowFlowDatabase::class.java)
                .allowMainThreadQueries()
                .build()
        securityStore = LocalSecurityMetadataStore(context, dispatchers, timeProvider)
        apiClient = buildMockApiClient()
        progressRepo =
            ProgressRepository(
                database = database,
                progressDao = database.progressDao(),
                inventoryDao = database.inventoryDao(),
                inventoryDeltaDao = database.inventoryDeltaDao(),
                apiClient = apiClient,
                dispatchers = dispatchers,
                timeProvider = timeProvider,
            )
        dailyRepo =
            DailyChallengeRepository(
                database = database,
                dailyDao = database.dailyDao(),
                pendingSubmissionDao = database.pendingSubmissionDao(),
                inventoryDao = database.inventoryDao(),
                apiClient = apiClient,
                securityMetadataStore = securityStore,
                dispatchers = dispatchers,
                timeProvider = timeProvider,
                analyticsTracker = analyticsTracker,
            )
        activeSessionRepo =
            ActiveSessionRepository(
                activeSessionDao = database.activeSessionDao(),
                dispatchers = dispatchers,
                timeProvider = timeProvider,
            )
    }

    private fun buildMockApiClient(): ArrowFlowApiClient {
        val mockEngine =
            MockEngine { request ->
                val path = request.url.encodedPath
                when {
                    offlineMode -> throw IOException("Simulated offline network")
                    path == "/v1/daily/today" ->
                        respond(
                            content =
                                json.encodeToString(
                                    DailyTodayResponseDto(
                                        dateUtc = DATE_DEC_01,
                                        seed = DAILY_SEED,
                                        difficultyTag = "MEDIUM",
                                        generatorVersion = 1,
                                        parMoves = 10,
                                        parTimeMs = PAR_TIME_MS,
                                        serverTimeMs = timeProvider.nowEpochMs(),
                                    ),
                                ),
                            status = HttpStatusCode.OK,
                            headers = jsonHeaders,
                        )
                    path == "/v1/daily/submit" && transientServerError ->
                        respond(
                            content = json.encodeToString(ErrorResponseDto(ErrorDetailDto("SERVER_BUSY", "Retry"))),
                            status = HttpStatusCode.ServiceUnavailable,
                            headers = jsonHeaders,
                        )
                    path == "/v1/daily/submit" ->
                        respond(
                            content =
                                json.encodeToString(
                                    DailySubmitResponseDto(
                                        accepted = true,
                                        rank = serverRank,
                                        score = serverScore,
                                        mistakes = 0,
                                        moves = 10,
                                        timeMs = PAR_TIME_MS,
                                        streak = serverStreak,
                                        replayHash = "a".repeat(HASH_LEN),
                                        alreadyRanked = false,
                                    ),
                                ),
                            status = HttpStatusCode.OK,
                            headers = jsonHeaders,
                        )
                    path == "/v1/progress/sync" ->
                        respond(
                            content =
                                json.encodeToString(
                                    ProgressSyncResponseDto(
                                        mergedMaxLevel = 5,
                                        mergedLevelStars = mapOf(1 to 3, 2 to 2),
                                        inventory = InventoryDto(100, 3, 3, 3, 0, listOf("default")),
                                    ),
                                ),
                            status = HttpStatusCode.OK,
                            headers = jsonHeaders,
                        )
                    else ->
                        respond(
                            content = json.encodeToString(ErrorResponseDto(ErrorDetailDto("NOT_FOUND", path))),
                            status = HttpStatusCode.NotFound,
                            headers = jsonHeaders,
                        )
                }
            }
        val httpClient = HttpClient(mockEngine) { install(ContentNegotiation) { json(json) } }
        return ArrowFlowApiClient(
            httpClient = httpClient,
            baseUrl = "https://mock.arrowflow.local",
            authTokenProvider = FakeAuthTokenProvider(),
            integrityTokenProvider = FakeIntegrityTokenProvider(),
            dispatchers = dispatchers,
            json = json,
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `T1-F14-01 room migrations v1 to v2 to v3 preserve progress and pending submission rows`() {
        val dbName = "e2e-migration-v1-v3.db"
        migrationHelper.createDatabase(dbName, 1).use { dbV1 ->
            dbV1.execSQL(
                "INSERT INTO progress (level_index, best_stars, best_mistakes, best_time_ms, " +
                    "completed_at_ms, generator_version, dirty) VALUES (7, 3, 0, 12000, 1796083200000, 1, 1)",
            )
            dbV1.execSQL(
                "INSERT INTO pending_submissions (id, date_utc, taps_json, created_at_ms, " +
                    "day_end_epoch_ms, attempts, status, next_retry_at_ms) " +
                    "VALUES ('sub-1', '2026-12-01', '[]', 1796083200000, 1796169600000, 0, 'PENDING', 0)",
            )
        }

        val dbV3 =
            migrationHelper.runMigrationsAndValidate(
                dbName,
                VERSION_3,
                true,
                ArrowFlowDatabase.MIGRATION_1_2,
                ArrowFlowDatabase.MIGRATION_2_3,
            )
        dbV3.query("SELECT level_index, best_stars, last_synced_at_ms FROM progress WHERE level_index = 7").use { c ->
            assertThat(c.moveToFirst()).isTrue()
            assertThat(c.getInt(0)).isEqualTo(LEVEL_7)
            assertThat(c.getInt(1)).isEqualTo(THREE)
            assertThat(c.isNull(2)).isTrue()
        }
        dbV3.query("SELECT id, date_utc, rollback_json FROM pending_submissions WHERE id = 'sub-1'").use { c ->
            assertThat(c.moveToFirst()).isTrue()
            assertThat(c.getString(1)).isEqualTo(DATE_DEC_01)
            assertThat(c.isNull(2)).isTrue()
        }
    }

    @Test
    fun `T1-F14-02 active session snapshot saves and restores campaign and daily across process death`() =
        runTest(dispatchers.testDispatcher) {
            val campaignGen = LevelGenerator.generateCampaignLevel(LEVEL_12)
            val cState = GameState(campaignGen.level)
            val firstId = cState.removable().first()
            assertThat(cState.tap(firstId)).isEqualTo(MoveResult.Escaped)
            val cTaps = listOf(TapEvent(tMs = TAP_T1_MS, arrowId = firstId))

            activeSessionRepo.saveSession(
                mode = SessionMode.CAMPAIGN,
                levelIndex = LEVEL_12,
                dailyDateUtc = null,
                seed = campaignGen.level.seed,
                generatorVersion = campaignGen.level.meta.generatorVersion,
                gameState = cState,
                taps = cTaps,
                elapsedMs = TAP_T1_MS,
            )

            // Fresh repository instance simulates process restart reading persisted Room row
            val restartedRepo = ActiveSessionRepository(database.activeSessionDao(), dispatchers, timeProvider)
            val restoredCampaign =
                restartedRepo.restoreSession(SessionMode.CAMPAIGN) { campaignGen.level }
            assertThat(restoredCampaign).isNotNull()
            assertThat(restoredCampaign!!.levelIndex).isEqualTo(LEVEL_12)
            assertThat(restoredCampaign.gameState.moves).isEqualTo(1)
            assertThat(restoredCampaign.gameState.remainingArrowCount).isEqualTo(cState.remainingArrowCount)
            assertThat(restoredCampaign.gameState.snapshot().removedArrowIds)
                .containsExactlyElementsIn(cState.snapshot().removedArrowIds)
            assertThat(restoredCampaign.taps).isEqualTo(cTaps)

            val dailyGen = LevelGenerator.generateFromSeed(DAILY_SEED, DifficultyBand.MEDIUM, "daily-$DATE_DEC_01")
            val dState = GameState(dailyGen.level)
            val dArrow = dState.removable().first()
            assertThat(dState.tap(dArrow)).isEqualTo(MoveResult.Escaped)
            restartedRepo.saveSession(
                mode = SessionMode.DAILY,
                levelIndex = null,
                dailyDateUtc = DATE_DEC_01,
                seed = DAILY_SEED,
                generatorVersion = 1,
                gameState = dState,
                taps = listOf(TapEvent(TAP_T2_MS, dArrow)),
                elapsedMs = TAP_T2_MS,
                isRankedAttempt = true,
            )

            val restoredDaily = restartedRepo.restoreSession(SessionMode.DAILY) { dailyGen.level }
            assertThat(restoredDaily).isNotNull()
            assertThat(restoredDaily!!.dailyDateUtc).isEqualTo(DATE_DEC_01)
            assertThat(restoredDaily.isRankedAttempt).isTrue()
            assertThat(restoredDaily.gameState.moves).isEqualTo(1)
        }

    @Test
    fun `T1-F14-03 user settings persist and security store resists 72h device clock tampering`() =
        runTest(dispatchers.testDispatcher) {
            val settingsRepo = UserSettingsRepository(context, dispatchers)
            settingsRepo.clearAll()
            settingsRepo.setLanguage("hi")
            settingsRepo.setThemeId("midnight")
            settingsRepo.setColorblindMode(ColorblindMode.COLORBLIND)
            settingsRepo.setReducedMotion(true)
            settingsRepo.setAgeVerification(ageVerified13Plus = true)

            val loaded = settingsRepo.settings.first()
            assertThat(loaded.language).isEqualTo("hi")
            assertThat(loaded.themeId).isEqualTo("midnight")
            assertThat(loaded.colorblindMode).isEqualTo(ColorblindMode.COLORBLIND)
            assertThat(loaded.reducedMotion).isTrue()
            assertThat(loaded.ageVerified13Plus).isTrue()

            // Anchor server clock on Dec 1, then tamper device wall clock +72 hours
            securityStore.recordServerClockAnchor(DEC_01_EPOCH_MS)
            timeProvider.setEpochMs(DEC_01_EPOCH_MS + HOURS_72_MS)
            assertThat(dailyRepo.currentServerUtcDate()).isEqualTo(LocalDate.parse(DATE_DEC_01))

            // Advancing real uptime by 2h remains on Dec 1
            timeProvider.setElapsedRealtimeMs(INITIAL_ELAPSED_MS + HOURS_2_MS)
            assertThat(securityStore.currentServerEpochMs()).isEqualTo(DEC_01_EPOCH_MS + HOURS_2_MS)
            settingsRepo.clearAll()
        }

    @Test
    fun `T1-F17-03 offline daily queue retries transient 503 then syncs score rank and analytics`() =
        runTest(dispatchers.testDispatcher) {
            val challenge = dailyRepo.getTodayChallenge()
            assertThat(challenge.fromServer).isTrue()

            val generated =
                LevelGenerator.generateFromSeed(challenge.seed, DifficultyBand.MEDIUM, "daily-${challenge.dateUtc}")
            val taps = generated.solutionOrder.mapIndexed { idx, id -> TapEvent((idx + 1) * TAP_T1_MS, id) }
            val replay = ReplayValidator.replay(generated.level, taps)
            assertThat(replay.won).isTrue()

            offlineMode = true
            val offlineOutcome =
                dailyRepo.submitDailyReplay(challenge.dateUtc, taps, replay, challenge.parTimeMs)
            assertThat(offlineOutcome).isInstanceOf(AppResult.Success::class.java)
            val queued = (offlineOutcome as AppResult.Success).value
            assertThat(queued.queuedOffline).isTrue()
            assertThat(queued.syncedOnline).isFalse()
            assertThat(queued.streak).isEqualTo(1)
            assertThat(database.pendingSubmissionDao().getPending()).hasSize(1)

            // Transient 503 -> DailySyncWorker returns retry and keeps submission pending
            offlineMode = false
            transientServerError = true
            val retryResult = buildDailyWorker().doWork()
            assertThat(retryResult).isEqualTo(ListenableWorker.Result.retry())
            assertThat(database.pendingSubmissionDao().getPending()).hasSize(1)

            // Advance elapsed uptime past backoff and recover server -> syncs verified score & emits analytics
            transientServerError = false
            timeProvider.advanceBy(HOURS_2_MS)
            val successResult = buildDailyWorker().doWork()
            assertThat(successResult).isEqualTo(ListenableWorker.Result.success())
            assertThat(database.pendingSubmissionDao().getPending()).isEmpty()

            val persistedResult = database.dailyDao().getResult(challenge.dateUtc)
            assertThat(persistedResult?.status).isEqualTo(DailyResultEntity.STATUS_VERIFIED)
            assertThat(persistedResult?.score).isEqualTo(SERVER_SCORE_DEFAULT)
            assertThat(persistedResult?.rank).isEqualTo(SERVER_RANK_DEFAULT)
            assertThat(analyticsTracker.recordedEvents().filterIsInstance<AnalyticsEvent.DailySubmit>()).hasSize(1)
            assertThat(analyticsTracker.recordedEvents().filterIsInstance<AnalyticsEvent.StreakUpdate>()).isNotEmpty()
        }

    @Test
    fun `T1-F17-04 expired 25h offline window rolls back provisional streak and progress worker syncs`() =
        runTest(dispatchers.testDispatcher) {
            val challenge = dailyRepo.getTodayChallenge()
            val generated =
                LevelGenerator.generateFromSeed(challenge.seed, DifficultyBand.MEDIUM, "daily-${challenge.dateUtc}")
            val taps = generated.solutionOrder.mapIndexed { idx, id -> TapEvent((idx + 1) * TAP_T1_MS, id) }
            val replay = ReplayValidator.replay(generated.level, taps)

            offlineMode = true
            dailyRepo.submitDailyReplay(challenge.dateUtc, taps, replay, challenge.parTimeMs)
            assertThat(database.dailyDao().getStreak()?.currentStreak).isEqualTo(1)

            // Advance 49 hours (25h past Dec 1 day end -> grace window expired)
            offlineMode = false
            timeProvider.advanceBy(HOURS_49_MS)
            val result = buildDailyWorker().doWork()
            assertThat(result).isEqualTo(ListenableWorker.Result.success())

            val pendingAll = database.pendingSubmissionDao().getPending()
            assertThat(pendingAll).isEmpty()
            val dailyRow = database.dailyDao().getResult(challenge.dateUtc)
            assertThat(dailyRow?.status).isEqualTo(DailyResultEntity.STATUS_EXPIRED)
            assertThat(database.dailyDao().getStreak()?.currentStreak).isEqualTo(0)

            // ProgressSyncWorker syncs dirty campaign progress cleanly
            progressRepo.recordLevelWin(levelIndex = 1, stars = THREE, mistakes = 0, timeMs = PAR_TIME_MS)
            val progressResult = buildProgressWorker().doWork()
            assertThat(progressResult).isEqualTo(ListenableWorker.Result.success())
        }

    private fun buildDailyWorker(): DailySyncWorker =
        TestListenableWorkerBuilder<DailySyncWorker>(context)
            .setWorkerFactory(
                object : WorkerFactory() {
                    override fun createWorker(
                        appContext: Context,
                        workerClassName: String,
                        workerParameters: WorkerParameters,
                    ): ListenableWorker =
                        DailySyncWorker(
                            appContext = appContext,
                            params = workerParameters,
                            database = database,
                            pendingSubmissionDao = database.pendingSubmissionDao(),
                            dailyDao = database.dailyDao(),
                            apiClient = apiClient,
                            securityMetadataStore = securityStore,
                            analyticsTracker = analyticsTracker,
                        )
                },
            ).build()

    private fun buildProgressWorker(): ProgressSyncWorker =
        TestListenableWorkerBuilder<ProgressSyncWorker>(context)
            .setWorkerFactory(
                object : WorkerFactory() {
                    override fun createWorker(
                        appContext: Context,
                        workerClassName: String,
                        workerParameters: WorkerParameters,
                    ): ListenableWorker =
                        ProgressSyncWorker(
                            appContext = appContext,
                            params = workerParameters,
                            progressRepository = progressRepo,
                        )
                },
            ).build()

    private fun windowsAwareOpenHelperFactory(): SupportSQLiteOpenHelper.Factory =
        SupportSQLiteOpenHelper.Factory { config ->
            val delegate = FrameworkSQLiteOpenHelperFactory().create(config)
            val fullPath = config.name?.let { config.context.getDatabasePath(it).path }
            object : SupportSQLiteOpenHelper by delegate {
                override val databaseName: String?
                    get() = fullPath ?: delegate.databaseName
            }
        }

    private companion object {
        private const val DEC_01_EPOCH_MS: Long = 1_796_083_200_000L
        private const val INITIAL_ELAPSED_MS: Long = 1_000L
        private const val DAILY_SEED: Long = -8_722_041_454_102_285_012L
        private const val PAR_TIME_MS: Long = 18_000L
        private const val SERVER_SCORE_DEFAULT: Int = 1_140
        private const val SERVER_RANK_DEFAULT: Int = 3
        private const val HASH_LEN: Int = 64
        private const val VERSION_3: Int = 3
        private const val THREE: Int = 3
        private const val LEVEL_7: Int = 7
        private const val LEVEL_12: Int = 12
        private const val TAP_T1_MS: Long = 300L
        private const val TAP_T2_MS: Long = 600L
        private const val HOURS_2_MS: Long = 2L * 3_600_000L
        private const val HOURS_49_MS: Long = 49L * 3_600_000L
        private const val HOURS_72_MS: Long = 72L * 3_600_000L
        private const val DATE_DEC_01: String = "2026-12-01"
    }
}
