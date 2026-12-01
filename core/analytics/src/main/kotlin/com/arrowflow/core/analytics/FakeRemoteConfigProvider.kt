package com.arrowflow.core.analytics

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Deterministic in-memory [RemoteConfigProvider] for tests and debug overrides.
 * All updates are sanitized through [RemoteConfigValues.sanitized].
 */
public class FakeRemoteConfigProvider(
    initialValues: RemoteConfigValues = RemoteConfigValues(),
) : RemoteConfigProvider {
    private val configState = MutableStateFlow(initialValues.sanitized())
    public var fetchResult: Boolean = true
    public var fetchCallsCount: Int = 0
        private set

    override val config: StateFlow<RemoteConfigValues> = configState.asStateFlow()

    override suspend fun fetchAndActivate(): Boolean {
        fetchCallsCount += 1
        return fetchResult
    }

    public fun setConfig(values: RemoteConfigValues) {
        configState.value = values.sanitized()
    }

    public fun updateConfig(transform: (RemoteConfigValues) -> RemoteConfigValues) {
        configState.update { current -> transform(current).sanitized() }
    }

    override fun applyServerKillSwitches(
        adsKillSwitch: Boolean,
        iapKillSwitch: Boolean,
        leaderboardKillSwitch: Boolean,
        arrowPassEnabled: Boolean,
    ) {
        configState.update { current ->
            current.mergedWithServerFlags(
                serverAdsKillSwitch = adsKillSwitch,
                serverIapKillSwitch = iapKillSwitch,
                serverLeaderboardKillSwitch = leaderboardKillSwitch,
                serverArrowPassEnabled = arrowPassEnabled,
            )
        }
    }
}
