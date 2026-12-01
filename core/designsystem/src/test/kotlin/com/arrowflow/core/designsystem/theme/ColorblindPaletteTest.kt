package com.arrowflow.core.designsystem.theme

import androidx.compose.ui.unit.sp
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ColorblindPaletteTest {
    @Test
    fun allModesAndThemesProvideDistinctColorsUniqueTailMarksAndPatterns() {
        for (theme in ArrowFlowThemeId.entries) {
            for (mode in ColorblindMode.entries) {
                val palette = ArrowFlowPalettes.forTheme(themeId = theme, mode = mode)
                assertThat(palette.colorblindMode).isEqualTo(mode)
                assertThat(palette.arrowTokens).hasSize(6)

                val distinctFills = palette.arrowTokens.map { it.fill }.toSet()
                val distinctMarks = palette.arrowTokens.map { it.tailMark }.toSet()
                val distinctPatterns = palette.arrowTokens.map { it.linePattern }.toSet()
                assertThat(distinctFills).hasSize(palette.arrowTokens.size)
                assertThat(distinctMarks).hasSize(ArrowTailMark.entries.size)
                assertThat(distinctPatterns).hasSize(ArrowLinePattern.entries.size)

                for (token in palette.arrowTokens) {
                    assertThat(wcagContrastRatio(token.fill, token.onFill)).isAtLeast(4.5)
                    assertThat(token.semanticTag).isNotEmpty()
                }
            }
        }
    }

    @Test
    fun colorblindPaletteMaintainsHighLuminanceSpreadAcrossAllSixTokens() {
        val palette = ArrowFlowPalettes.forMode(ColorblindMode.COLORBLIND)
        val sortedLuminances = palette.arrowTokens.map { relativeLuminance(it.fill) }.sorted()
        val totalSpan = sortedLuminances.last() - sortedLuminances.first()
        assertThat(totalSpan).isAtLeast(0.50)

        for (i in 0 until sortedLuminances.lastIndex) {
            val step = sortedLuminances[i + 1] - sortedLuminances[i]
            assertThat(step).isAtLeast(0.035)
        }
    }

    @Test
    fun typographyEnforcesMinimum14SpAndProjectFontFamiliesAcrossAllSlots() {
        val allowedFamilies = setOf(DisplayFontFamily, BodyFontFamily)
        val allStyles =
            listOf(
                ArrowFlowTypography.displayLarge,
                ArrowFlowTypography.displayMedium,
                ArrowFlowTypography.displaySmall,
                ArrowFlowTypography.headlineLarge,
                ArrowFlowTypography.headlineMedium,
                ArrowFlowTypography.headlineSmall,
                ArrowFlowTypography.titleLarge,
                ArrowFlowTypography.titleMedium,
                ArrowFlowTypography.titleSmall,
                ArrowFlowTypography.bodyLarge,
                ArrowFlowTypography.bodyMedium,
                ArrowFlowTypography.bodySmall,
                ArrowFlowTypography.labelLarge,
                ArrowFlowTypography.labelMedium,
                ArrowFlowTypography.labelSmall,
            )
        allStyles.forEach { style ->
            assertThat(style.fontSize.value).isAtLeast(14.sp.value)
            assertThat(style.fontFamily).isIn(allowedFamilies)
        }
    }

    @Test
    fun allThemeTokensMeetMinimum4Point5ContrastAcrossTextAndCtas() {
        for (theme in ArrowFlowThemeId.entries) {
            val tokens = ArrowFlowThemeCatalog.tokensFor(theme)
            assertThat(wcagContrastRatio(tokens.textPrimary, tokens.bg)).isAtLeast(4.5)
            assertThat(wcagContrastRatio(tokens.textPrimary, tokens.surface)).isAtLeast(4.5)
            assertThat(wcagContrastRatio(tokens.textPrimary, tokens.surfaceRaised)).isAtLeast(4.5)
            assertThat(wcagContrastRatio(tokens.textMuted, tokens.bg)).isAtLeast(4.5)
            assertThat(wcagContrastRatio(tokens.textMuted, tokens.surface)).isAtLeast(4.5)
            assertThat(wcagContrastRatio(tokens.textMuted, tokens.surfaceRaised)).isAtLeast(4.5)
            assertThat(wcagContrastRatio(tokens.onPrimaryButton, tokens.ctaPrimary)).isAtLeast(4.5)
            assertThat(wcagContrastRatio(tokens.onRewardButton, tokens.ctaReward)).isAtLeast(4.5)
            assertThat(wcagContrastRatio(tokens.onPrimaryButton, tokens.danger)).isAtLeast(4.5)
        }
    }
}
