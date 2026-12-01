package com.arrowflow.core.designsystem.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Accessibility color modes supported across the game board and design system.
 */
public enum class ColorblindMode {
    DEFAULT,
    COLORBLIND,
}

/**
 * Tail marks added in [ColorblindMode.COLORBLIND] so color is never the sole signal.
 */
public enum class ArrowTailMark {
    DOT,
    RING,
    SQUARE,
    DIAMOND,
    BAR,
    TRIANGLE,
}

/**
 * Line patterns paired with colors in [ColorblindMode.COLORBLIND] (§4 Design System Short).
 */
public enum class ArrowLinePattern {
    SOLID,
    DASHED,
    DOTTED,
    DASH_DOT,
    LONG_DASH,
    DOUBLE_DOT,
}

/**
 * Visual styling for a single flat-colored arrow group with darker outline, soft shadow, and non-color cues.
 */
@Immutable
public data class ArrowVisualToken(
    public val fill: Color,
    public val outline: Color,
    public val highlight: Color,
    public val shadow: Color,
    public val onFill: Color,
    public val tailMark: ArrowTailMark,
    public val linePattern: ArrowLinePattern,
    public val semanticTag: String,
)

/**
 * Semantic board and arrow token palette resolved by [ArrowFlowThemeId] and [ColorblindMode].
 */
@Immutable
public data class ArrowFlowPalette(
    public val colorblindMode: ColorblindMode,
    public val boardPanel: Color,
    public val boardBorder: Color,
    public val gridDot: Color,
    public val hintGlow: Color,
    public val blockerFlash: Color,
    public val success: Color,
    public val arrowTokens: List<ArrowVisualToken>,
)

public object ArrowFlowPalettes {
    private const val OUTLINE_DARKEN_RATIO = 0.24f
    private const val MIDNIGHT_BRIGHTEN_RATIO = 0.12f
    private const val HIGHLIGHT_ALPHA = 0.22f
    private const val SHADOW_ALPHA = 0.12f
    private const val DARK_SHADOW_ALPHA = 0.30f
    private const val WCAG_MIN_CONTRAST = 4.5

    private val HighlightWhite = Color(0xFFFFFFFF).copy(alpha = HIGHLIGHT_ALPHA)
    private val HintGlowLight = Color(0xFFF4F5FF)

    // Classic Paper arrow palette (§4 Design System Short): deep blue, teal, coral, amber, violet, slate
    private val PaperBlue = Color(0xFF3C6E9F)
    private val PaperTeal = Color(0xFF62B0A8)
    private val PaperCoral = Color(0xFFFF7E67)
    private val PaperAmber = Color(0xFFF8AE50)
    private val PaperViolet = Color(0xFF9A62B0)
    private val PaperSlate = Color(0xFF6F7694)

    // Sunset, Forest, Ocean, Mono arrow palettes
    private val SunsetColors =
        listOf(
            Color(0xFFE86F52),
            Color(0xFFD95375),
            Color(0xFFF5A64B),
            Color(0xFF7D5BA6),
            Color(0xFF476C9B),
            Color(0xFF3E9E8C),
        )
    private val ForestColors =
        listOf(
            Color(0xFF3D8B68),
            Color(0xFF70A354),
            Color(0xFFD49B38),
            Color(0xFF5D768A),
            Color(0xFF9A6B4F),
            Color(0xFF3C8A8E),
        )
    private val OceanColors =
        listOf(
            Color(0xFF2B679B),
            Color(0xFF39A0A8),
            Color(0xFFF07B67),
            Color(0xFFE3A84B),
            Color(0xFF5F6CAF),
            Color(0xFF4F7B8F),
        )
    private val MonoColors =
        listOf(
            Color(0xFF2B2E38),
            Color(0xFF505566),
            Color(0xFF747B8E),
            Color(0xFF3E4A5C),
            Color(0xFF625B6B),
            Color(0xFF8B909E),
        )

    // Colorblind high-luminance-spread palette (6 distinct luminances + tail marks + dash patterns)
    private val CbBlue = Color(0xFF1F4E8C)
    private val CbPurple = Color(0xFF7C3AED)
    private val CbOrange = Color(0xFFE8641B)
    private val CbTeal = Color(0xFF34A89A)
    private val CbPink = Color(0xFFF472B6)
    private val CbYellow = Color(0xFFFCE36D)

    public fun forMode(mode: ColorblindMode): ArrowFlowPalette = forTheme(ArrowFlowThemeId.CLASSIC_PAPER, mode)

    public fun forTheme(
        themeId: ArrowFlowThemeId,
        mode: ColorblindMode = ColorblindMode.DEFAULT,
    ): ArrowFlowPalette {
        val colors = ArrowFlowThemeCatalog.tokensFor(themeId)
        val shadowColor =
            if (colors.isDark) {
                Color.Black.copy(alpha = DARK_SHADOW_ALPHA)
            } else {
                colors.textPrimary.copy(alpha = SHADOW_ALPHA)
            }
        val tokens =
            if (mode == ColorblindMode.COLORBLIND) {
                buildColorblindTokens(shadowColor, brightenForDark = colors.isDark)
            } else {
                buildThemeArrowTokens(themeId, shadowColor)
            }
        return ArrowFlowPalette(
            colorblindMode = mode,
            boardPanel = colors.boardPanel,
            boardBorder = colors.boardBorder,
            gridDot = colors.gridDot,
            hintGlow = if (colors.isDark) HintGlowLight else colors.ctaPrimary,
            blockerFlash = colors.danger,
            success = colors.ctaPrimary,
            arrowTokens = tokens,
        )
    }

