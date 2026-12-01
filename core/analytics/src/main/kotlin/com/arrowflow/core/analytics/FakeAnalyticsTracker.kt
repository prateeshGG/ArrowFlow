package com.arrowflow.core.analytics

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Collections

/**
 * Thread-safe in-memory [AnalyticsTracker] for unit tests, E2E verification, and DebugView inspection.
 */
public class FakeAnalyticsTracker : AnalyticsTracker {
    private val lock = Any()
    private val mutableEvents = Collections.synchronizedList(mutableListOf<AnalyticsEvent>())
    private val eventsState = MutableStateFlow<List<AnalyticsEvent>>(emptyList())

    public val eventsFlow: StateFlow<List<AnalyticsEvent>> = eventsState.asStateFlow()

    override fun track(event: AnalyticsEvent) {
        synchronized(lock) {
            mutableEvents.add(event)
            eventsState.value = mutableEvents.toList()
        }
    }

    public fun recordedEvents(): List<AnalyticsEvent> =
        synchronized(lock) {
            mutableEvents.toList()
        }

    public fun clear() {
        synchronized(lock) {
            mutableEvents.clear()
            eventsState.update { emptyList() }
        }
    }
}
