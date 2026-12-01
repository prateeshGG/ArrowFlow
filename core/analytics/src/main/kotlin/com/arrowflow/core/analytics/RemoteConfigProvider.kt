package com.arrowflow.core.analytics

import kotlinx.coroutines.flow.StateFlow

/**
 * Provides reactive Remote Config values, A/B experiment bucket lookups, and emergency kill switches.
 */
public interface RemoteConfigProvider {
    public val config: StateFlow<RemoteConfigValues>

    public suspend fun fetchAndActivate(): Boolean

    public fun abBucket(experimentKey: String): String =
        config.value.experimentBuckets[experimentKey] ?: config.value.abExperimentVariant

    public fun applyServerKillSwitches(
        adsKillSwitch: Boolean,
        iapKillSwitch: Boolean,
        leaderboardKillSwitch: Boolean,
        arrowPassEnabled: Boolean,
    )
}
