package com.arrowflow.core.ads

import com.arrowflow.core.analytics.RemoteConfigProvider
import com.arrowflow.core.common.time.TimeProvider
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Enforces the 5 interstitial gating rules + payer, consent, and kill-switch suppression:
 * 1. None before `interstitialStartLevel` (default 6) or on tutorial/daily boards.
 * 2. Never during the first session.
 * 3. Never after a loss or quit.
 * 4. Max 1 per `interstitialCadence` (default 3) levels AND minimum `interstitialMinGapSec` (default 90s) elapsed.
 * 5. Skipped for payers (`remove_ads` / `starter_pack`), missing consent, or when `adsKillSwitch` is enabled.
 */
@Singleton
public class InterstitialPolicy
    @Inject
    constructor(
        private val timeProvider: TimeProvider,
        private val remoteConfigProvider: RemoteConfigProvider,
    ) {
        public fun evaluate(
            ctx: InterstitialContext,
            consentCanRequestAds: Boolean,
        ): AdOutcome? {
            val rc = remoteConfigProvider.config.value.sanitized()
            val rejectionReason =
                when {
                    rc.adsKillSwitch -> "ads_kill_switch"
                    !consentCanRequestAds -> "consent_not_ready"
                    ctx.isPayer -> "payer_ad_free"
                    ctx.isFirstSession -> "first_session"
                    ctx.isDailyOrTutorial -> "daily_or_tutorial"
                    ctx.completedLevel < rc.interstitialStartLevel -> "before_start_level"
                    ctx.lastOutcome != LevelOutcome.WIN -> "not_a_win"
                    ctx.levelsSinceLastInterstitial < rc.interstitialCadence -> "cadence_not_reached"
                    !hasMinGapElapsed(ctx.lastInterstitialElapsedMs, rc.interstitialMinGapSec) -> "min_gap_not_elapsed"
                    else -> null
                }
            return rejectionReason?.let { AdOutcome.Skipped(it) }
        }

        public fun canShow(
            ctx: InterstitialContext,
            consentCanRequestAds: Boolean,
        ): Boolean = evaluate(ctx, consentCanRequestAds) == null

        private fun hasMinGapElapsed(
            lastShownElapsedMs: Long?,
            minGapSec: Int,
        ): Boolean {
            if (lastShownElapsedMs == null) {
                return true
            }
            val nowElapsedMs = timeProvider.elapsedRealtimeMs()
            if (nowElapsedMs < lastShownElapsedMs) {
                // Device reboot resets elapsedRealtime(); prior boot's timestamp must not block.
                return true
            }
            val elapsedGap = nowElapsedMs - lastShownElapsedMs
            return elapsedGap >= minGapSec.toLong() * MILLIS_PER_SECOND
        }

        private companion object {
            private const val MILLIS_PER_SECOND: Long = 1_000L
        }
    }