    private fun buildThemeArrowTokens(
        themeId: ArrowFlowThemeId,
        shadowColor: Color,
    ): List<ArrowVisualToken> {
        val baseFills =
            when (themeId) {
                ArrowFlowThemeId.CLASSIC_PAPER ->
                    listOf(PaperBlue, PaperTeal, PaperCoral, PaperAmber, PaperViolet, PaperSlate)
                ArrowFlowThemeId.MIDNIGHT ->
                    listOf(PaperBlue, PaperTeal, PaperCoral, PaperAmber, PaperViolet, PaperSlate)
                        .map { lerp(it, Color.White, MIDNIGHT_BRIGHTEN_RATIO) }
                ArrowFlowThemeId.SUNSET -> SunsetColors
                ArrowFlowThemeId.FOREST -> ForestColors
                ArrowFlowThemeId.OCEAN -> OceanColors
                ArrowFlowThemeId.MONO -> MonoColors
            }
        val tags = listOf("blue", "teal", "coral", "amber", "violet", "slate")
        val marks = ArrowTailMark.entries
        val patterns = ArrowLinePattern.entries
        return baseFills.mapIndexed { index, fill ->
            ArrowVisualToken(
                fill = fill,
                outline = lerp(fill, Color.Black, OUTLINE_DARKEN_RATIO),
                highlight = HighlightWhite,
                shadow = shadowColor,
                onFill = bestInkOn(fill),
                tailMark = marks[index],
                linePattern = patterns[index],
                semanticTag = "${themeId.id}_${tags[index]}",
            )
        }
    }

    private fun buildColorblindTokens(
        shadowColor: Color,
        brightenForDark: Boolean,
    ): List<ArrowVisualToken> {
        val fills =
            listOf(CbBlue, CbPurple, CbOrange, CbTeal, CbPink, CbYellow).map { fill ->
                if (brightenForDark) lerp(fill, Color.White, MIDNIGHT_BRIGHTEN_RATIO) else fill
            }
        val tags = listOf("cb-blue", "cb-purple", "cb-orange", "cb-teal", "cb-pink", "cb-yellow")
        val marks = ArrowTailMark.entries
        val patterns = ArrowLinePattern.entries
        return fills.mapIndexed { index, fill ->
            ArrowVisualToken(
                fill = fill,
                outline = lerp(fill, Color.Black, OUTLINE_DARKEN_RATIO),
                highlight = HighlightWhite,
                shadow = shadowColor,
                onFill = bestInkOn(fill),
                tailMark = marks[index],
                linePattern = patterns[index],
                semanticTag = tags[index],
            )
        }
    }

    private fun bestInkOn(fill: Color): Color {
        val inkContrast = wcagContrastRatio(fill, PaperInkBody)
        val whiteContrast = wcagContrastRatio(fill, PureWhite)
        return when {
            inkContrast >= WCAG_MIN_CONTRAST && inkContrast >= whiteContrast -> PaperInkBody
            whiteContrast >= WCAG_MIN_CONTRAST -> PureWhite
            wcagContrastRatio(fill, Color.Black) >= whiteContrast -> Color.Black
            else -> PureWhite
        }
    }
}

/**
 * Computes WCAG 2.1 contrast ratio (`1.0` to `21.0`) between two opaque sRGB [Color] values.
 */
public fun wcagContrastRatio(
    first: Color,
    second: Color,
): Double {
    val l1 = relativeLuminance(first)
    val l2 = relativeLuminance(second)
    val lighter = max(l1, l2)
    val darker = min(l1, l2)
    return (lighter + WCAG_LUMINANCE_OFFSET) / (darker + WCAG_LUMINANCE_OFFSET)
}

public fun relativeLuminance(color: Color): Double {
    val r = linearizeChannel(color.red.toDouble())
    val g = linearizeChannel(color.green.toDouble())
    val b = linearizeChannel(color.blue.toDouble())
    return LUMINANCE_RED * r + LUMINANCE_GREEN * g + LUMINANCE_BLUE * b
}

private fun linearizeChannel(channel: Double): Double =
    if (channel <= SRGB_LINEAR_THRESHOLD) {
        channel / SRGB_LINEAR_DIVISOR
    } else {
        ((channel + SRGB_OFFSET) / SRGB_SCALE).pow(SRGB_GAMMA)
    }

private const val WCAG_LUMINANCE_OFFSET = 0.05
private const val LUMINANCE_RED = 0.2126
private const val LUMINANCE_GREEN = 0.7152
private const val LUMINANCE_BLUE = 0.0722
private const val SRGB_LINEAR_THRESHOLD = 0.03928
private const val SRGB_LINEAR_DIVISOR = 12.92
private const val SRGB_OFFSET = 0.055
private const val SRGB_SCALE = 1.055
private const val SRGB_GAMMA = 2.4
