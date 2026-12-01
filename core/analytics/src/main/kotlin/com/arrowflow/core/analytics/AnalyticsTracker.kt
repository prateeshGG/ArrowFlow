package com.arrowflow.core.analytics

/**
 * Abstraction for recording typed [AnalyticsEvent] telemetry across gameplay, monetization, and daily features.
 */
public interface AnalyticsTracker {
    public fun track(event: AnalyticsEvent)
}
