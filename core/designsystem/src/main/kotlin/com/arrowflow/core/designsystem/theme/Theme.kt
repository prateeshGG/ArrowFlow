package com.arrowflow.core.designsystem.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Motion preferences propagated through [ArrowFlowTheme] for reduced-motion accessibility.
 */
@Immutable
public data class MotionConfig(
    public val reducedMotion: Boolean = false,
    public val animationSpeedMultiplier: Float = 1.0f,
) {
    /** Cuts durations in half when [reducedMotion] is enabled (§2.4 Design System Short). */
    public fun scaledDuration(baseMs: Int): Int {
        val factor = if (reducedMotion) 0.5f else (1f / animationSpeedMultiplier.coerceAtLeast(0.5f))
        return (baseMs * factor).toInt().coerceAtLeast(1)
    }
}

public val LocalArrowFlowColors: ProvidableCompositionLocal<ArrowFlowColors> =
    staticCompositionLocalOf { ArrowFlowClassicPaperTokens }

public val LocalArrowFlowPalette: ProvidableCompositionLocal<ArrowFlowPalette> =
    staticCompositionLocalOf { ArrowFlowPalettes.forTheme(ArrowFlowThemeId.CLASSIC_PAPER, ColorblindMode.DEFAULT) }

public val LocalArrowFlowShapes: ProvidableCompositionLocal<ArrowFlowShapeTokens> =
    staticCompositionLocalOf { ArrowFlowShapeDefaults }

public val LocalMotionConfig: ProvidableCompositionLocal<MotionConfig> =
    staticCompositionLocalOf { MotionConfig() }

public object ArrowFlowTheme {
    public val themeId: ArrowFlowThemeId
        @Composable
        @ReadOnlyComposable
        get() = LocalArrowFlowColors.current.themeId

    public val colors: ArrowFlowColors
        @Composable
        @ReadOnlyComposable
        get() = LocalArrowFlowColors.current

    public val palette: ArrowFlowPalette
        @Composable
        @ReadOnlyComposable
        get() = LocalArrowFlowPalette.current

    public val shapes: ArrowFlowShapeTokens
        @Composable
        @ReadOnlyComposable
        get() = LocalArrowFlowShapes.current

    public val motion: MotionConfig
        @Composable
        @ReadOnlyComposable
        get() = LocalMotionConfig.current
}

/**
 * ArrowFlow theme supporting Classic Paper (default light), Midnight (dark), Sunset, Forest, Ocean, and Mono.
 */
@Composable
public fun ArrowFlowTheme(
    themeId: String = ArrowFlowThemeId.CLASSIC_PAPER.id,
    colorblindMode: ColorblindMode = ColorblindMode.DEFAULT,
    reducedMotion: Boolean = false,
    animationSpeedMultiplier: Float = 1.0f,
    content: @Composable () -> Unit,
) {
    val resolvedTheme = ArrowFlowThemeId.fromId(themeId)
    val colors = ArrowFlowThemeCatalog.tokensFor(resolvedTheme)
    val palette = ArrowFlowPalettes.forTheme(resolvedTheme, colorblindMode)
    val colorScheme = ArrowFlowThemeCatalog.colorSchemeFor(resolvedTheme)
    val motionConfig =
        MotionConfig(
            reducedMotion = reducedMotion,
            animationSpeedMultiplier = if (reducedMotion) 0f else animationSpeedMultiplier,
        )

    CompositionLocalProvider(
        LocalArrowFlowColors provides colors,
        LocalArrowFlowPalette provides palette,
        LocalArrowFlowShapes provides ArrowFlowShapeDefaults,
        LocalMotionConfig provides motionConfig,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = ArrowFlowTypography,
            shapes = ArrowFlowShapes,
            content = content,
        )
    }
}
