package com.arrowflow.core.analytics

/**
 * Typed snapshot of §9.2 Remote Config parameters, A/B hooks, and operational kill switches.
 */
public data class RemoteConfigValues(
    public val interstitialStartLevel: Int = DEFAULT_INTERSTITIAL_START_LEVEL,
    public val interstitialCadence: Int = DEFAULT_INTERSTITIAL_CADENCE,
    public val interstitialMinGapSec: Int = DEFAULT_INTERSTITIAL_MIN_GAP_SEC,
    public val bannerEnabled: Boolean = true,
    public val difficultyWeightsJson: String = DEFAULT_DIFFICULTY_WEIGHTS_JSON,
    public val dailyScheduleJson: String = DEFAULT_DAILY_SCHEDULE_JSON,
    public val hintCoinPrice: Int = DEFAULT_HINT_COIN_PRICE,
    public val undoCoinPrice: Int = DEFAULT_UNDO_COIN_PRICE,
    public val starterPackTriggerLevel: Int = DEFAULT_STARTER_PACK_TRIGGER_LEVEL,
    public val livesCount: Int = DEFAULT_LIVES_COUNT,
    public val dpdpNonPersonalizedUnder18: Boolean = false,
    public val abExperimentVariant: String = DEFAULT_AB_VARIANT,
    public val arrowPassEnabled: Boolean = false,
    public val adsKillSwitch: Boolean = false,
    public val iapKillSwitch: Boolean = false,
    public val leaderboardKillSwitch: Boolean = false,
    public val experimentBuckets: Map<String, String> = emptyMap(),
) {
    /**
     * Returns a defensively clamped copy ensuring malformed remote values cannot break gameplay or ad gating.
     */
    public fun sanitized(): RemoteConfigValues =
        copy(
            interstitialStartLevel = interstitialStartLevel.coerceAtLeast(1),
            interstitialCadence = interstitialCadence.coerceAtLeast(1),
            interstitialMinGapSec = interstitialMinGapSec.coerceAtLeast(0),
            hintCoinPrice = hintCoinPrice.coerceAtLeast(0),
            undoCoinPrice = undoCoinPrice.coerceAtLeast(0),
            starterPackTriggerLevel = starterPackTriggerLevel.coerceAtLeast(1),
            livesCount = livesCount.coerceAtLeast(1),
            abExperimentVariant = abExperimentVariant.trim().ifEmpty { DEFAULT_AB_VARIANT },
        )

    /**
     * Merges backend `/v1/config` emergency kill switches on top of Remote Config values.
     */
    public fun mergedWithServerFlags(
        serverAdsKillSwitch: Boolean,
        serverIapKillSwitch: Boolean,
        serverLeaderboardKillSwitch: Boolean,
        serverArrowPassEnabled: Boolean,
    ): RemoteConfigValues =
        sanitized().copy(
            adsKillSwitch = adsKillSwitch || serverAdsKillSwitch,
            iapKillSwitch = iapKillSwitch || serverIapKillSwitch,
            leaderboardKillSwitch = leaderboardKillSwitch || serverLeaderboardKillSwitch,
            arrowPassEnabled = arrowPassEnabled && serverArrowPassEnabled,
        )

    public companion object {
        public const val DEFAULT_INTERSTITIAL_START_LEVEL: Int = 6
        public const val DEFAULT_INTERSTITIAL_CADENCE: Int = 3
        public const val DEFAULT_INTERSTITIAL_MIN_GAP_SEC: Int = 90
        public const val DEFAULT_HINT_COIN_PRICE: Int = 50
        public const val DEFAULT_UNDO_COIN_PRICE: Int = 30
        public const val DEFAULT_STARTER_PACK_TRIGGER_LEVEL: Int = 10
        public const val DEFAULT_LIVES_COUNT: Int = 3
        public const val DEFAULT_AB_VARIANT: String = "control"
        public const val DEFAULT_DIFFICULTY_WEIGHTS_JSON: String =
            """{"chainDepth":0.30,"minFreeMoves":0.20,"avgFreeMoves":0.10,""" +
                """"trapScore":0.15,"arrowCount":0.15,"density":0.10}"""
        public const val DEFAULT_DAILY_SCHEDULE_JSON: String =
            """{"MONDAY":"EASY","TUESDAY":"MEDIUM","WEDNESDAY":"MEDIUM",""" +
                """"THURSDAY":"HARD","FRIDAY":"HARD","SATURDAY":"EXPERT","SUNDAY":"EXPERT_SHOWCASE"}"""

        public const val KEY_INTERSTITIAL_START_LEVEL: String = "interstitial_start_level"
        public const val KEY_INTERSTITIAL_CADENCE: String = "interstitial_cadence"
        public const val KEY_INTERSTITIAL_MIN_GAP_SEC: String = "interstitial_min_gap_sec"
        public const val KEY_BANNER_ENABLED: String = "banner_enabled"
        public const val KEY_DIFFICULTY_WEIGHTS_JSON: String = "difficulty_weights_json"
        public const val KEY_DAILY_SCHEDULE_JSON: String = "daily_schedule_json"
        public const val KEY_HINT_COIN_PRICE: String = "hint_coin_price"
        public const val KEY_UNDO_COIN_PRICE: String = "undo_coin_price"
        public const val KEY_STARTER_PACK_TRIGGER_LEVEL: String = "starter_pack_trigger_level"
        public const val KEY_LIVES_COUNT: String = "lives_count"
        public const val KEY_DPDP_NPA_UNDER_18: String = "dpdp_non_personalized_under_18"
        public const val KEY_AB_EXPERIMENT_VARIANT: String = "ab_experiment_variant"
        public const val KEY_ARROW_PASS_ENABLED: String = "arrow_pass_enabled"
        public const val KEY_ADS_KILL_SWITCH: String = "ads_kill_switch"
        public const val KEY_IAP_KILL_SWITCH: String = "iap_kill_switch"
        public const val KEY_LEADERBOARD_KILL_SWITCH: String = "leaderboard_kill_switch"
    }
}
