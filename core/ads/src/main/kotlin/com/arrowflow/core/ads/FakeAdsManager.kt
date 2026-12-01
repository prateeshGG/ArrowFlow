package com.arrowflow.core.ads

import com.arrowflow.core.analytics.AnalyticsEvent
import com.arrowflow.core.analytics.AnalyticsTracker
import com.arrowflow.core.analytics.RemoteConfigProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Stateful deterministic [AdsManager] for tests and debug builds.
 * Applies the exact same [InterstitialPolicy], consent, kill-switch, banner, and analytics rules as production.
 */
public class FakeAdsManager(
    private val policy: InterstitialPolicy,
    private val remoteConfigProvider: RemoteConfigProvider,
    private val analyticsTracker: AnalyticsTracker,
    initialConsentStatus: ConsentStatus = ConsentStatus.OBTAINED,
) : AdsManager {
    private val consentState = MutableStateFlow(initialConsentStatus)

    public var nextInterstitialOutcome: AdOutcome? = null
    public var nextRewardedOutcome: RewardedOutcome = RewardedOutcome.Completed
    public var childDirectedTag: Boolean = false
        private set
    public var underAgeOfConsentTag: Boolean = false
        private set
    public val shownInterstitialLevels: MutableList<Int> = mutableListOf()
    public val rewardedAttempts: MutableList<Pair<RewardedPlacement, RewardedOutcome>> = mutableListOf()

    override val consentStatus: StateFlow<ConsentStatus> = consentState.asStateFlow()

    override val canRequestAds: Boolean
        get() = consentState.value == ConsentStatus.OBTAINED || consentState.value == ConsentStatus.NOT_REQUIRED

    public fun setConsentStatus(status: ConsentStatus) {
        consentState.value = status
    }

    override fun canShowInterstitial(ctx: InterstitialContext): Boolean = policy.canShow(ctx, canRequestAds)

    override suspend fun showInterstitial(ctx: InterstitialContext): AdOutcome {
        val rejection = policy.evaluate(ctx, canRequestAds)
        if (rejection != null) {
            return rejection
        }
        val configured = nextInterstitialOutcome ?: AdOutcome.Shown
        if (configured is AdOutcome.Shown) {
            shownInterstitialLevels.add(ctx.completedLevel)
            analyticsTracker.track(
                AnalyticsEvent.AdImpression(
                    format = "interstitial",
                    placement = "level_${ctx.completedLevel}",
                ),
            )
        }
        return configured
    }

    override suspend fun showRewarded(placement: RewardedPlacement): RewardedOutcome {
        analyticsTracker.track(AnalyticsEvent.RewardedOffered(placement = placement.name))
        val rc = remoteConfigProvider.config.value.sanitized()
        if (rc.adsKillSwitch) {
            val outcome = RewardedOutcome.Failed(AdFailureReason.KILL_SWITCH)
            rewardedAttempts.add(placement to outcome)
            return outcome
        }
        if (!canRequestAds) {
            val outcome = RewardedOutcome.Failed(AdFailureReason.CONSENT_DENIED)
            rewardedAttempts.add(placement to outcome)
            return outcome
        }
        analyticsTracker.track(AnalyticsEvent.RewardedAccepted(placement = placement.name))
        val outcome = nextRewardedOutcome
        if (outcome is RewardedOutcome.Completed) {
            analyticsTracker.track(AnalyticsEvent.AdImpression(format = "rewarded", placement = placement.name))
            analyticsTracker.track(AnalyticsEvent.RewardedCompleted(placement = placement.name))
        }
        rewardedAttempts.add(placement to outcome)
        return outcome
    }

    override fun updateConsent(
        age13Plus: Boolean,
        activityRef: Any?,
    ) {
        childDirectedTag = false
        val rc = remoteConfigProvider.config.value.sanitized()
        underAgeOfConsentTag = !age13Plus || rc.dpdpNonPersonalizedUnder18
        if (consentState.value == ConsentStatus.UNKNOWN || consentState.value == ConsentStatus.REQUIRED) {
            consentState.value = if (age13Plus) ConsentStatus.OBTAINED else ConsentStatus.REQUIRED
        }
    }

    override fun bannerAllowed(
        surface: BannerSurface,
        isPayer: Boolean,
    ): Boolean {
        val rc = remoteConfigProvider.config.value.sanitized()
        val surfaceAllowed = surface == BannerSurface.HOME || surface == BannerSurface.RESULT
        return surfaceAllowed &&
            !isPayer &&
            !rc.adsKillSwitch &&
            rc.bannerEnabled &&
            canRequestAds
    }
}
