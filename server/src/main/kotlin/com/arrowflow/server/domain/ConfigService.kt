package com.arrowflow.server.domain

import com.arrowflow.server.config.ServerConfig

public class ConfigService(
    private val config: ServerConfig,
) {
    public fun getConfig(): ConfigResponse =
        ConfigResponse(
            minSupportedVersion = config.minSupportedVersion,
            maintenanceMode = config.maintenanceMode,
            featureFlags =
                FeatureFlagsDto(
                    adsKillSwitch = config.adsKillSwitch,
                    iapKillSwitch = config.iapKillSwitch,
                    leaderboardKillSwitch = config.leaderboardKillSwitch,
                    arrowPassEnabled = config.arrowPassEnabled,
                ),
        )
}
