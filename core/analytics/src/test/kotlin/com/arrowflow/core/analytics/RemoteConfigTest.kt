package com.arrowflow.core.analytics

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RemoteConfigTest {
    @Test
    fun defaultsMatchSpecAndFixtures() {
        val defaults = RemoteConfigValues()
        assertThat(defaults.interstitialStartLevel).isEqualTo(6)
        assertThat(defaults.interstitialCadence).isEqualTo(3)
        assertThat(defaults.interstitialMinGapSec).isEqualTo(90)
        assertThat(defaults.bannerEnabled).isTrue()
        assertThat(defaults.hintCoinPrice).isEqualTo(50)
        assertThat(defaults.undoCoinPrice).isEqualTo(30)
        assertThat(defaults.starterPackTriggerLevel).isEqualTo(10)
        assertThat(defaults.livesCount).isEqualTo(3)
        assertThat(defaults.dpdpNonPersonalizedUnder18).isFalse()
        assertThat(defaults.abExperimentVariant).isEqualTo("control")
        assertThat(defaults.arrowPassEnabled).isFalse()
        assertThat(defaults.adsKillSwitch).isFalse()
        assertThat(defaults.iapKillSwitch).isFalse()
        assertThat(defaults.leaderboardKillSwitch).isFalse()
    }

    @Test
    fun malformedValuesAreClampedSafely() {
        val provider =
            FakeRemoteConfigProvider(
                RemoteConfigValues(
                    interstitialStartLevel = 0,
                    interstitialCadence = -3,
                    interstitialMinGapSec = -10,
                    hintCoinPrice = -25,
                    undoCoinPrice = -5,
                    starterPackTriggerLevel = -2,
                    livesCount = 0,
                    abExperimentVariant = "   ",
                ),
            )

        val current = provider.config.value
        assertThat(current.interstitialStartLevel).isEqualTo(1)
        assertThat(current.interstitialCadence).isEqualTo(1)
        assertThat(current.interstitialMinGapSec).isEqualTo(0)
        assertThat(current.hintCoinPrice).isEqualTo(0)
        assertThat(current.undoCoinPrice).isEqualTo(0)
        assertThat(current.starterPackTriggerLevel).isEqualTo(1)
        assertThat(current.livesCount).isEqualTo(1)
        assertThat(current.abExperimentVariant).isEqualTo("control")
    }

    @Test
    fun abHooksAndKillSwitchesMergeCleanly() =
        runTest {
            val provider = FakeRemoteConfigProvider()
            provider.config.test {
                val initial = awaitItem()
                assertThat(initial.adsKillSwitch).isFalse()
                assertThat(provider.abBucket("interstitial_timing")).isEqualTo("control")

                provider.updateConfig {
                    it.copy(
                        abExperimentVariant = "variant_a",
                        experimentBuckets = mapOf("hint_price_test" to "low_30"),
                        arrowPassEnabled = true,
                    )
                }
                val updated = awaitItem()
                assertThat(updated.abExperimentVariant).isEqualTo("variant_a")
                assertThat(provider.abBucket("hint_price_test")).isEqualTo("low_30")
                assertThat(provider.abBucket("unmapped")).isEqualTo("variant_a")

                provider.applyServerKillSwitches(
                    adsKillSwitch = true,
                    iapKillSwitch = false,
                    leaderboardKillSwitch = true,
                    arrowPassEnabled = false,
                )
                val killed = awaitItem()
                assertThat(killed.adsKillSwitch).isTrue()
                assertThat(killed.iapKillSwitch).isFalse()
                assertThat(killed.leaderboardKillSwitch).isTrue()
                assertThat(killed.arrowPassEnabled).isFalse()
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun firebaseRemoteConfigProviderDegradesSafelyOfflineWithoutFirebaseApp() =
        runTest {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val provider = FirebaseRemoteConfigProvider(context)

            val activated = provider.fetchAndActivate()

            assertThat(activated).isFalse()
            assertThat(provider.config.value.livesCount).isEqualTo(3)
            assertThat(provider.config.value.interstitialMinGapSec).isEqualTo(90)

            provider.applyServerKillSwitches(
                adsKillSwitch = true,
                iapKillSwitch = true,
                leaderboardKillSwitch = false,
                arrowPassEnabled = false,
            )
            assertThat(provider.config.value.adsKillSwitch).isTrue()
            assertThat(provider.config.value.iapKillSwitch).isTrue()
        }
}
