package com.arrowflow.core.ads

import android.app.Activity
import android.content.Context
import com.arrowflow.core.analytics.AnalyticsEvent
import com.arrowflow.core.analytics.AnalyticsTracker
import com.arrowflow.core.analytics.RemoteConfigProvider
import com.arrowflow.core.common.coroutines.DispatcherProvider
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.RequestConfiguration
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.lang.ref.WeakReference
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

@Singleton
public class AdMobAdsManager
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val policy: InterstitialPolicy,
        private val remoteConfigProvider: RemoteConfigProvider,
        private val analyticsTracker: AnalyticsTracker,
        private val dispatchers: DispatcherProvider,
    ) : AdsManager {
        private val consentState = MutableStateFlow(ConsentStatus.UNKNOWN)
        private val sdkInitialized = AtomicBoolean(false)
        private var currentActivityRef: WeakReference<Activity>? = null
        private var loadedInterstitial: InterstitialAd? = null
        private var loadedRewarded: RewardedAd? = null
        private var consentCanRequestFlag: Boolean = false
        private var under18NonPersonalized: Boolean = false

        override val consentStatus: StateFlow<ConsentStatus> = consentState.asStateFlow()

        override val canRequestAds: Boolean
            get() =
                consentCanRequestFlag ||
                    consentState.value == ConsentStatus.OBTAINED ||
                    consentState.value == ConsentStatus.NOT_REQUIRED

        public fun bindActivity(activity: Activity?) {
            currentActivityRef = activity?.let { WeakReference(it) }
        }

        override fun updateConsent(
            age13Plus: Boolean,
            activityRef: Any?,
        ) {
            val activity = activityRef as? Activity
            if (activity != null) {
                currentActivityRef = WeakReference(activity)
            }
            val rc = remoteConfigProvider.config.value.sanitized()
            under18NonPersonalized = !age13Plus || rc.dpdpNonPersonalizedUnder18
            applyAdMobAudienceConfiguration(age13Plus)

            val consentInfo = UserMessagingPlatform.getConsentInformation(context)
            consentCanRequestFlag = consentInfo.canRequestAds()
            consentState.value = mapUmpStatus(consentInfo.consentStatus)

            val targetActivity = activity ?: currentActivityRef?.get() ?: return
            val params =
                ConsentRequestParameters
                    .Builder()
                    .setTagForUnderAgeOfConsent(!age13Plus)
                    .build()
            consentInfo.requestConsentInfoUpdate(
                targetActivity,
                params,
                {
                    consentCanRequestFlag = consentInfo.canRequestAds()
                    consentState.value = mapUmpStatus(consentInfo.consentStatus)
                    UserMessagingPlatform.loadAndShowConsentFormIfRequired(targetActivity) {
                        consentCanRequestFlag = consentInfo.canRequestAds()
                        consentState.value = mapUmpStatus(consentInfo.consentStatus)
                        if (canRequestAds) {
                            ensureSdkInitialized()
                        }
                    }
                },
                {
                    consentCanRequestFlag = consentInfo.canRequestAds()
                    consentState.value = mapUmpStatus(consentInfo.consentStatus)
                },
            )
        }

        override fun canShowInterstitial(ctx: InterstitialContext): Boolean = policy.canShow(ctx, canRequestAds)

        override suspend fun showInterstitial(ctx: InterstitialContext): AdOutcome {
            val gateRejection = policy.evaluate(ctx, canRequestAds)
            if (gateRejection != null) {
                return gateRejection
            }
            val activity = currentActivityRef?.get() ?: return AdOutcome.Failed(AdFailureReason.NOT_READY)
            ensureSdkInitialized()
            val ad =
                loadedInterstitial ?: loadInterstitial(activity)
                    ?: return AdOutcome.Failed(AdFailureReason.NO_FILL)
            loadedInterstitial = null
            return presentInterstitial(activity, ad, ctx.completedLevel)
        }

        override suspend fun showRewarded(placement: RewardedPlacement): RewardedOutcome {
            analyticsTracker.track(AnalyticsEvent.RewardedOffered(placement = placement.name))
            val rc = remoteConfigProvider.config.value.sanitized()
            val blockedReason =
                when {
                    rc.adsKillSwitch -> AdFailureReason.KILL_SWITCH
                    !canRequestAds -> AdFailureReason.CONSENT_DENIED
                    else -> null
                }
            if (blockedReason != null) {
                return RewardedOutcome.Failed(blockedReason)
            }
            analyticsTracker.track(AnalyticsEvent.RewardedAccepted(placement = placement.name))
            val activity = currentActivityRef?.get()
            return if (activity == null) {
                RewardedOutcome.Failed(AdFailureReason.NOT_READY)
            } else {
                ensureSdkInitialized()
                val ad = loadedRewarded ?: loadRewarded(activity)
                loadedRewarded = null
                if (ad == null) {
                    RewardedOutcome.Failed(AdFailureReason.NO_FILL)
                } else {
                    presentRewarded(activity, ad, placement)
                }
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

        @Suppress("DEPRECATION")
        private fun applyAdMobAudienceConfiguration(age13Plus: Boolean) {
            val underAgeTag =
                if (!age13Plus || under18NonPersonalized) {
                    RequestConfiguration.TAG_FOR_UNDER_AGE_OF_CONSENT_TRUE
                } else {
                    RequestConfiguration.TAG_FOR_UNDER_AGE_OF_CONSENT_FALSE
                }
            val config =
                MobileAds
                    .getRequestConfiguration()
                    .toBuilder()
                    .setTagForChildDirectedTreatment(RequestConfiguration.TAG_FOR_CHILD_DIRECTED_TREATMENT_FALSE)
                    .setTagForUnderAgeOfConsent(underAgeTag)
                    .setMaxAdContentRating(RequestConfiguration.MAX_AD_CONTENT_RATING_T)
                    .build()
            MobileAds.setRequestConfiguration(config)
        }

        private fun ensureSdkInitialized() {
            if (sdkInitialized.compareAndSet(false, true)) {
                MobileAds.initialize(context)
            }
        }

        private fun buildAdRequest(): AdRequest = AdRequest.Builder().build()

        private suspend fun loadInterstitial(activity: Activity): InterstitialAd? =
            withContext(dispatchers.main) {
                suspendCancellableCoroutine { continuation ->
                    InterstitialAd.load(
                        activity,
                        TEST_INTERSTITIAL_AD_UNIT_ID,
                        buildAdRequest(),
                        object : InterstitialAdLoadCallback() {
                            override fun onAdLoaded(ad: InterstitialAd) {
                                if (continuation.isActive) continuation.resume(ad)
                            }

                            override fun onAdFailedToLoad(error: LoadAdError) {
                                if (continuation.isActive) continuation.resume(null)
                            }
                        },
                    )
                }
            }

        private suspend fun presentInterstitial(
            activity: Activity,
            ad: InterstitialAd,
            completedLevel: Int,
        ): AdOutcome =
            withContext(dispatchers.main) {
                suspendCancellableCoroutine { continuation ->
                    ad.fullScreenContentCallback =
                        object : FullScreenContentCallback() {
                            override fun onAdShowedFullScreenContent() {
                                analyticsTracker.track(
                                    AnalyticsEvent.AdImpression(
                                        format = FORMAT_INTERSTITIAL,
                                        placement = "level_$completedLevel",
                                    ),
                                )
                            }

                            override fun onAdDismissedFullScreenContent() {
                                if (continuation.isActive) continuation.resume(AdOutcome.Shown)
                            }

                            override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                                if (continuation.isActive) {
                                    continuation.resume(
                                        AdOutcome.Failed(AdFailureReason.ERROR, adError.message),
                                    )
                                }
                            }
                        }
                    ad.show(activity)
                }
            }

        private suspend fun loadRewarded(activity: Activity): RewardedAd? =
            withContext(dispatchers.main) {
                suspendCancellableCoroutine { continuation ->
                    RewardedAd.load(
                        activity,
                        TEST_REWARDED_AD_UNIT_ID,
                        buildAdRequest(),
                        object : RewardedAdLoadCallback() {
                            override fun onAdLoaded(ad: RewardedAd) {
                                if (continuation.isActive) continuation.resume(ad)
                            }

                            override fun onAdFailedToLoad(error: LoadAdError) {
                                if (continuation.isActive) continuation.resume(null)
                            }
                        },
                    )
                }
            }

        private suspend fun presentRewarded(
            activity: Activity,
            ad: RewardedAd,
            placement: RewardedPlacement,
        ): RewardedOutcome =
            withContext(dispatchers.main) {
                suspendCancellableCoroutine { continuation ->
                    var earned = false
                    ad.fullScreenContentCallback =
                        object : FullScreenContentCallback() {
                            override fun onAdShowedFullScreenContent() {
                                analyticsTracker.track(
                                    AnalyticsEvent.AdImpression(
                                        format = FORMAT_REWARDED,
                                        placement = placement.name,
                                    ),
                                )
                            }

                            override fun onAdDismissedFullScreenContent() {
                                if (!continuation.isActive) return
                                if (earned) {
                                    analyticsTracker.track(
                                        AnalyticsEvent.RewardedCompleted(placement = placement.name),
                                    )
                                    continuation.resume(RewardedOutcome.Completed)
                                } else {
                                    continuation.resume(RewardedOutcome.DismissedEarly)
                                }
                            }

                            override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                                if (continuation.isActive) {
                                    continuation.resume(
                                        RewardedOutcome.Failed(AdFailureReason.ERROR, adError.message),
                                    )
                                }
                            }
                        }
                    ad.show(activity) {
                        earned = true
                    }
                }
            }

        private fun mapUmpStatus(status: Int): ConsentStatus =
            when (status) {
                ConsentInformation.ConsentStatus.REQUIRED -> ConsentStatus.REQUIRED
                ConsentInformation.ConsentStatus.OBTAINED -> ConsentStatus.OBTAINED
                ConsentInformation.ConsentStatus.NOT_REQUIRED -> ConsentStatus.NOT_REQUIRED
                else -> ConsentStatus.UNKNOWN
            }

        public companion object {
            public const val TEST_INTERSTITIAL_AD_UNIT_ID: String = "ca-app-pub-3940256099942544/1033173712"
            public const val TEST_REWARDED_AD_UNIT_ID: String = "ca-app-pub-3940256099942544/5224354917"
            public const val TEST_BANNER_AD_UNIT_ID: String = "ca-app-pub-3940256099942544/9214589741"
            private const val FORMAT_INTERSTITIAL: String = "interstitial"
            private const val FORMAT_REWARDED: String = "rewarded"
        }
    }
