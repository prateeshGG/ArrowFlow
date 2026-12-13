package com.arrowflow.core.data.local.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import com.arrowflow.core.common.coroutines.DispatcherProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

public enum class ColorblindMode {
    DEFAULT,
    COLORBLIND,
}

public data class UserSettings(
    public val soundEnabled: Boolean = true,
    public val hapticsEnabled: Boolean = true,
    public val musicEnabled: Boolean = true,
    public val themeId: String = DEFAULT_THEME_ID,
    public val language: String = "",
    public val colorblindMode: ColorblindMode = ColorblindMode.DEFAULT,
    public val reducedMotion: Boolean = false,
    public val animationSpeed: Float = DEFAULT_ANIMATION_SPEED,
    public val batterySaverMode: Boolean = false,
    public val ageVerified13Plus: Boolean? = null,
    public val birthYear: Int? = null,
    public val screenReaderHints: Boolean = false,
    public val notificationsOptIn: Boolean = false,
    public val notificationPromptedAfterFirstWin: Boolean = false,
    public val firstSession: Boolean = true,
    public val sessionCounter: Int = 0,
) {
    public companion object {
        public const val DEFAULT_THEME_ID: String = "default"
        public const val MIN_ANIMATION_SPEED: Float = 0.5f
        public const val MAX_ANIMATION_SPEED: Float = 1.5f
        public const val DEFAULT_ANIMATION_SPEED: Float = 1.0f
    }
}

/**
 * Preferences DataStore repository stored strictly under `datastore/user_settings.preferences_pb`
 * so Auto Backup rules allowlist only non-sensitive user preferences.
 */
