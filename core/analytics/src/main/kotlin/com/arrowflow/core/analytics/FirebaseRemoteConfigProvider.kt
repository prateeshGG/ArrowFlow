package com.arrowflow.core.analytics

import android.content.Context
import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseApp
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import com.google.firebase.remoteconfig.FirebaseRemoteConfigSettings
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

/**
 * Production [RemoteConfigProvider] backed by Firebase Remote Config with offline-safe defaults
 * and defensive value clamping.
 */
@Singleton
public class FirebaseRemoteConfigProvider
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) : RemoteConfigProvider {
        private val configState = MutableStateFlow(RemoteConfigValues().sanitized())
        private var serverAdsKillSwitch: Boolean = false
        private var serverIapKillSwitch: Boolean = false
        private var serverLeaderboardKillSwitch: Boolean = false
        private var serverArrowPassEnabled: Boolean = true

        override val config: StateFlow<RemoteConfigValues> = configState.asStateFlow()

        override suspend fun fetchAndActivate(): Boolean {
            if (FirebaseApp.getApps(context).isEmpty()) {
                return false
            }
            val remoteConfig = FirebaseRemoteConfig.getInstance()
            val settings =
                FirebaseRemoteConfigSettings
                    .Builder()
                    .setMinimumFetchIntervalInSeconds(MIN_FETCH_INTERVAL_SECONDS)
                    .build()
            remoteConfig.setConfigSettingsAsync(settings).awaitBooleanOrFalse()
            remoteConfig.setDefaultsAsync(defaultMap()).awaitBooleanOrFalse()

            val activated = remoteConfig.fetchAndActivate().awaitBooleanOrFalse()
            refreshFromFirebase(remoteConfig)
            return activated
        }

        override fun applyServerKillSwitches(
            adsKillSwitch: Boolean,
            iapKillSwitch: Boolean,
            leaderboardKillSwitch: Boolean,
            arrowPassEnabled: Boolean,
        ) {
            serverAdsKillSwitch = adsKillSwitch
            serverIapKillSwitch = iapKillSwitch
            serverLeaderboardKillSwitch = leaderboardKillSwitch
            serverArrowPassEnabled = arrowPassEnabled
            configState.update { current ->
                current.mergedWithServerFlags(
                    serverAdsKillSwitch = serverAdsKillSwitch,
                    serverIapKillSwitch = serverIapKillSwitch,
                    serverLeaderboardKillSwitch = serverLeaderboardKillSwitch,
                    serverArrowPassEnabled = serverArrowPassEnabled,
                )
            }
        }

        private fun refreshFromFirebase(rc: FirebaseRemoteConfig) {
            val raw =
                RemoteConfigValues(
                    interstitialStartLevel = rc.getLong(RemoteConfigValues.KEY_INTERSTITIAL_START_LEVEL).toInt(),
                    interstitialCadence = rc.getLong(RemoteConfigValues.KEY_INTERSTITIAL_CADENCE).toInt(),
                    interstitialMinGapSec = rc.getLong(RemoteConfigValues.KEY_INTERSTITIAL_MIN_GAP_SEC).toInt(),
                    bannerEnabled = rc.getBoolean(RemoteConfigValues.KEY_BANNER_ENABLED),
                    difficultyWeightsJson =
                        rc
                            .getString(RemoteConfigValues.KEY_DIFFICULTY_WEIGHTS_JSON)
                            .ifBlank { RemoteConfigValues.DEFAULT_DIFFICULTY_WEIGHTS_JSON },
                    dailyScheduleJson =
                        rc
                            .getString(RemoteConfigValues.KEY_DAILY_SCHEDULE_JSON)
                            .ifBlank { RemoteConfigValues.DEFAULT_DAILY_SCHEDULE_JSON },
                    hintCoinPrice = rc.getLong(RemoteConfigValues.KEY_HINT_COIN_PRICE).toInt(),
                    undoCoinPrice = rc.getLong(RemoteConfigValues.KEY_UNDO_COIN_PRICE).toInt(),
                    starterPackTriggerLevel = rc.getLong(RemoteConfigValues.KEY_STARTER_PACK_TRIGGER_LEVEL).toInt(),
                    livesCount = rc.getLong(RemoteConfigValues.KEY_LIVES_COUNT).toInt(),
                    dpdpNonPersonalizedUnder18 = rc.getBoolean(RemoteConfigValues.KEY_DPDP_NPA_UNDER_18),
                    abExperimentVariant = rc.getString(RemoteConfigValues.KEY_AB_EXPERIMENT_VARIANT),
                    arrowPassEnabled = rc.getBoolean(RemoteConfigValues.KEY_ARROW_PASS_ENABLED),
                    adsKillSwitch = rc.getBoolean(RemoteConfigValues.KEY_ADS_KILL_SWITCH),
                    iapKillSwitch = rc.getBoolean(RemoteConfigValues.KEY_IAP_KILL_SWITCH),
                    leaderboardKillSwitch = rc.getBoolean(RemoteConfigValues.KEY_LEADERBOARD_KILL_SWITCH),
                    experimentBuckets = parseExperimentBuckets(rc),
                )
            configState.value =
                raw.mergedWithServerFlags(
                    serverAdsKillSwitch = serverAdsKillSwitch,
                    serverIapKillSwitch = serverIapKillSwitch,
                    serverLeaderboardKillSwitch = serverLeaderboardKillSwitch,
                    serverArrowPassEnabled = serverArrowPassEnabled,
                )
        }

        private fun parseExperimentBuckets(rc: FirebaseRemoteConfig): Map<String, String> {
            val rawJson = rc.getString(KEY_AB_BUCKETS_JSON).trim()
            if (rawJson.isEmpty()) {
                return emptyMap()
            }
            return runCatching {
                val json = JSONObject(rawJson)
                buildMap {
                    val keys = json.keys()
                    while (keys.hasNext()) {
                        val key = keys.next()
                        val value = json.optString(key, "").trim()
                        if (value.isNotEmpty()) {
                            put(key, value)
                        }
                    }
                }
            }.getOrDefault(emptyMap())
        }

        private suspend fun <T> Task<T>.awaitBooleanOrFalse(): Boolean =
            suspendCancellableCoroutine { continuation ->
                addOnCompleteListener { task ->
                    if (!continuation.isActive) return@addOnCompleteListener
                    val result = task.isSuccessful && (task.result as? Boolean ?: true)
                    continuation.resume(result)
                }
            }

        private fun defaultMap(): Map<String, Any> =
            mapOf(
                RemoteConfigValues.KEY_INTERSTITIAL_START_LEVEL to RemoteConfigValues.DEFAULT_INTERSTITIAL_START_LEVEL,
                RemoteConfigValues.KEY_INTERSTITIAL_CADENCE to RemoteConfigValues.DEFAULT_INTERSTITIAL_CADENCE,
                RemoteConfigValues.KEY_INTERSTITIAL_MIN_GAP_SEC to RemoteConfigValues.DEFAULT_INTERSTITIAL_MIN_GAP_SEC,
                RemoteConfigValues.KEY_BANNER_ENABLED to true,
                RemoteConfigValues.KEY_DIFFICULTY_WEIGHTS_JSON to RemoteConfigValues.DEFAULT_DIFFICULTY_WEIGHTS_JSON,
                RemoteConfigValues.KEY_DAILY_SCHEDULE_JSON to RemoteConfigValues.DEFAULT_DAILY_SCHEDULE_JSON,
                RemoteConfigValues.KEY_HINT_COIN_PRICE to RemoteConfigValues.DEFAULT_HINT_COIN_PRICE,
                RemoteConfigValues.KEY_UNDO_COIN_PRICE to RemoteConfigValues.DEFAULT_UNDO_COIN_PRICE,
                RemoteConfigValues.KEY_STARTER_PACK_TRIGGER_LEVEL to
                    RemoteConfigValues.DEFAULT_STARTER_PACK_TRIGGER_LEVEL,
                RemoteConfigValues.KEY_LIVES_COUNT to RemoteConfigValues.DEFAULT_LIVES_COUNT,
                RemoteConfigValues.KEY_DPDP_NPA_UNDER_18 to false,
                RemoteConfigValues.KEY_AB_EXPERIMENT_VARIANT to RemoteConfigValues.DEFAULT_AB_VARIANT,
                RemoteConfigValues.KEY_ARROW_PASS_ENABLED to false,
                RemoteConfigValues.KEY_ADS_KILL_SWITCH to false,
                RemoteConfigValues.KEY_IAP_KILL_SWITCH to false,
                RemoteConfigValues.KEY_LEADERBOARD_KILL_SWITCH to false,
                KEY_AB_BUCKETS_JSON to "{}",
            )

        private companion object {
            private const val MIN_FETCH_INTERVAL_SECONDS: Long = 3_600L
            private const val KEY_AB_BUCKETS_JSON: String = "ab_experiment_buckets_json"
        }
    }
