package com.arrowflow.core.analytics

import android.content.Context
import android.os.Bundle
import com.google.firebase.FirebaseApp
import com.google.firebase.analytics.FirebaseAnalytics
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.CopyOnWriteArrayList
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Production [AnalyticsTracker] backed by Firebase Analytics.
 *
 * Gracefully degrades to in-memory debug buffering when [FirebaseApp] is not initialized
 * (for example in local unit tests or debug builds without `google-services.json`).
 */
@Singleton
public class FirebaseAnalyticsTracker
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) : AnalyticsTracker {
        private val recentBuffer = CopyOnWriteArrayList<AnalyticsEvent>()

        override fun track(event: AnalyticsEvent) {
            recordInBuffer(event)
            if (FirebaseApp.getApps(context).isEmpty()) {
                return
            }
            val firebaseAnalytics = FirebaseAnalytics.getInstance(context)
            firebaseAnalytics.logEvent(event.eventName, event.toBundle())
        }

        public fun recentEvents(): List<AnalyticsEvent> = recentBuffer.toList()

        private fun recordInBuffer(event: AnalyticsEvent) {
            recentBuffer.add(event)
            while (recentBuffer.size > MAX_DEBUG_BUFFER_SIZE) {
                recentBuffer.removeAt(0)
            }
        }

        internal companion object {
            private const val MAX_DEBUG_BUFFER_SIZE: Int = 200

            internal fun AnalyticsEvent.toBundle(): Bundle =
                Bundle().apply {
                    for ((key, value) in toParams()) {
                        when (value) {
                            is String -> putString(key, value)
                            is Int -> putLong(key, value.toLong())
                            is Long -> putLong(key, value)
                            is Float -> putDouble(key, value.toDouble())
                            is Double -> putDouble(key, value)
                            is Boolean -> putString(key, value.toString())
                            else -> putString(key, value.toString())
                        }
                    }
                }
        }
    }
