package com.arrowflow.core.ads

public enum class RewardedPlacement {
    HINT,
    UNDO,
    EXTRA_LIFE,
    DOUBLE_REWARD,
    STREAK_FREEZE,
    THEME_PREVIEW,
}

public enum class ConsentStatus {
    UNKNOWN,
    REQUIRED,
    OBTAINED,
    NOT_REQUIRED,
}

public enum class BannerSurface {
    HOME,
    RESULT,
    GAME_BOARD,
    OTHER,
}

public enum class LevelOutcome {
    WIN,
    LOSS,
    QUIT,
}

public enum class AdFailureReason {
    NO_FILL,
    KILL_SWITCH,
    CONSENT_DENIED,
    NETWORK,
    NOT_READY,
    ERROR,
}

public sealed interface AdOutcome {
    public data object Shown : AdOutcome

    public data class Skipped(
        public val reason: String,
    ) : AdOutcome

    public data class Failed(
        public val reason: AdFailureReason,
        public val message: String = "",
    ) : AdOutcome
}

public sealed interface RewardedOutcome {
    public val grantsReward: Boolean

    public data object Completed : RewardedOutcome {
        override val grantsReward: Boolean = true
    }

    public data object DismissedEarly : RewardedOutcome {
        override val grantsReward: Boolean = false
    }

    public data class Failed(
        public val reason: AdFailureReason,
        public val message: String = "",
    ) : RewardedOutcome {
        override val grantsReward: Boolean = false
    }
}

public data class InterstitialContext(
    public val completedLevel: Int,
    public val lastOutcome: LevelOutcome,
    public val isFirstSession: Boolean,
    public val isPayer: Boolean,
    public val isDailyOrTutorial: Boolean = false,
    public val levelsSinceLastInterstitial: Int,
    public val lastInterstitialElapsedMs: Long?,
)
