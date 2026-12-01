package com.arrowflow.core.ads

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.arrowflow.core.analytics.AnalyticsEvent
import com.arrowflow.core.analytics.FakeAnalyticsTracker
import com.arrowflow.core.analytics.FakeRemoteConfigProvider
import com.arrowflow.core.common.coroutines.TestDispatcherProvider
import com.arrowflow.core.common.time.FakeTimeProvider
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.RequestConfiguration
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AdsPolicyAndManagerTest {
    private val timeProvider = FakeTimeProvider(initialElapsedMs = 200_000L)
    private val remoteConfig = FakeRemoteConfigProvider()
    private val analytics = FakeAnalyticsTracker()
    private val policy = InterstitialPolicy(timeProvider, remoteConfig)

    private fun baseEligibleContext() =
        InterstitialContext(
            completedLevel = 6,
            lastOutcome = LevelOutcome.WIN,
            isFirstSession = false,
            isPayer = false,
            isDailyOrTutorial = false,
            levelsSinceLastInterstitial = 3,
            lastInterstitialElapsedMs = 100_000L,
        )

    @Test
    fun interstitialEnforcesAll5RulesAndBoundaryTiming() =
        runTest {
            val ads = FakeAdsManager(policy, remoteConfig, analytics)

            // Eligible baseline
            assertThat(ads.canShowInterstitial(baseEligibleContext())).isTrue()

            // Rule 1: before start level (default 6) or daily/tutorial
            assertThat(ads.canShowInterstitial(baseEligibleContext().copy(completedLevel = 5))).isFalse()
            assertThat(ads.canShowInterstitial(baseEligibleContext().copy(isDailyOrTutorial = true))).isFalse()

            // Rule 2: never in first session
            assertThat(ads.canShowInterstitial(baseEligibleContext().copy(isFirstSession = true))).isFalse()

            // Rule 3: never after loss or quit
            assertThat(ads.canShowInterstitial(baseEligibleContext().copy(lastOutcome = LevelOutcome.LOSS))).isFalse()
            assertThat(ads.canShowInterstitial(baseEligibleContext().copy(lastOutcome = LevelOutcome.QUIT))).isFalse()

            // Rule 4a: cadence (1 per 3 levels)
            assertThat(ads.canShowInterstitial(baseEligibleContext().copy(levelsSinceLastInterstitial = 2))).isFalse()

            // Rule 4b: 90s gap boundary (89_999ms vs 90_000ms)
            timeProvider.setElapsedRealtimeMs(189_999L)
            assertThat(ads.canShowInterstitial(baseEligibleContext())).isFalse()
            timeProvider.setElapsedRealtimeMs(190_000L)
            assertThat(ads.canShowInterstitial(baseEligibleContext())).isTrue()

            // Rule 5: payers, missing consent, and adsKillSwitch
            assertThat(ads.canShowInterstitial(baseEligibleContext().copy(isPayer = true))).isFalse()

            ads.setConsentStatus(ConsentStatus.REQUIRED)
            assertThat(ads.canShowInterstitial(baseEligibleContext())).isFalse()
            ads.setConsentStatus(ConsentStatus.OBTAINED)

            remoteConfig.updateConfig { it.copy(adsKillSwitch = true) }
            assertThat(ads.canShowInterstitial(baseEligibleContext())).isFalse()
            assertThat(ads.showInterstitial(baseEligibleContext())).isEqualTo(AdOutcome.Skipped("ads_kill_switch"))
        }

    @Test
    fun interstitialRecoversCleanlyAfterDeviceRebootResetsElapsedRealtime() =
        runTest {
            val ads = FakeAdsManager(policy, remoteConfig, analytics)
            timeProvider.setElapsedRealtimeMs(1_000L)
            val postRebootCtx = baseEligibleContext().copy(lastInterstitialElapsedMs = 500_000L)

            assertThat(ads.canShowInterstitial(postRebootCtx)).isTrue()
            val outcome = ads.showInterstitial(postRebootCtx)
            assertThat(outcome).isEqualTo(AdOutcome.Shown)
        }

    @Test
    fun rewardedAdsGrantOnlyOnCompletionAcrossAll6Placements() =
        runTest {
            val ads = FakeAdsManager(policy, remoteConfig, analytics)
            assertThat(RewardedPlacement.entries).hasSize(6)

            for (placement in RewardedPlacement.entries) {
                analytics.clear()
                ads.nextRewardedOutcome = RewardedOutcome.Completed
                val completed = ads.showRewarded(placement)
                assertThat(completed).isEqualTo(RewardedOutcome.Completed)
                assertThat(completed.grantsReward).isTrue()
                assertThat(analytics.recordedEvents())
                    .containsExactly(
                        AnalyticsEvent.RewardedOffered(placement.name),
                        AnalyticsEvent.RewardedAccepted(placement.name),
                        AnalyticsEvent.AdImpression(format = "rewarded", placement = placement.name),
                        AnalyticsEvent.RewardedCompleted(placement.name),
                    ).inOrder()
            }

            // Early dismiss grants no reward
            analytics.clear()
            ads.nextRewardedOutcome = RewardedOutcome.DismissedEarly
            val dismissed = ads.showRewarded(RewardedPlacement.HINT)
            assertThat(dismissed.grantsReward).isFalse()
            assertThat(analytics.recordedEvents().none { it is AnalyticsEvent.RewardedCompleted }).isTrue()
            assertThat(analytics.recordedEvents().none { it is AnalyticsEvent.AdImpression }).isTrue()

            // No-fill grants no reward
            ads.nextRewardedOutcome = RewardedOutcome.Failed(AdFailureReason.NO_FILL)
            val noFill = ads.showRewarded(RewardedPlacement.EXTRA_LIFE)
            assertThat(noFill.grantsReward).isFalse()

            // Kill switch fails gracefully
            remoteConfig.updateConfig { it.copy(adsKillSwitch = true) }
            val killed = ads.showRewarded(RewardedPlacement.UNDO)
            assertThat(killed).isEqualTo(RewardedOutcome.Failed(AdFailureReason.KILL_SWITCH))
            assertThat(killed.grantsReward).isFalse()
        }

    @Test
    fun adaptiveBannerAllowedOnlyOnHomeAndResultForNonPayers() {
        val ads = FakeAdsManager(policy, remoteConfig, analytics)

        assertThat(ads.bannerAllowed(BannerSurface.HOME, isPayer = false)).isTrue()
        assertThat(ads.bannerAllowed(BannerSurface.RESULT, isPayer = false)).isTrue()
        assertThat(ads.bannerAllowed(BannerSurface.GAME_BOARD, isPayer = false)).isFalse()
        assertThat(ads.bannerAllowed(BannerSurface.OTHER, isPayer = false)).isFalse()

        assertThat(ads.bannerAllowed(BannerSurface.HOME, isPayer = true)).isFalse()
        assertThat(ads.bannerAllowed(BannerSurface.RESULT, isPayer = true)).isFalse()

        remoteConfig.updateConfig { it.copy(adsKillSwitch = true) }
        assertThat(ads.bannerAllowed(BannerSurface.HOME, isPayer = false)).isFalse()

        remoteConfig.updateConfig { it.copy(adsKillSwitch = false, bannerEnabled = false) }
        assertThat(ads.bannerAllowed(BannerSurface.HOME, isPayer = false)).isFalse()
    }

    @Test
    fun adMobAdsManagerSetsAudienceFlagsAndDegradesCleanlyWithoutActivity() =
        runTest {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val dispatchers = TestDispatcherProvider()
            val manager = AdMobAdsManager(context, policy, remoteConfig, analytics, dispatchers)

            manager.updateConsent(age13Plus = true, activityRef = null)
            val rc13Plus = MobileAds.getRequestConfiguration()
            assertThat(rc13Plus.tagForChildDirectedTreatment)
                .isEqualTo(RequestConfiguration.TAG_FOR_CHILD_DIRECTED_TREATMENT_FALSE)
            assertThat(rc13Plus.tagForUnderAgeOfConsent)
                .isEqualTo(RequestConfiguration.TAG_FOR_UNDER_AGE_OF_CONSENT_FALSE)

            remoteConfig.updateConfig { it.copy(dpdpNonPersonalizedUnder18 = true) }
            manager.updateConsent(age13Plus = true, activityRef = null)
            assertThat(MobileAds.getRequestConfiguration().tagForUnderAgeOfConsent)
                .isEqualTo(RequestConfiguration.TAG_FOR_UNDER_AGE_OF_CONSENT_TRUE)

            val rewarded = manager.showRewarded(RewardedPlacement.HINT)
            assertThat(rewarded.grantsReward).isFalse()
        }
}
