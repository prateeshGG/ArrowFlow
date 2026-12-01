package com.arrowflow.core.analytics

/**
 * Typed analytics events matching Master Build Spec §9.1 and `FIX-ANALYTICS-19.json`.
 */
public sealed interface AnalyticsEvent {
    public val eventName: String

    public fun toParams(): Map<String, Any>

    public data class AppOpen(
        public val sessionId: String,
    ) : AnalyticsEvent {
        override val eventName: String = EVENT_APP_OPEN

        override fun toParams(): Map<String, Any> = mapOf(PARAM_SESSION_ID to sessionId)
    }

    public data class TutorialStep(
        public val step: String,
    ) : AnalyticsEvent {
        public constructor(step: Int) : this(step.toString())

        override val eventName: String = EVENT_TUTORIAL_STEP

        override fun toParams(): Map<String, Any> = mapOf(PARAM_STEP to step)
    }

    public data class LevelStart(
        public val level: Int,
        public val band: String,
        public val difficulty: Float,
    ) : AnalyticsEvent {
        override val eventName: String = EVENT_LEVEL_START

        override fun toParams(): Map<String, Any> =
            mapOf(
                PARAM_LEVEL to level,
                PARAM_BAND to band,
                PARAM_DIFFICULTY to difficulty,
            )
    }

    public data class LevelWin(
        public val level: Int,
        public val stars: Int,
        public val mistakes: Int,
        public val timeMs: Long,
        public val hints: Int,
    ) : AnalyticsEvent {
        override val eventName: String = EVENT_LEVEL_WIN

        override fun toParams(): Map<String, Any> =
            mapOf(
                PARAM_LEVEL to level,
                PARAM_STARS to stars,
                PARAM_MISTAKES to mistakes,
                PARAM_TIME_MS to timeMs,
                PARAM_HINTS to hints,
            )
    }

    public data class LevelFail(
        public val level: Int,
        public val reason: String,
    ) : AnalyticsEvent {
        override val eventName: String = EVENT_LEVEL_FAIL

        override fun toParams(): Map<String, Any> =
            mapOf(
                PARAM_LEVEL to level,
                PARAM_REASON to reason,
            )
    }

    public data class LevelQuit(
        public val level: Int,
    ) : AnalyticsEvent {
        override val eventName: String = EVENT_LEVEL_QUIT

        override fun toParams(): Map<String, Any> = mapOf(PARAM_LEVEL to level)
    }

    public data class HintUsed(
        public val level: Int,
    ) : AnalyticsEvent {
        override val eventName: String = EVENT_HINT_USED

        override fun toParams(): Map<String, Any> = mapOf(PARAM_LEVEL to level)
    }

    public data class UndoUsed(
        public val level: Int,
    ) : AnalyticsEvent {
        override val eventName: String = EVENT_UNDO_USED

        override fun toParams(): Map<String, Any> = mapOf(PARAM_LEVEL to level)
    }

    public data class AdImpression(
        public val format: String,
        public val placement: String,
    ) : AnalyticsEvent {
        override val eventName: String = EVENT_AD_IMPRESSION

        override fun toParams(): Map<String, Any> =
            mapOf(
                PARAM_FORMAT to format,
                PARAM_PLACEMENT to placement,
            )
    }

    public data class RewardedOffered(
        public val placement: String,
    ) : AnalyticsEvent {
        override val eventName: String = EVENT_REWARDED_OFFERED

        override fun toParams(): Map<String, Any> = mapOf(PARAM_PLACEMENT to placement)
    }

    public data class RewardedAccepted(
        public val placement: String,
    ) : AnalyticsEvent {
        override val eventName: String = EVENT_REWARDED_ACCEPTED

        override fun toParams(): Map<String, Any> = mapOf(PARAM_PLACEMENT to placement)
    }

    public data class RewardedCompleted(
        public val placement: String,
    ) : AnalyticsEvent {
        override val eventName: String = EVENT_REWARDED_COMPLETED

        override fun toParams(): Map<String, Any> = mapOf(PARAM_PLACEMENT to placement)
    }

    public data class IapView(
        public val source: String,
    ) : AnalyticsEvent {
        override val eventName: String = EVENT_IAP_VIEW

        override fun toParams(): Map<String, Any> = mapOf(PARAM_SOURCE to source)
    }

    public data class IapPurchase(
        public val productId: String,
    ) : AnalyticsEvent {
        override val eventName: String = EVENT_IAP_PURCHASE

        override fun toParams(): Map<String, Any> = mapOf(PARAM_PRODUCT_ID to productId)
    }

