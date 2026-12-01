package com.arrowflow.core.ads

import kotlinx.coroutines.flow.StateFlow

public interface AdsManager {
    public val consentStatus: StateFlow<ConsentStatus>

    public val canRequestAds: Boolean

    public fun canShowInterstitial(ctx: InterstitialContext): Boolean

    public suspend fun showInterstitial(ctx: InterstitialContext): AdOutcome

    public suspend fun showRewarded(placement: RewardedPlacement): RewardedOutcome

    public fun updateConsent(
        age13Plus: Boolean,
        activityRef: Any? = null,
    )

    public fun bannerAllowed(
        surface: BannerSurface,
        isPayer: Boolean,
    ): Boolean

    public fun bannerAllowed(isPayer: Boolean): Boolean = bannerAllowed(BannerSurface.HOME, isPayer)
}
