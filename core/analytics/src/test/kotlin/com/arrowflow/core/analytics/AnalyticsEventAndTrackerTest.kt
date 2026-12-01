package com.arrowflow.core.analytics

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.arrowflow.core.analytics.FirebaseAnalyticsTracker.Companion.toBundle
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AnalyticsEventAndTrackerTest {
    @Test
    fun all19EventsMatchExactNamesAndParameterKeys() {
        val allEvents =
            listOf(
                AnalyticsEvent.AppOpen(sessionId = "sess_1"),
                AnalyticsEvent.TutorialStep(step = "1"),
                AnalyticsEvent.LevelStart(level = 7, band = "EASY", difficulty = 42.5f),
                AnalyticsEvent.LevelWin(level = 7, stars = 3, mistakes = 0, timeMs = 12_340L, hints = 1),
                AnalyticsEvent.LevelFail(level = 7, reason = "out_of_lives"),
                AnalyticsEvent.LevelQuit(level = 7),
                AnalyticsEvent.HintUsed(level = 7),
                AnalyticsEvent.UndoUsed(level = 7),
                AnalyticsEvent.AdImpression(format = "rewarded", placement = "HINT"),
                AnalyticsEvent.RewardedOffered(placement = "HINT"),
                AnalyticsEvent.RewardedAccepted(placement = "HINT"),
                AnalyticsEvent.RewardedCompleted(placement = "HINT"),
                AnalyticsEvent.IapView(source = "shop"),
                AnalyticsEvent.IapPurchase(productId = "remove_ads"),
                AnalyticsEvent.DailyStart(dateUtc = "2026-12-01"),
                AnalyticsEvent.DailySubmit(score = 980, rank = 12),
                AnalyticsEvent.StreakUpdate(streak = 5),
                AnalyticsEvent.ShareClick(source = "daily_result"),
                AnalyticsEvent.PerfFrameDrop(level = 18),
            )

        assertThat(allEvents.map { it.eventName }.toSet()).isEqualTo(AnalyticsEvent.ALL_EVENT_NAMES)
        assertThat(allEvents).hasSize(19)

        val expectedParamsByEvent =
            mapOf(
                "app_open" to setOf("session_id"),
                "tutorial_step" to setOf("step"),
                "level_start" to setOf("level", "band", "D"),
                "level_win" to setOf("level", "stars", "mistakes", "time_ms", "hints"),
                "level_fail" to setOf("level", "reason"),
                "level_quit" to setOf("level"),
                "hint_used" to setOf("level"),
                "undo_used" to setOf("level"),
                "ad_impression" to setOf("format", "placement"),
                "rewarded_offered" to setOf("placement"),
                "rewarded_accepted" to setOf("placement"),
                "rewarded_completed" to setOf("placement"),
                "iap_view" to setOf("source"),
                "iap_purchase" to setOf("product_id"),
                "daily_start" to setOf("date_utc"),
                "daily_submit" to setOf("score", "rank"),
                "streak_update" to setOf("streak"),
                "share_click" to setOf("source"),
                "perf_frame_drop" to setOf("level"),
            )

        for (event in allEvents) {
            val params = event.toParams()
            assertThat(params.keys).isEqualTo(expectedParamsByEvent.getValue(event.eventName))
        }

        val levelStartBundle = AnalyticsEvent.LevelStart(level = 3, band = "TUTORIAL", difficulty = 15.0f).toBundle()
        assertThat(levelStartBundle.getLong("level")).isEqualTo(3L)
        assertThat(levelStartBundle.getString("band")).isEqualTo("TUTORIAL")
        assertThat(levelStartBundle.getDouble("D")).isWithin(0.01).of(15.0)
    }

    @Test
    fun fakeAnalyticsTrackerRecordsConcurrentlyAndSupportsClear() =
        runTest {
            val tracker = FakeAnalyticsTracker()
            val jobs =
                (1..50).map { idx ->
                    async {
                        tracker.track(AnalyticsEvent.HintUsed(level = idx))
                    }
                }
            jobs.awaitAll()

            assertThat(tracker.recordedEvents()).hasSize(50)
            assertThat(tracker.eventsFlow.value).hasSize(50)

            tracker.clear()
            assertThat(tracker.recordedEvents()).isEmpty()
            assertThat(tracker.eventsFlow.value).isEmpty()
        }

    @Test
    fun firebaseAnalyticsTrackerDegradesGracefullyWithoutFirebaseApp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val tracker = FirebaseAnalyticsTracker(context)
        val event = AnalyticsEvent.AppOpen(sessionId = "offline_sess")

        tracker.track(event)

        assertThat(tracker.recentEvents()).containsExactly(event)
    }
}
