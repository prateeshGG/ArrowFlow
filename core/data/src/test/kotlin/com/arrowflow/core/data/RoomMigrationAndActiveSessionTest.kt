package com.arrowflow.core.data

import android.content.Context
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.arrowflow.core.common.coroutines.TestDispatcherProvider
import com.arrowflow.core.common.time.FakeTimeProvider
import com.arrowflow.core.data.local.db.ActiveSessionEntity
import com.arrowflow.core.data.local.db.ArrowFlowDatabase
import com.arrowflow.core.data.repository.ActiveSessionRepository
import com.arrowflow.core.data.repository.SessionMode
import com.arrowflow.core.engine.GameState
import com.arrowflow.core.engine.MoveResult
import com.arrowflow.core.engine.TapEvent
import com.arrowflow.core.levelgen.LevelGenerator
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RoomMigrationAndActiveSessionTest {
    @get:Rule
    val migrationHelper: MigrationTestHelper =
        MigrationTestHelper(
            InstrumentationRegistry.getInstrumentation(),
            ArrowFlowDatabase::class.java,
            emptyList(),
            windowsAwareOpenHelperFactory(),
        )

    private lateinit var database: ArrowFlowDatabase
    private val dispatchers = TestDispatcherProvider()
    private val timeProvider = FakeTimeProvider()
    private lateinit var activeSessionRepository: ActiveSessionRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database =
            Room
                .inMemoryDatabaseBuilder(context, ArrowFlowDatabase::class.java)
                .allowMainThreadQueries()
                .build()
        activeSessionRepository =
            ActiveSessionRepository(
                activeSessionDao = database.activeSessionDao(),
                dispatchers = dispatchers,
                timeProvider = timeProvider,
            )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun migration1To2PreservesProgressDataAndAddsLastSyncedColumn() {
        val dbName = "migration-test.db"
        migrationHelper.createDatabase(dbName, 1).use { dbV1 ->
            dbV1.execSQL(
                "INSERT INTO progress " +
                    "(level_index, best_stars, best_mistakes, best_time_ms, " +
                    "completed_at_ms, generator_version, dirty) " +
                    "VALUES (4, 3, 0, 9500, 1767225600000, 1, 1)",
            )
        }

        val migrated =
            migrationHelper.runMigrationsAndValidate(
                dbName,
                2,
                true,
                ArrowFlowDatabase.MIGRATION_1_2,
            )
        val cursor =
            migrated.query(
                "SELECT level_index, best_stars, last_synced_at_ms FROM progress WHERE level_index = 4",
            )
        cursor.use { c ->
            assertThat(c.moveToFirst()).isTrue()
            assertThat(c.getInt(0)).isEqualTo(4)
            assertThat(c.getInt(1)).isEqualTo(3)
            assertThat(c.isNull(2)).isTrue()
        }
        migrated.close()
    }

    @Test
    fun migration2To3PreservesPendingSubmissionsAndAddsRollbackColumn() {
        val dbName = "migration-2-3-test.db"
        migrationHelper.createDatabase(dbName, 2).use { dbV2 ->
            dbV2.execSQL(
                "INSERT INTO pending_submissions " +
                    "(id, date_utc, taps_json, integrity_token, created_at_ms, " +
                    "day_end_epoch_ms, attempts, status, last_error_code, next_retry_at_ms) " +
                    "VALUES ('sub_1', '2026-12-01', '[]', NULL, 1000, 2000, 0, 'PENDING', NULL, 1000)",
            )
        }

        val migrated =
            migrationHelper.runMigrationsAndValidate(
                dbName,
                3,
                true,
                ArrowFlowDatabase.MIGRATION_2_3,
            )
        val cursor =
            migrated.query(
                "SELECT id, date_utc, rollback_json FROM pending_submissions WHERE id = 'sub_1'",
            )
        cursor.use { c ->
            assertThat(c.moveToFirst()).isTrue()
            assertThat(c.getString(0)).isEqualTo("sub_1")
            assertThat(c.getString(1)).isEqualTo("2026-12-01")
            assertThat(c.isNull(2)).isTrue()
        }
        migrated.close()
    }

    @Test
    fun activeSessionSavesAndRestoresLevel101AcrossProcessDeath() =
        runTest(dispatchers.testDispatcher) {
            val generated = LevelGenerator.generateCampaignLevel(101)
            val state = GameState(generated.level)
            val firstRemovable = generated.solutionOrder.first()
            val secondRemovable = generated.solutionOrder[1]
            val blockedCandidate =
                generated.level.arrows
                    .firstOrNull { it.id !in state.removable() }
                    ?.id

            assertThat(state.tap(firstRemovable)).isEqualTo(MoveResult.Escaped)
            val taps = mutableListOf(TapEvent(tMs = 400L, arrowId = firstRemovable))
            if (blockedCandidate != null) {
                val blocked = state.tap(blockedCandidate)
                assertThat(blocked).isInstanceOf(MoveResult.Blocked::class.java)
                taps.add(TapEvent(tMs = 900L, arrowId = blockedCandidate))
            }
            assertThat(state.tap(secondRemovable)).isEqualTo(MoveResult.Escaped)
            taps.add(TapEvent(tMs = 1_400L, arrowId = secondRemovable))

            activeSessionRepository.saveSession(
                mode = SessionMode.CAMPAIGN,
                levelIndex = 101,
                dailyDateUtc = null,
                seed = generated.level.seed,
                generatorVersion = generated.level.meta.generatorVersion,
                gameState = state,
                taps = taps,
                elapsedMs = 1_400L,
            )

            val restored =
                activeSessionRepository.restoreSession(SessionMode.CAMPAIGN) {
                    generated.level
                }
            assertThat(restored).isNotNull()
            assertThat(restored!!.levelIndex).isEqualTo(101)
            assertThat(restored.gameState.moves).isEqualTo(2)
            assertThat(restored.gameState.lives).isEqualTo(state.lives)
            assertThat(restored.gameState.mistakes).isEqualTo(state.mistakes)
            assertThat(restored.taps).isEqualTo(taps)
        }

    @Test
    fun corruptActiveSessionRowIsClearedSafely() =
        runTest(dispatchers.testDispatcher) {
            database.activeSessionDao().upsert(
                ActiveSessionEntity(
                    sessionKey = ActiveSessionEntity.KEY_CAMPAIGN,
                    levelId = "corrupt",
                    snapshotJson = "{not-valid-json",
                    tapsJson = "[]",
                ),
            )
            val restored =
                activeSessionRepository.restoreSession(SessionMode.CAMPAIGN) {
                    LevelGenerator.generateCampaignLevel(1).level
                }
            assertThat(restored).isNull()
            assertThat(database.activeSessionDao().get(ActiveSessionEntity.KEY_CAMPAIGN)).isNull()
        }

    private companion object {
        // Room 2.8 SupportSQLiteDriver.open checks substringAfterLast('/'), failing on Windows '\' paths.
        private fun windowsAwareOpenHelperFactory(): SupportSQLiteOpenHelper.Factory =
            SupportSQLiteOpenHelper.Factory { config ->
                val delegate = FrameworkSQLiteOpenHelperFactory().create(config)
                val fullPath = config.name?.let { config.context.getDatabasePath(it).path }
                object : SupportSQLiteOpenHelper by delegate {
                    override val databaseName: String?
                        get() = fullPath ?: delegate.databaseName
                }
            }
    }
}
