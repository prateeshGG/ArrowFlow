package com.arrowflow.core.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.arrowflow.core.common.coroutines.TestDispatcherProvider
import com.arrowflow.core.common.time.FakeTimeProvider
import com.arrowflow.core.data.local.security.LocalSecurityMetadataStore
import com.arrowflow.core.data.local.settings.ColorblindMode
import com.arrowflow.core.data.local.settings.UserSettingsRepository
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class UserSettingsAndSecurityStoreTest {
    private val dispatchers = TestDispatcherProvider()

    @Test
    fun userSettingsPersistsInDatastoreFolderAndClampsAnimationSpeed() =
        runTest(dispatchers.testDispatcher) {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val repo = UserSettingsRepository(context, dispatchers)

            repo.setSoundEnabled(false)
            repo.setHapticsEnabled(false)
            repo.setLanguage("hi")
            repo.setColorblindMode(ColorblindMode.COLORBLIND)
            repo.setReducedMotion(true)
            repo.setAnimationSpeed(2.5f)
            repo.setBatterySaverMode(true)
            repo.setAgeVerification(ageVerified13Plus = true, birthYear = 2000)
            repo.setScreenReaderHints(true)
            repo.setNotificationsOptIn(true)
            repo.markNotificationPromptedAfterFirstWin()
            repo.recordSessionStart()
            assertThat(repo.settings.first().firstSession).isTrue()
            repo.recordSessionStart()

            val loaded = repo.settings.first()
            assertThat(loaded.soundEnabled).isFalse()
            assertThat(loaded.hapticsEnabled).isFalse()
            assertThat(loaded.language).isEqualTo("hi")
            assertThat(loaded.colorblindMode).isEqualTo(ColorblindMode.COLORBLIND)
            assertThat(loaded.reducedMotion).isTrue()
            assertThat(loaded.animationSpeed).isEqualTo(1.5f)
            assertThat(loaded.batterySaverMode).isTrue()
            assertThat(loaded.ageVerified13Plus).isTrue()
            assertThat(loaded.birthYear).isEqualTo(2000)
            assertThat(loaded.screenReaderHints).isTrue()
            assertThat(loaded.notificationsOptIn).isTrue()
            assertThat(loaded.notificationPromptedAfterFirstWin).isTrue()
            assertThat(loaded.sessionCounter).isEqualTo(2)
            assertThat(loaded.firstSession).isFalse()

            val expectedFile = File(context.filesDir, "datastore/user_settings.preferences_pb")
            assertThat(expectedFile.exists()).isTrue()
        }

    @Test
    fun securityMetadataStoreLivesOutsideDatastoreAndIgnoresDeviceClockJumps() =
        runTest(dispatchers.testDispatcher) {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val timeProvider = FakeTimeProvider(initialEpochMs = 1_796_083_200_000L, initialElapsedMs = 10_000L)
            val store = LocalSecurityMetadataStore(context, dispatchers, timeProvider)

            store.recordServerClockAnchor(serverTimeMs = 1_796_083_200_000L)
            store.update { it.copy(cachedUid = "uid_secret_123") }

            // Tamper device wall clock forward by +72 hours while monotonic clock advances only 5 seconds
            timeProvider.setEpochMs(1_796_083_200_000L + 72 * 3_600_000L)
            timeProvider.setElapsedRealtimeMs(15_000L)

            assertThat(store.currentServerEpochMs()).isEqualTo(1_796_083_205_000L)

            val noBackupFile = File(context.noBackupFilesDir, LocalSecurityMetadataStore.FILE_NAME)
            assertThat(noBackupFile.exists()).isTrue()
            assertThat(noBackupFile.absolutePath).doesNotContain("datastore")
        }
}
