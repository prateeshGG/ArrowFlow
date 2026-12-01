package com.arrowflow.core.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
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
import com.arrowflow.core.data.local.db.InventoryEntity
import com.arrowflow.core.data.local.db.PendingSubmissionEntity
import com.arrowflow.core.data.local.security.LocalSecurityMetadataStore
import com.arrowflow.core.data.remote.ArrowFlowApiClient
import com.arrowflow.core.data.remote.DailySubmitResponseDto
import com.arrowflow.core.data.remote.DailyTodayResponseDto
import com.arrowflow.core.data.remote.ErrorDetailDto
import com.arrowflow.core.data.remote.ErrorResponseDto
import com.arrowflow.core.data.remote.InventoryDto
import com.arrowflow.core.data.remote.ProgressGetResponseDto
import com.arrowflow.core.data.remote.ProgressSyncRequestDto
import com.arrowflow.core.data.remote.ProgressSyncResponseDto
import com.arrowflow.core.data.remote.StreakDto
import com.arrowflow.core.data.repository.DailyChallengeRepository
import com.arrowflow.core.data.repository.ProgressRepository
import com.arrowflow.core.data.security.FakeAuthTokenProvider
import com.arrowflow.core.data.security.FakeIntegrityTokenProvider
import com.arrowflow.core.data.sync.DailySyncWorker
import com.arrowflow.core.data.sync.ProgressSyncWorker
import com.arrowflow.core.engine.ReplayResult
import com.arrowflow.core.engine.TapEvent
import com.google.common.truth.Truth.assertThat
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.time.LocalDate
import java.time.YearMonth

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DailyChallengeAndWorkersTest {
    private lateinit var context: Context
    private lateinit var database: ArrowFlowDatabase
    private lateinit var securityStore: LocalSecurityMetadataStore
    private lateinit var progressRepo: ProgressRepository
    private lateinit var dailyRepo: DailyChallengeRepository
    private lateinit var apiClient: ArrowFlowApiClient

    private val analyticsTracker = FakeAnalyticsTracker()
    private val timeProvider = FakeTimeProvider(initialEpochMs = 1_796_083_200_000L, initialElapsedMs = 1_000L)
    private val dispatchers = TestDispatcherProvider()
    private val json = ArrowFlowApiClient.DEFAULT_JSON
    private val jsonHeaders = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())

    private var simulateOffline = false
    private var submitStatusOverride: HttpStatusCode? = null
    private var submitErrorCodeOverride: String? = null
    private var serverScoreToReturn = 1_120
    private var serverRankToReturn = 4
    private var serverStreakToReturn = 1
    private var serverProgressInventory = InventoryDto(100, 4, 3, 3, 1, listOf("default"))
    private var lastSyncRequest: ProgressSyncRequestDto? = null
    private var syncShouldReflectHintDeltas = false

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        database =
            Room
                .inMemoryDatabaseBuilder(context, ArrowFlowDatabase::class.java)
                .allowMainThreadQueries()
                .build()
        securityStore = LocalSecurityMetadataStore(context, dispatchers, timeProvider)
        val httpClient =
            HttpClient(MockEngine { req -> handleMockRequest(req) }) {
                install(ContentNegotiation) { json(json) }
            }
        apiClient =
            ArrowFlowApiClient(
                httpClient = httpClient,
                baseUrl = "https://mock.arrowflow.test",
                authTokenProvider = FakeAuthTokenProvider(),
                integrityTokenProvider = FakeIntegrityTokenProvider(),
                dispatchers = dispatchers,
                json = json,
            )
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
        analyticsTracker.clear()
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
    }

    @After
    fun tearDown() {
        runTest(dispatchers.testDispatcher) { securityStore.clear() }
        database.close()
    }

    @Test
    fun offlineSubmissionQueuesAndDailySyncWorkerOverridesScoreFromServer() =
        runTest(dispatchers.testDispatcher) {
            val challenge = dailyRepo.getTodayChallenge()
            assertThat(challenge.fromServer).isTrue()

            // Device wall clock tampered +72h -> server UTC date stays 2026-12-01
            timeProvider.setEpochMs(1_796_083_200_000L + 72 * 3_600_000L)
            assertThat(dailyRepo.currentServerUtcDate()).isEqualTo(LocalDate.parse("2026-12-01"))

            simulateOffline = true
            val replay =
                ReplayResult(
                    won = true,
                    lost = false,
                    moves = 6,
                    mistakes = 0,
                    stars = 3,
                    elapsedMs = 9_000L,
                    replayHash = "local_hash",
                )
            val outcome =
                dailyRepo.submitDailyReplay(
                    dateUtc = "2026-12-01",
                    taps = listOf(TapEvent(200L, 1)),
                    replayResult = replay,
                    parTimeMs = challenge.parTimeMs,
                ) as AppResult.Success
            assertThat(outcome.value.queuedOffline).isTrue()
            assertThat(outcome.value.syncedOnline).isFalse()
            assertThat(database.pendingSubmissionDao().getPending()).hasSize(1)
            assertThat(analyticsTracker.recordedEvents())
                .containsExactly(AnalyticsEvent.StreakUpdate(streak = 1))

            // Duplicate submission on same UTC date does NOT double-count streak
            dailyRepo.submitDailyReplay("2026-12-01", listOf(TapEvent(200L, 1)), replay, challenge.parTimeMs)
            assertThat(database.dailyDao().getStreak()?.currentStreak).isEqualTo(1)
            assertThat(analyticsTracker.recordedEvents())
                .containsExactly(AnalyticsEvent.StreakUpdate(streak = 1))

            // Return online within 24h window -> DailySyncWorker overrides score & rank from server
            simulateOffline = false
            timeProvider.advanceBy(12 * 3_600_000L)
            serverScoreToReturn = 1_145
            serverRankToReturn = 2

            val workResult = buildDailyWorker().doWork()
            assertThat(workResult).isEqualTo(ListenableWorker.Result.success())
            assertThat(database.pendingSubmissionDao().getPending()).isEmpty()
            val synced = database.dailyDao().getResult("2026-12-01")!!
            assertThat(synced.status).isEqualTo(DailyResultEntity.STATUS_VERIFIED)
            assertThat(synced.score).isEqualTo(1_145)
            assertThat(synced.rank).isEqualTo(2)
            assertThat(analyticsTracker.recordedEvents())
                .containsExactly(
                    AnalyticsEvent.StreakUpdate(streak = 1),
                    AnalyticsEvent.DailySubmit(score = 1_145, rank = 2),
                    AnalyticsEvent.StreakUpdate(streak = 1),
                ).inOrder()
        }

    @Test
    fun streakFreezeBridgesSingleMissedDayAndMilestonesAwardOnce() =
        runTest(dispatchers.testDispatcher) {
            database.inventoryDao().upsert(InventoryEntity(streakFreezes = 1))
            val replay =
                ReplayResult(
                    won = true,
                    lost = false,
                    moves = 3,
                    mistakes = 0,
                    stars = 3,
                    elapsedMs = 5_000L,
                    replayHash = "h",
                )

            serverStreakToReturn = 1
            dailyRepo.submitDailyReplay("2026-12-01", listOf(TapEvent(200L, 1)), replay, 5_000L)
            serverStreakToReturn = 2
            dailyRepo.submitDailyReplay("2026-12-02", listOf(TapEvent(200L, 1)), replay, 5_000L)
            // Miss 2026-12-03, complete 2026-12-04 -> streak freeze bridges -> streak 3 & milestone 3 awarded
            serverStreakToReturn = 3
            val day4 =
                dailyRepo.submitDailyReplay("2026-12-04", listOf(TapEvent(200L, 1)), replay, 5_000L)
                    as AppResult.Success

            assertThat(day4.value.streak).isEqualTo(3)
            assertThat(database.dailyDao().getStreak()?.currentStreak).isEqualTo(3)
            assertThat(day4.value.unlockedMilestones).containsExactly(3)
            assertThat(database.inventoryDao().getInventory()?.streakFreezes).isEqualTo(0)
            assertThat(database.inventoryDao().getInventory()?.hints).isEqualTo(4)

            val calendar = dailyRepo.getCalendarMonth(YearMonth.of(2026, 12))
            val dec3 = calendar.first { it.dateUtc == "2026-12-03" }
            assertThat(dec3.isFreezeBridged).isTrue()
            assertThat(dec3.completed).isFalse()
            assertThat(analyticsTracker.recordedEvents())
                .containsAtLeast(
                    AnalyticsEvent.DailySubmit(score = 1_120, rank = 4),
                    AnalyticsEvent.StreakUpdate(streak = 1),
                    AnalyticsEvent.StreakUpdate(streak = 2),
                    AnalyticsEvent.StreakUpdate(streak = 3),
                ).inOrder()
        }

    @Test
    fun dailySyncWorkerExpiresAfter24hAndStopsRetryingOn422ReplayError() =
        runTest(dispatchers.testDispatcher) {
            val dec1End = DailyChallengeRepository.dayEndEpochMs(LocalDate.parse("2026-12-01"))
            securityStore.recordServerClockAnchor(dec1End + 25 * 3_600_000L)
            database.dailyDao().upsertResult(
                DailyResultEntity(dateUtc = "2026-12-01", status = DailyResultEntity.STATUS_LOCAL_PENDING),
            )
            database.pendingSubmissionDao().upsert(
                PendingSubmissionEntity(
                    id = "sub_expired",
                    dateUtc = "2026-12-01",
                    tapsJson = "[]",
                    createdAtMs = dec1End,
                    dayEndEpochMs = dec1End,
                ),
            )
            assertThat(buildDailyWorker().doWork()).isEqualTo(ListenableWorker.Result.success())
            assertThat(database.pendingSubmissionDao().getById("sub_expired")?.status)
                .isEqualTo(PendingSubmissionEntity.STATUS_EXPIRED)
            assertThat(database.dailyDao().getResult("2026-12-01")?.status)
                .isEqualTo(DailyResultEntity.STATUS_EXPIRED)

            val dec2End = DailyChallengeRepository.dayEndEpochMs(LocalDate.parse("2026-12-02"))
            securityStore.recordServerClockAnchor(dec2End + 1_000L)
            database.dailyDao().upsertResult(
                DailyResultEntity(dateUtc = "2026-12-02", status = DailyResultEntity.STATUS_LOCAL_PENDING),
            )
            database.pendingSubmissionDao().upsert(
                PendingSubmissionEntity(
                    id = "sub_422",
                    dateUtc = "2026-12-02",
                    tapsJson = """[{"tMs":50,"arrowId":1}]""",
                    createdAtMs = dec2End,
                    dayEndEpochMs = dec2End,
                ),
            )
            submitStatusOverride = HttpStatusCode.UnprocessableEntity
            submitErrorCodeOverride = "REPLAY_IMPLAUSIBLE_TIMING"
            assertThat(buildDailyWorker().doWork()).isEqualTo(ListenableWorker.Result.success())
            assertThat(database.pendingSubmissionDao().getById("sub_422")?.status)
                .isEqualTo(PendingSubmissionEntity.STATUS_FAILED_TERMINAL)
            assertThat(database.dailyDao().getResult("2026-12-02")?.status)
                .isEqualTo(DailyResultEntity.STATUS_REJECTED)
        }

    @Test
    fun progressSyncWorkerSyncsSuccessAndRetriesWhenOffline() =
        runTest(dispatchers.testDispatcher) {
            progressRepo.recordLevelWin(levelIndex = 1, stars = 3, mistakes = 0, timeMs = 8_000L)
            simulateOffline = true
            assertThat(buildProgressWorker().doWork()).isEqualTo(ListenableWorker.Result.retry())

            simulateOffline = false
            assertThat(buildProgressWorker().doWork()).isEqualTo(ListenableWorker.Result.success())
            assertThat(database.progressDao().getByLevel(1)?.dirty).isFalse()
            assertThat(database.inventoryDao().getInventory()?.maxLevel).isEqualTo(5)
        }

    @Test
    fun milestoneBonusHintsEmitIdempotentDeltaAndSurviveProgressSync() =
        runTest(dispatchers.testDispatcher) {
            database.inventoryDao().upsert(InventoryEntity(streakFreezes = 1))
            val replay =
                ReplayResult(
                    won = true,
                    lost = false,
                    moves = 3,
                    mistakes = 0,
                    stars = 3,
                    elapsedMs = 5_000L,
                    replayHash = "h",
                )

            serverStreakToReturn = 1
            dailyRepo.submitDailyReplay("2026-12-01", listOf(TapEvent(200L, 1)), replay, 5_000L)
            serverStreakToReturn = 2
            dailyRepo.submitDailyReplay("2026-12-02", listOf(TapEvent(200L, 1)), replay, 5_000L)
            serverStreakToReturn = 3
            dailyRepo.submitDailyReplay("2026-12-03", listOf(TapEvent(200L, 1)), replay, 5_000L)

            assertThat(database.inventoryDao().getInventory()?.hints).isEqualTo(4)
            val unsyncedBefore = database.inventoryDeltaDao().getUnsynced()
            assertThat(unsyncedBefore.map { it.deltaId }).contains("streak_milestone_hints:3")

            syncShouldReflectHintDeltas = true
            serverProgressInventory =
                InventoryDto(
                    coins = 0,
                    hints = 3,
                    undos = 3,
                    lives = 3,
                    streakFreezes = 1,
                    unlockedThemes = listOf("default"),
                )
            val syncResult = progressRepo.syncProgress()
            assertThat(syncResult).isInstanceOf(AppResult.Success::class.java)
            assertThat(lastSyncRequest?.inventoryDeltas?.map { it.deltaId })
                .contains("streak_milestone_hints:3")
            assertThat(database.inventoryDao().getInventory()?.hints).isEqualTo(4)
            assertThat(database.inventoryDeltaDao().getUnsynced()).isEmpty()
        }

    @Test
    fun online422RejectionMarksRejectedAndDoesNotGrantStreakFreezeOrMilestones() =
        runTest(dispatchers.testDispatcher) {
            database.inventoryDao().upsert(InventoryEntity(streakFreezes = 1, hints = 3))
            val replay =
                ReplayResult(
                    won = true,
                    lost = false,
                    moves = 3,
                    mistakes = 0,
                    stars = 3,
                    elapsedMs = 5_000L,
                    replayHash = "h",
                )
            serverStreakToReturn = 1
            dailyRepo.submitDailyReplay("2026-12-01", listOf(TapEvent(200L, 1)), replay, 5_000L)
            serverStreakToReturn = 2
            dailyRepo.submitDailyReplay("2026-12-02", listOf(TapEvent(200L, 1)), replay, 5_000L)

            submitStatusOverride = HttpStatusCode.UnprocessableEntity
            submitErrorCodeOverride = "REPLAY_IMPLAUSIBLE_TIMING"
            val rejected =
                dailyRepo.submitDailyReplay("2026-12-04", listOf(TapEvent(10L, 1)), replay, 5_000L)
            assertThat(rejected).isInstanceOf(AppResult.Error::class.java)

            assertThat(database.dailyDao().getResult("2026-12-04")?.status)
                .isEqualTo(DailyResultEntity.STATUS_REJECTED)
            assertThat(database.dailyDao().getResult("2026-12-03")).isNull()
            val streak = database.dailyDao().getStreak()!!
            assertThat(streak.currentStreak).isEqualTo(2)
            assertThat(streak.lastCompletedDateUtc).isEqualTo("2026-12-02")
            val inv = database.inventoryDao().getInventory()!!
            assertThat(inv.streakFreezes).isEqualTo(1)
            assertThat(inv.hints).isEqualTo(3)
            assertThat(inv.claimedMilestonesCsv).isEmpty()
            assertThat(database.inventoryDeltaDao().getAll()).isEmpty()
        }

    @Test
    fun offline422RejectionViaDailySyncWorkerRollsBackStreakFreezeAndMilestones() =
        runTest(dispatchers.testDispatcher) {
            database.inventoryDao().upsert(InventoryEntity(streakFreezes = 1, hints = 3))
            val replay =
                ReplayResult(
                    won = true,
                    lost = false,
                    moves = 3,
                    mistakes = 0,
                    stars = 3,
                    elapsedMs = 5_000L,
                    replayHash = "h",
                )
            serverStreakToReturn = 1
            dailyRepo.submitDailyReplay("2026-12-01", listOf(TapEvent(200L, 1)), replay, 5_000L)
            serverStreakToReturn = 2
            dailyRepo.submitDailyReplay("2026-12-02", listOf(TapEvent(200L, 1)), replay, 5_000L)

            simulateOffline = true
            val queued =
                dailyRepo.submitDailyReplay("2026-12-04", listOf(TapEvent(10L, 1)), replay, 5_000L)
            assertThat(queued).isInstanceOf(AppResult.Success::class.java)
            assertThat(database.dailyDao().getStreak()?.currentStreak).isEqualTo(3)
            assertThat(database.inventoryDao().getInventory()?.hints).isEqualTo(4)
            assertThat(database.inventoryDao().getInventory()?.streakFreezes).isEqualTo(0)

            simulateOffline = false
            submitStatusOverride = HttpStatusCode.UnprocessableEntity
            submitErrorCodeOverride = "REPLAY_IMPLAUSIBLE_TIMING"
            assertThat(buildDailyWorker().doWork()).isEqualTo(ListenableWorker.Result.success())

            assertThat(database.dailyDao().getResult("2026-12-04")?.status)
                .isEqualTo(DailyResultEntity.STATUS_REJECTED)
            assertThat(database.dailyDao().getResult("2026-12-03")).isNull()
            val streak = database.dailyDao().getStreak()!!
            assertThat(streak.currentStreak).isEqualTo(2)
            assertThat(streak.lastCompletedDateUtc).isEqualTo("2026-12-02")
            val inv = database.inventoryDao().getInventory()!!
            assertThat(inv.streakFreezes).isEqualTo(1)
            assertThat(inv.hints).isEqualTo(3)
            assertThat(inv.claimedMilestonesCsv).isEmpty()
            assertThat(database.inventoryDeltaDao().getAll()).isEmpty()
        }

    @Test
    fun fetchRemoteProgressPreservesUnsyncedLocalCoinAndHintDeltas() =
        runTest(dispatchers.testDispatcher) {
            progressRepo.applyInventoryDelta(ProgressRepository.ITEM_COINS, 30, "local_level_win")
            progressRepo.applyInventoryDelta(ProgressRepository.ITEM_HINTS, 2, "local_reward")
            serverProgressInventory =
                InventoryDto(
                    coins = 100,
                    hints = 3,
                    undos = 3,
                    lives = 3,
                    streakFreezes = 0,
                    unlockedThemes = listOf("default"),
                )

            val fetched = progressRepo.fetchRemoteProgress()
            assertThat(fetched).isInstanceOf(AppResult.Success::class.java)

            val inv = progressRepo.getOrCreateInventory()
            assertThat(inv.coins).isEqualTo(130)
            assertThat(inv.hints).isEqualTo(5)
            assertThat(database.inventoryDeltaDao().getUnsynced()).hasSize(2)
        }

    @Test
    fun online400SubmissionWindowExpiredMarksExpiredAndDoesNotGrantStreakFreezeOrMilestones() =
        runTest(dispatchers.testDispatcher) {
            database.inventoryDao().upsert(InventoryEntity(streakFreezes = 1, hints = 3))
            val replay =
                ReplayResult(
                    won = true,
                    lost = false,
                    moves = 3,
                    mistakes = 0,
                    stars = 3,
                    elapsedMs = 5_000L,
                    replayHash = "h",
                )
            serverStreakToReturn = 1
            dailyRepo.submitDailyReplay("2026-12-01", listOf(TapEvent(200L, 1)), replay, 5_000L)
            serverStreakToReturn = 2
            dailyRepo.submitDailyReplay("2026-12-02", listOf(TapEvent(200L, 1)), replay, 5_000L)

            submitStatusOverride = HttpStatusCode.BadRequest
            submitErrorCodeOverride = "SUBMISSION_WINDOW_EXPIRED"
            val expired =
                dailyRepo.submitDailyReplay("2026-12-04", listOf(TapEvent(200L, 1)), replay, 5_000L)
            assertThat(expired).isInstanceOf(AppResult.Error::class.java)

            assertThat(database.dailyDao().getResult("2026-12-04")?.status)
                .isEqualTo(DailyResultEntity.STATUS_EXPIRED)
            assertThat(database.dailyDao().getResult("2026-12-03")).isNull()
            val streak = database.dailyDao().getStreak()!!
            assertThat(streak.currentStreak).isEqualTo(2)
            assertThat(streak.lastCompletedDateUtc).isEqualTo("2026-12-02")
            val inv = database.inventoryDao().getInventory()!!
            assertThat(inv.streakFreezes).isEqualTo(1)
            assertThat(inv.hints).isEqualTo(3)
            assertThat(inv.claimedMilestonesCsv).isEmpty()
            assertThat(database.inventoryDeltaDao().getAll()).isEmpty()
        }

    @Test
    fun offline400SubmissionWindowExpiredViaDailySyncWorkerRollsBackStreakFreezeAndMilestones() =
        runTest(dispatchers.testDispatcher) {
            database.inventoryDao().upsert(InventoryEntity(streakFreezes = 1, hints = 3))
            val replay =
                ReplayResult(
                    won = true,
                    lost = false,
                    moves = 3,
                    mistakes = 0,
                    stars = 3,
                    elapsedMs = 5_000L,
                    replayHash = "h",
                )
            serverStreakToReturn = 1
            dailyRepo.submitDailyReplay("2026-12-01", listOf(TapEvent(200L, 1)), replay, 5_000L)
            serverStreakToReturn = 2
            dailyRepo.submitDailyReplay("2026-12-02", listOf(TapEvent(200L, 1)), replay, 5_000L)

            simulateOffline = true
            val queued =
                dailyRepo.submitDailyReplay("2026-12-04", listOf(TapEvent(200L, 1)), replay, 5_000L)
            assertThat(queued).isInstanceOf(AppResult.Success::class.java)

            simulateOffline = false
            submitStatusOverride = HttpStatusCode.BadRequest
            submitErrorCodeOverride = "SUBMISSION_WINDOW_EXPIRED"
            assertThat(buildDailyWorker().doWork()).isEqualTo(ListenableWorker.Result.success())

            assertThat(database.dailyDao().getResult("2026-12-04")?.status)
                .isEqualTo(DailyResultEntity.STATUS_EXPIRED)
            assertThat(database.dailyDao().getResult("2026-12-03")).isNull()
            val streak = database.dailyDao().getStreak()!!
            assertThat(streak.currentStreak).isEqualTo(2)
            assertThat(streak.lastCompletedDateUtc).isEqualTo("2026-12-02")
            val inv = database.inventoryDao().getInventory()!!
            assertThat(inv.streakFreezes).isEqualTo(1)
            assertThat(inv.hints).isEqualTo(3)
            assertThat(inv.claimedMilestonesCsv).isEmpty()
            assertThat(database.inventoryDeltaDao().getAll()).isEmpty()
        }

    @Test
    fun syncedMilestoneDeltaRolledBackOn422CanBeReclaimedLater() =
        runTest(dispatchers.testDispatcher) {
            database.inventoryDao().upsert(InventoryEntity(streakFreezes = 0, hints = 3))
            val replay =
                ReplayResult(
                    won = true,
                    lost = false,
                    moves = 3,
                    mistakes = 0,
                    stars = 3,
                    elapsedMs = 5_000L,
                    replayHash = "h",
                )
            serverStreakToReturn = 1
            dailyRepo.submitDailyReplay("2026-12-01", listOf(TapEvent(200L, 1)), replay, 5_000L)
            serverStreakToReturn = 2
            dailyRepo.submitDailyReplay("2026-12-02", listOf(TapEvent(200L, 1)), replay, 5_000L)

            simulateOffline = true
            dailyRepo.submitDailyReplay("2026-12-03", listOf(TapEvent(10L, 1)), replay, 5_000L)
            simulateOffline = false

            // Progress sync runs before DailySyncWorker, syncing milestone 3 delta to server
            syncShouldReflectHintDeltas = true
            serverProgressInventory = InventoryDto(0, 3, 3, 3, 0, listOf("default"))
            assertThat(progressRepo.syncProgress()).isInstanceOf(AppResult.Success::class.java)
            assertThat(database.inventoryDao().getInventory()?.hints).isEqualTo(4)

            // DailySyncWorker gets 422 -> rolls back streak and emits revert delta for synced milestone 3
            submitStatusOverride = HttpStatusCode.UnprocessableEntity
            submitErrorCodeOverride = "REPLAY_IMPLAUSIBLE_TIMING"
            assertThat(buildDailyWorker().doWork()).isEqualTo(ListenableWorker.Result.success())
            assertThat(database.inventoryDao().getInventory()?.hints).isEqualTo(3)
            assertThat(database.inventoryDao().getInventory()?.claimedMilestonesCsv).isEmpty()

            // Re-submit legitimately on 2026-12-04 -> gap=2 with 0 freezes resets streak, so advance 1-3-4?
            // Instead test sequential valid streak 2026-12-05..2026-12-07 reaches streak 3 again
            submitStatusOverride = null
            submitErrorCodeOverride = null
            serverStreakToReturn = 1
            dailyRepo.submitDailyReplay("2026-12-05", listOf(TapEvent(200L, 1)), replay, 5_000L)
            serverStreakToReturn = 2
            dailyRepo.submitDailyReplay("2026-12-06", listOf(TapEvent(200L, 1)), replay, 5_000L)
            serverStreakToReturn = 3
            dailyRepo.submitDailyReplay("2026-12-07", listOf(TapEvent(200L, 1)), replay, 5_000L)

            assertThat(database.inventoryDao().getInventory()?.hints).isEqualTo(4)
            // Revert (-1) + reclaim (+1) = net 0 on server (4 - 1 + 1 = 4)
            serverProgressInventory = InventoryDto(0, 4, 3, 3, 0, listOf("default"))
            assertThat(progressRepo.syncProgress()).isInstanceOf(AppResult.Success::class.java)
            assertThat(database.inventoryDao().getInventory()?.hints).isEqualTo(4)
        }

    private fun MockRequestHandleScope.handleMockRequest(req: HttpRequestData): HttpResponseData {
        if (simulateOffline) {
            throw IOException("offline")
        }
        return when (req.url.encodedPath) {
            "/v1/daily/today" ->
                respond(
                    json.encodeToString(
                        DailyTodayResponseDto(
                            "2026-12-01",
                            -8_722_041_454_102_285_012L,
                            "TUESDAY",
                            1,
                            6,
                            10_800L,
                            timeProvider.nowEpochMs(),
                        ),
                    ),
                    HttpStatusCode.OK,
                    jsonHeaders,
                )
            "/v1/daily/submit" -> handleSubmitRoute()
            "/v1/progress" ->
                respond(
                    json.encodeToString(
                        ProgressGetResponseDto(
                            maxLevel = 5,
                            levelStars = mapOf(1 to 3),
                            inventory = serverProgressInventory,
                            streak =
                                StreakDto(
                                    current = 1,
                                    best = 1,
                                    lastCompletedDateUtc = null,
                                    freezesAvailable = 0,
                                ),
                        ),
                    ),
                    HttpStatusCode.OK,
                    jsonHeaders,
                )
            "/v1/progress/sync" -> {
                val rawBody = (req.body as OutgoingContent.ByteArrayContent).bytes().decodeToString()
                val syncReq = json.decodeFromString<ProgressSyncRequestDto>(rawBody)
                lastSyncRequest = syncReq
                val hintDeltaSum =
                    if (syncShouldReflectHintDeltas) {
                        syncReq.inventoryDeltas
                            .filter { it.itemType == ProgressRepository.ITEM_HINTS }
                            .sumOf { it.amount }
                    } else {
                        0
                    }
                val respInventory =
                    serverProgressInventory.copy(
                        hints = serverProgressInventory.hints + hintDeltaSum,
                    )
                respond(
                    json.encodeToString(
                        ProgressSyncResponseDto(
                            mergedMaxLevel = 5,
                            mergedLevelStars = mapOf(1 to 3, 2 to 2),
                            inventory = respInventory,
                        ),
                    ),
                    HttpStatusCode.OK,
                    jsonHeaders,
                )
            }
            else -> error("Unhandled route ${req.url.encodedPath}")
        }
    }

    private fun MockRequestHandleScope.handleSubmitRoute(): HttpResponseData {
        val errStatus = submitStatusOverride
        val errCode = submitErrorCodeOverride
        return if (errStatus != null && errCode != null) {
            respond(
                json.encodeToString(ErrorResponseDto(ErrorDetailDto(errCode, "Err $errCode"))),
                errStatus,
                jsonHeaders,
            )
        } else {
            respond(
                json.encodeToString(
                    DailySubmitResponseDto(
                        accepted = true,
                        rank = serverRankToReturn,
                        score = serverScoreToReturn,
                        mistakes = 0,
                        moves = 6,
                        timeMs = 9_000L,
                        streak = serverStreakToReturn,
                        replayHash = "server_hash_1",
                        alreadyRanked = false,
                    ),
                ),
                HttpStatusCode.OK,
                jsonHeaders,
            )
        }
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
}
