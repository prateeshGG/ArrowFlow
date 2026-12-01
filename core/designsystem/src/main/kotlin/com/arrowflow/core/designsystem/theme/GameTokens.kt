package com.arrowflow.core.designsystem.theme

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Shared design system foundations from *Design System (Short)* and *ArrowFlow UI Alignment*.
 */
public object GameTokens {
    public object Spacing {
        public val dp4: Dp = 4.dp
        public val dp8: Dp = 8.dp
        public val dp12: Dp = 12.dp
        public val dp16: Dp = 16.dp
        public val dp24: Dp = 24.dp
        public val dp32: Dp = 32.dp
        public val dp48: Dp = 48.dp
        public val dp64: Dp = 64.dp

        public val screenMargin: Dp = dp16
        public val cardPadding: Dp = dp16
        public val cardGap: Dp = dp12
        public val sectionGap: Dp = dp24
    }

    public object Radius {
        public val sm: Dp = 8.dp
        public val md: Dp = 16.dp
        public val lg: Dp = 24.dp
        public val popup: Dp = 28.dp
        public val pill: Dp = 999.dp
    }

    public object Sizes {
        public val minTouchTarget: Dp = 48.dp
        public val primaryButtonHeight: Dp = 56.dp
        public val secondaryButtonHeight: Dp = 48.dp
        public val chipHeight: Dp = 36.dp
        public val listRowHeight: Dp = 64.dp
        public val bottomTabBarHeight: Dp = 72.dp
        public val topBarHeight: Dp = 56.dp
        public val popupMaxWidth: Dp = 360.dp
        public val contentMaxWidth: Dp = 600.dp
        public val progressBarHeight: Dp = 12.dp
        public val toggleWidth: Dp = 52.dp
        public val toggleHeight: Dp = 32.dp
        public val bannerHeight: Dp = 48.dp
        public val iconDefault: Dp = 24.dp
        public val navIconSize: Dp = 32.dp
        public val navBadgeDotSize: Dp = 10.dp
        public val emptyStateIconSize: Dp = 120.dp
    }

    public object Elevation {
        public val level1: Dp = 2.dp
        public val level2: Dp = 6.dp
        public val level3: Dp = 12.dp
    }

    public object Motion {
        public const val MICRO_MS: Int = 100
        public const val NAV_SELECT_MS: Int = 120
        public const val STANDARD_MS: Int = 200
        public const val POPUP_IN_MS: Int = 240
        public const val POPUP_OUT_MS: Int = 180
        public const val EMPHASIS_MS: Int = 420
        public const val BUMP_SHAKE_MS: Int = 160
        public const val SLIDE_OUT_MS: Int = 180
        public const val HEART_LOSS_MS: Int = 300
        public const val COUNT_UP_MS: Int = 500
        public const val TOAST_MS: Long = 2500L
        public const val PRESSED_SCALE: Float = 0.97f
        public const val NAV_SELECT_SCALE: Float = 1.08f
        public const val SUCCESS_POP_SCALE: Float = 1.08f
        public const val POPUP_OVERSHOOT: Float = 1.04f
    }
}