@Singleton
public class UserSettingsRepository internal constructor(
    private val dataStore: DataStore<Preferences>,
    private val dispatchers: DispatcherProvider,
) {
    @Inject
    public constructor(
        @ApplicationContext context: Context,
        dispatchers: DispatcherProvider,
    ) : this(
        dataStore = createDataStore(context, dispatchers),
        dispatchers = dispatchers,
    )

    public val settings: Flow<UserSettings> =
        dataStore.data.map { prefs ->
            val rawColorblind = prefs[KEY_COLORBLIND_MODE] ?: ColorblindMode.DEFAULT.name
            val colorblindMode =
                runCatching { ColorblindMode.valueOf(rawColorblind) }
                    .getOrDefault(ColorblindMode.DEFAULT)
            val rawSpeed = prefs[KEY_ANIMATION_SPEED] ?: UserSettings.DEFAULT_ANIMATION_SPEED
            UserSettings(
                soundEnabled = prefs[KEY_SOUND_ENABLED] ?: true,
                hapticsEnabled = prefs[KEY_HAPTICS_ENABLED] ?: true,
                musicEnabled = prefs[KEY_MUSIC_ENABLED] ?: true,
                themeId = prefs[KEY_THEME_ID] ?: UserSettings.DEFAULT_THEME_ID,
                language = prefs[KEY_LANGUAGE] ?: "",
                colorblindMode = colorblindMode,
                reducedMotion = prefs[KEY_REDUCED_MOTION] ?: false,
                animationSpeed =
                    rawSpeed.coerceIn(
                        UserSettings.MIN_ANIMATION_SPEED,
                        UserSettings.MAX_ANIMATION_SPEED,
                    ),
                batterySaverMode = prefs[KEY_BATTERY_SAVER_MODE] ?: false,
                ageVerified13Plus = prefs[KEY_AGE_VERIFIED_13_PLUS],
                birthYear = prefs[KEY_BIRTH_YEAR],
                screenReaderHints = prefs[KEY_SCREEN_READER_HINTS] ?: false,
                notificationsOptIn = prefs[KEY_NOTIFICATIONS_OPT_IN] ?: false,
                notificationPromptedAfterFirstWin = prefs[KEY_NOTIFICATION_PROMPTED_FIRST_WIN] ?: false,
                firstSession = prefs[KEY_FIRST_SESSION] ?: true,
                sessionCounter = prefs[KEY_SESSION_COUNTER] ?: 0,
            )
        }

    public suspend fun setSoundEnabled(enabled: Boolean): Unit = editPreference { it[KEY_SOUND_ENABLED] = enabled }

    public suspend fun setHapticsEnabled(enabled: Boolean): Unit = editPreference { it[KEY_HAPTICS_ENABLED] = enabled }

    public suspend fun setMusicEnabled(enabled: Boolean): Unit = editPreference { it[KEY_MUSIC_ENABLED] = enabled }

    public suspend fun setThemeId(themeId: String): Unit =
        editPreference { it[KEY_THEME_ID] = themeId.trim().ifEmpty { UserSettings.DEFAULT_THEME_ID } }

    public suspend fun setLanguage(languageTag: String): Unit =
        editPreference {
            val normalized = languageTag.trim().lowercase()
            it[KEY_LANGUAGE] = if (normalized in ALLOWED_LANGUAGES) normalized else ""
        }

    public suspend fun setColorblindMode(mode: ColorblindMode): Unit =
        editPreference { it[KEY_COLORBLIND_MODE] = mode.name }

    public suspend fun setReducedMotion(enabled: Boolean): Unit = editPreference { it[KEY_REDUCED_MOTION] = enabled }

    public suspend fun setAnimationSpeed(speed: Float): Unit =
        editPreference {
            it[KEY_ANIMATION_SPEED] =
                speed.coerceIn(
                    UserSettings.MIN_ANIMATION_SPEED,
                    UserSettings.MAX_ANIMATION_SPEED,
                )
        }

    public suspend fun setBatterySaverMode(enabled: Boolean): Unit =
        editPreference { it[KEY_BATTERY_SAVER_MODE] = enabled }

    public suspend fun setAgeVerification(
        ageVerified13Plus: Boolean,
        birthYear: Int? = null,
    ): Unit =
        editPreference { prefs ->
            prefs[KEY_AGE_VERIFIED_13_PLUS] = ageVerified13Plus
            if (birthYear != null) {
                prefs[KEY_BIRTH_YEAR] = birthYear
            } else {
                prefs.remove(KEY_BIRTH_YEAR)
            }
        }

    public suspend fun setScreenReaderHints(enabled: Boolean): Unit =
        editPreference { it[KEY_SCREEN_READER_HINTS] = enabled }

    public suspend fun setNotificationsOptIn(enabled: Boolean): Unit =
        editPreference { it[KEY_NOTIFICATIONS_OPT_IN] = enabled }

    public suspend fun markNotificationPromptedAfterFirstWin(): Unit =
        editPreference { it[KEY_NOTIFICATION_PROMPTED_FIRST_WIN] = true }

    public suspend fun recordSessionStart(): Unit =
        editPreference { prefs ->
            val nextCount = (prefs[KEY_SESSION_COUNTER] ?: 0) + 1
            prefs[KEY_SESSION_COUNTER] = nextCount
            if (nextCount > 1) {
                prefs[KEY_FIRST_SESSION] = false
            }
        }

    public suspend fun markFirstSessionCompleted(): Unit = editPreference { it[KEY_FIRST_SESSION] = false }

    public suspend fun clearAll(): Unit = editPreference { it.clear() }

    private suspend fun editPreference(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        withContext(dispatchers.io) {
            dataStore.edit(block)
        }
    }

    public companion object {
        public const val DATASTORE_FILE_NAME: String = "user_settings"
        private val ALLOWED_LANGUAGES: Set<String> = setOf("", "en", "hi")

        private val KEY_SOUND_ENABLED = booleanPreferencesKey("sound_enabled")
        private val KEY_HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        private val KEY_MUSIC_ENABLED = booleanPreferencesKey("music_enabled")
        private val KEY_THEME_ID = stringPreferencesKey("theme_id")
        private val KEY_LANGUAGE = stringPreferencesKey("language")
        private val KEY_COLORBLIND_MODE = stringPreferencesKey("colorblind_mode")
        private val KEY_REDUCED_MOTION = booleanPreferencesKey("reduced_motion")
        private val KEY_ANIMATION_SPEED = floatPreferencesKey("animation_speed")
        private val KEY_BATTERY_SAVER_MODE = booleanPreferencesKey("battery_saver_mode")
        private val KEY_AGE_VERIFIED_13_PLUS = booleanPreferencesKey("age_verified_13_plus")
        private val KEY_BIRTH_YEAR = intPreferencesKey("birth_year")
        private val KEY_SCREEN_READER_HINTS = booleanPreferencesKey("screen_reader_hints")
        private val KEY_NOTIFICATIONS_OPT_IN = booleanPreferencesKey("notifications_opt_in")
        private val KEY_NOTIFICATION_PROMPTED_FIRST_WIN =
            booleanPreferencesKey("notification_prompted_after_first_win")
        private val KEY_FIRST_SESSION = booleanPreferencesKey("first_session")
        private val KEY_SESSION_COUNTER = intPreferencesKey("session_counter")

        private fun createDataStore(
            context: Context,
            dispatchers: DispatcherProvider,
        ): DataStore<Preferences> =
            PreferenceDataStoreFactory.create(
                scope = CoroutineScope(SupervisorJob() + dispatchers.io),
                produceFile = { context.preferencesDataStoreFile(DATASTORE_FILE_NAME) },
            )
    }
}