    public data class DailyStart(
        public val dateUtc: String,
    ) : AnalyticsEvent {
        override val eventName: String = EVENT_DAILY_START

        override fun toParams(): Map<String, Any> = mapOf(PARAM_DATE_UTC to dateUtc)
    }

    public data class DailySubmit(
        public val score: Int,
        public val rank: Int,
    ) : AnalyticsEvent {
        override val eventName: String = EVENT_DAILY_SUBMIT

        override fun toParams(): Map<String, Any> =
            mapOf(
                PARAM_SCORE to score,
                PARAM_RANK to rank,
            )
    }

    public data class StreakUpdate(
        public val streak: Int,
    ) : AnalyticsEvent {
        override val eventName: String = EVENT_STREAK_UPDATE

        override fun toParams(): Map<String, Any> = mapOf(PARAM_STREAK to streak)
    }

    public data class ShareClick(
        public val source: String,
    ) : AnalyticsEvent {
        override val eventName: String = EVENT_SHARE_CLICK

        override fun toParams(): Map<String, Any> = mapOf(PARAM_SOURCE to source)
    }

    public data class PerfFrameDrop(
        public val level: Int,
    ) : AnalyticsEvent {
        override val eventName: String = EVENT_PERF_FRAME_DROP

        override fun toParams(): Map<String, Any> = mapOf(PARAM_LEVEL to level)
    }

    public companion object {
        public const val EVENT_APP_OPEN: String = "app_open"
        public const val EVENT_TUTORIAL_STEP: String = "tutorial_step"
        public const val EVENT_LEVEL_START: String = "level_start"
        public const val EVENT_LEVEL_WIN: String = "level_win"
        public const val EVENT_LEVEL_FAIL: String = "level_fail"
        public const val EVENT_LEVEL_QUIT: String = "level_quit"
        public const val EVENT_HINT_USED: String = "hint_used"
        public const val EVENT_UNDO_USED: String = "undo_used"
        public const val EVENT_AD_IMPRESSION: String = "ad_impression"
        public const val EVENT_REWARDED_OFFERED: String = "rewarded_offered"
        public const val EVENT_REWARDED_ACCEPTED: String = "rewarded_accepted"
        public const val EVENT_REWARDED_COMPLETED: String = "rewarded_completed"
        public const val EVENT_IAP_VIEW: String = "iap_view"
        public const val EVENT_IAP_PURCHASE: String = "iap_purchase"
        public const val EVENT_DAILY_START: String = "daily_start"
        public const val EVENT_DAILY_SUBMIT: String = "daily_submit"
        public const val EVENT_STREAK_UPDATE: String = "streak_update"
        public const val EVENT_SHARE_CLICK: String = "share_click"
        public const val EVENT_PERF_FRAME_DROP: String = "perf_frame_drop"

        public const val PARAM_SESSION_ID: String = "session_id"
        public const val PARAM_STEP: String = "step"
        public const val PARAM_LEVEL: String = "level"
        public const val PARAM_BAND: String = "band"
        public const val PARAM_DIFFICULTY: String = "D"
        public const val PARAM_STARS: String = "stars"
        public const val PARAM_MISTAKES: String = "mistakes"
        public const val PARAM_TIME_MS: String = "time_ms"
        public const val PARAM_HINTS: String = "hints"
        public const val PARAM_REASON: String = "reason"
        public const val PARAM_FORMAT: String = "format"
        public const val PARAM_PLACEMENT: String = "placement"
        public const val PARAM_SOURCE: String = "source"
        public const val PARAM_PRODUCT_ID: String = "product_id"
        public const val PARAM_DATE_UTC: String = "date_utc"
        public const val PARAM_SCORE: String = "score"
        public const val PARAM_RANK: String = "rank"
        public const val PARAM_STREAK: String = "streak"

        public val ALL_EVENT_NAMES: Set<String> =
            setOf(
                EVENT_APP_OPEN,
                EVENT_TUTORIAL_STEP,
                EVENT_LEVEL_START,
                EVENT_LEVEL_WIN,
                EVENT_LEVEL_FAIL,
                EVENT_LEVEL_QUIT,
                EVENT_HINT_USED,
                EVENT_UNDO_USED,
                EVENT_AD_IMPRESSION,
                EVENT_REWARDED_OFFERED,
                EVENT_REWARDED_ACCEPTED,
                EVENT_REWARDED_COMPLETED,
                EVENT_IAP_VIEW,
                EVENT_IAP_PURCHASE,
                EVENT_DAILY_START,
                EVENT_DAILY_SUBMIT,
                EVENT_STREAK_UPDATE,
                EVENT_SHARE_CLICK,
                EVENT_PERF_FRAME_DROP,
            )
    }
}
