package com.arrowflow.feature.game

import javax.inject.Inject
import javax.inject.Singleton

/**
 * Session-scoped interstitial cadence and cooldown tracker shared across `GameViewModel`
 * instances so the 3-level cadence and 90-second monotonic cooldown persist across Home->Game
 * navigation while remaining easy to instantiate in unit tests.
 */
@Singleton
public class InterstitialSessionTracker
    @Inject
    constructor() {
        public var levelsSinceInterstitial: Int = 0
            private set
        public var lastInterstitialElapsedMs: Long? = null
            private set

        public fun recordWin() {
            levelsSinceInterstitial++
        }

        public fun recordInterstitialShown(elapsedRealtimeMs: Long) {
            levelsSinceInterstitial = 0
            lastInterstitialElapsedMs = elapsedRealtimeMs
        }
    }
