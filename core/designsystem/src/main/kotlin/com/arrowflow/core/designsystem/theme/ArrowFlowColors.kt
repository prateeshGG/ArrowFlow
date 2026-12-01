package com.arrowflow.core.designsystem.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * Cosmetic ArrowFlow themes shipped as data (§4 Design System Short).
 */
public enum class ArrowFlowThemeId(
    public val id: String,
    public val isDark: Boolean,
) {
    CLASSIC_PAPER("classic_paper", isDark = false),
    MIDNIGHT("midnight", isDark = true),
    SUNSET("sunset", isDark = false),
    FOREST("forest", isDark = false),
    OCEAN("ocean", isDark = false),
    MONO("mono", isDark = false),
    ;

    public companion object {
        public fun fromId(raw: String): ArrowFlowThemeId =
            when (raw.trim().lowercase()) {
                "default", "classic", "classic_paper" -> CLASSIC_PAPER
                "midnight", "midnight_neon", "dark" -> MIDNIGHT
                "sunset" -> SUNSET
                "forest" -> FOREST
                "ocean" -> OCEAN
                "mono" -> MONO
                else -> CLASSIC_PAPER
            }
    }
}

/**
 * Theme-agnostic ArrowFlow color tokens supporting Classic Paper (default) and cosmetic themes.
 */
@Immutable
public data class ArrowFlowColors(
    public val themeId: ArrowFlowThemeId = ArrowFlowThemeId.CLASSIC_PAPER,
    public val bg: Color,
    public val surface: Color,
    public val surfaceRaised: Color,
    public val boardPanel: Color,
    public val boardBorder: Color,
    public val gridDot: Color,
    public val textPrimary: Color,
    public val textMuted: Color,
    public val ctaPrimary: Color,
    public val ctaReward: Color,
    public val ctaInfo: Color,
    public val danger: Color,
    public val star: Color,
    public val onCta: Color,
    public val onPrimaryButton: Color,
    public val onRewardButton: Color,
    public val scrim: Color,
    public val bannerBg: Color,
    public val isDark: Boolean,
    public val navInk: Color = PaperNavInk,
    public val navSelected: Color = PaperNavSelected,
    public val offlineBannerBg: Color = PaperOfflineBannerBg,
    public val offlineBannerText: Color = PaperOfflineBannerText,
    public val offlineBannerBorder: Color = PaperOfflineBannerBorder,
    public val primaryButtonFill: Color = PaperTealBrand,
    public val primaryButtonLip: Color = PaperTealAccent,
    public val primaryButtonTextOutline: Color = PaperNavSelected,
    public val dangerCoral: Color = PaperDangerCoral,
    public val dangerCoralLip: Color = PaperDangerCoralLip,
    public val emptyStateText: Color = PaperEmptyStateText,
    public val badgeRed: Color = PaperHeartRed,
)

// Classic Paper (Default light theme from Design System Short §4 & UI Alignment §1/§4)
internal val PaperBg = Color(0xFFFBF7F2)
internal val PaperSurface = Color(0xFFFFFFFF)
internal val PaperSurfaceRaised = Color(0xFFF5EFE7)
internal val PaperBoardPanel = Color(0xFFFFFDFB)
internal val PaperBoardBorder = Color(0xFFD9CBC2)
internal val PaperInkBody = Color(0xFF2F2A2A)
internal val PaperInkTitle = Color(0xFF5B4A4A)
internal val PaperNavInk = Color(0xFF4B3437)
internal val PaperNavSelected = Color(0xFF215359)
internal val PaperGridDot = Color(0x142F2A2A)
internal val PaperTealAccent = Color(0xFF2E7E76)
internal val PaperTealBrand = Color(0xFF4FA59C)
internal val PaperAmberReward = Color(0xFFF8AE50)
internal val PaperOfflineBannerBg = Color(0xFFFECB79)
internal val PaperOfflineBannerText = Color(0xFF6B3F0B)
internal val PaperOfflineBannerBorder = Color(0xFFD99B38)
internal val PaperInfoBlue = Color(0xFF3C6E9F)
internal val PaperDanger = Color(0xFFC93B38)
internal val PaperDangerCoral = Color(0xFFFF7E67)
internal val PaperDangerCoralLip = Color(0xFFD95F4A)
internal val PaperHeartRed = Color(0xFFEF5350)
internal val PaperStarGold = Color(0xFFFFC233)
internal val PaperBannerBg = Color(0xFFFFF0D6)
internal val PaperEmptyStateText = Color(0xFF816360)
internal val PureWhite = Color(0xFFFFFFFF)

// Midnight (Dark theme from Design System Short §4)
internal val MidnightBg = Color(0xFF14182B)
internal val MidnightSurface = Color(0xFF1B2038)
internal val MidnightSurfaceRaised = Color(0xFF252C4D)
internal val MidnightBoardPanel = Color(0xFF1D2340)
internal val MidnightBoardBorder = Color(0xFF38416E)
internal val MidnightGridDot = Color(0x28EDEAF5)
internal val MidnightTextPrimary = Color(0xFFEDEAF5)
internal val MidnightTextMuted = Color(0xFFB5B3CE)
internal val MidnightTealPrimary = Color(0xFF5BC2B6)
internal val MidnightTealLip = Color(0xFF2E7E76)
internal val MidnightAmberReward = Color(0xFFFFBC5C)
internal val MidnightInfoSky = Color(0xFF6AB8FF)
internal val MidnightDanger = Color(0xFFFF7A76)
internal val MidnightDangerLip = Color(0xFFC94A46)
internal val MidnightStar = Color(0xFFFFD54A)
internal val MidnightOnCta = Color(0xFF14182B)

// Sunset theme
internal val SunsetBg = Color(0xFFFFF4EE)
internal val SunsetSurface = Color(0xFFFFFFFF)
internal val SunsetSurfaceRaised = Color(0xFFFDE7DC)
internal val SunsetBoardPanel = Color(0xFFFFFAF7)
internal val SunsetBoardBorder = Color(0xFFE5C0B0)
internal val SunsetTextPrimary = Color(0xFF362421)
internal val SunsetTextMuted = Color(0xFF6E4B44)
internal val SunsetPrimary = Color(0xFFC04E37)

// Forest theme
internal val ForestBg = Color(0xFFF3F8F3)
internal val ForestSurface = Color(0xFFFFFFFF)
internal val ForestSurfaceRaised = Color(0xFFE3EFE5)
internal val ForestBoardPanel = Color(0xFFFAFDFA)
internal val ForestBoardBorder = Color(0xFFBED4C2)
internal val ForestTextPrimary = Color(0xFF1F3126)
internal val ForestTextMuted = Color(0xFF476351)
internal val ForestPrimary = Color(0xFF2D7654)

// Ocean theme
internal val OceanBg = Color(0xFFF1F7FB)
internal val OceanSurface = Color(0xFFFFFFFF)
internal val OceanSurfaceRaised = Color(0xFFE1EEF7)
internal val OceanBoardPanel = Color(0xFFFAFCFE)
internal val OceanBoardBorder = Color(0xFFBAD2E2)
internal val OceanTextPrimary = Color(0xFF1C2D3D)
internal val OceanTextMuted = Color(0xFF47627A)
internal val OceanPrimary = Color(0xFF256D94)

// Mono theme
internal val MonoBg = Color(0xFFF4F4F6)
internal val MonoSurface = Color(0xFFFFFFFF)
internal val MonoSurfaceRaised = Color(0xFFE7E8EC)
internal val MonoBoardPanel = Color(0xFFFCFCFD)
internal val MonoBoardBorder = Color(0xFFC6C8D0)
internal val MonoTextPrimary = Color(0xFF1F2128)
internal val MonoTextMuted = Color(0xFF525666)
internal val MonoPrimary = Color(0xFF3E4250)

public val ArrowFlowClassicPaperTokens: ArrowFlowColors =
    ArrowFlowColors(
        bg = PaperBg,
        surface = PaperSurface,
        surfaceRaised = PaperSurfaceRaised,
        boardPanel = PaperBoardPanel,
        boardBorder = PaperBoardBorder,
        gridDot = PaperGridDot,
        textPrimary = PaperInkBody,
        textMuted = PaperInkTitle,
        ctaPrimary = PaperTealAccent,
        ctaReward = PaperAmberReward,
        ctaInfo = PaperInfoBlue,
        danger = PaperDanger,
        star = PaperStarGold,
        onCta = PureWhite,
        onPrimaryButton = PureWhite,
        onRewardButton = PaperInkBody,
        scrim = PaperInkBody.copy(alpha = 0.55f),
        bannerBg = PaperBannerBg,
        isDark = false,
        navInk = PaperNavInk,
        navSelected = PaperNavSelected,
        offlineBannerBg = PaperOfflineBannerBg,
        offlineBannerText = PaperOfflineBannerText,
        offlineBannerBorder = PaperOfflineBannerBorder,
        primaryButtonFill = PaperTealBrand,
        primaryButtonLip = PaperTealAccent,
        primaryButtonTextOutline = PaperNavSelected,
        dangerCoral = PaperDangerCoral,
        dangerCoralLip = PaperDangerCoralLip,
        emptyStateText = PaperEmptyStateText,
        badgeRed = PaperHeartRed,
    )

public val ArrowFlowDarkTokens: ArrowFlowColors =
    ArrowFlowColors(
        bg = MidnightBg,
        surface = MidnightSurface,
        surfaceRaised = MidnightSurfaceRaised,
        boardPanel = MidnightBoardPanel,
        boardBorder = MidnightBoardBorder,
        gridDot = MidnightGridDot,
        textPrimary = MidnightTextPrimary,
        textMuted = MidnightTextMuted,
        ctaPrimary = MidnightTealPrimary,
        ctaReward = MidnightAmberReward,
        ctaInfo = MidnightInfoSky,
        danger = MidnightDanger,
        star = MidnightStar,
        onCta = MidnightOnCta,
        onPrimaryButton = MidnightOnCta,
        onRewardButton = MidnightOnCta,
        scrim = Color.Black.copy(alpha = 0.65f),
        bannerBg = Color(0xFF3D3020),
        isDark = true,
        navInk = MidnightTextMuted,
        navSelected = MidnightTealPrimary,
        offlineBannerBg = Color(0xFF4A3920),
        offlineBannerText = Color(0xFFFFE1A8),
        offlineBannerBorder = Color(0xFF8C6B32),
        primaryButtonFill = MidnightTealPrimary,
        primaryButtonLip = MidnightTealLip,
        primaryButtonTextOutline = MidnightOnCta,
        dangerCoral = MidnightDanger,
        dangerCoralLip = MidnightDangerLip,
        emptyStateText = MidnightTextMuted,
        badgeRed = PaperHeartRed,
    )

public val ArrowFlowSunsetTokens: ArrowFlowColors =
    ArrowFlowClassicPaperTokens.copy(
        bg = SunsetBg,
        surface = SunsetSurface,
        surfaceRaised = SunsetSurfaceRaised,
        boardPanel = SunsetBoardPanel,
        boardBorder = SunsetBoardBorder,
        gridDot = SunsetTextPrimary.copy(alpha = 0.08f),
        textPrimary = SunsetTextPrimary,
        textMuted = SunsetTextMuted,
        ctaPrimary = SunsetPrimary,
        primaryButtonFill = SunsetPrimary,
        primaryButtonLip = Color(0xFF8F3826),
        scrim = SunsetTextPrimary.copy(alpha = 0.55f),
    )

public val ArrowFlowForestTokens: ArrowFlowColors =
    ArrowFlowClassicPaperTokens.copy(
        bg = ForestBg,
        surface = ForestSurface,
        surfaceRaised = ForestSurfaceRaised,
        boardPanel = ForestBoardPanel,
        boardBorder = ForestBoardBorder,
        gridDot = ForestTextPrimary.copy(alpha = 0.08f),
        textPrimary = ForestTextPrimary,
        textMuted = ForestTextMuted,
        ctaPrimary = ForestPrimary,
        primaryButtonFill = ForestPrimary,
        primaryButtonLip = Color(0xFF1E523A),
        scrim = ForestTextPrimary.copy(alpha = 0.55f),
    )

public val ArrowFlowOceanTokens: ArrowFlowColors =
    ArrowFlowClassicPaperTokens.copy(
        bg = OceanBg,
        surface = OceanSurface,
        surfaceRaised = OceanSurfaceRaised,
        boardPanel = OceanBoardPanel,
        boardBorder = OceanBoardBorder,
        gridDot = OceanTextPrimary.copy(alpha = 0.08f),
        textPrimary = OceanTextPrimary,
        textMuted = OceanTextMuted,
        ctaPrimary = OceanPrimary,
        primaryButtonFill = OceanPrimary,
        primaryButtonLip = Color(0xFF184B68),
        scrim = OceanTextPrimary.copy(alpha = 0.55f),
    )

public val ArrowFlowMonoTokens: ArrowFlowColors =
    ArrowFlowClassicPaperTokens.copy(
        bg = MonoBg,
        surface = MonoSurface,
        surfaceRaised = MonoSurfaceRaised,
        boardPanel = MonoBoardPanel,
        boardBorder = MonoBoardBorder,
        gridDot = MonoTextPrimary.copy(alpha = 0.08f),
        textPrimary = MonoTextPrimary,
        textMuted = MonoTextMuted,
        ctaPrimary = MonoPrimary,
        primaryButtonFill = MonoPrimary,
        primaryButtonLip = Color(0xFF282B36),
        scrim = MonoTextPrimary.copy(alpha = 0.55f),
    )

public object ArrowFlowThemeCatalog {
    public fun tokensFor(themeId: ArrowFlowThemeId): ArrowFlowColors =
        when (themeId) {
            ArrowFlowThemeId.CLASSIC_PAPER -> ArrowFlowClassicPaperTokens.copy(themeId = themeId)
            ArrowFlowThemeId.MIDNIGHT -> ArrowFlowDarkTokens.copy(themeId = themeId)
            ArrowFlowThemeId.SUNSET -> ArrowFlowSunsetTokens.copy(themeId = themeId)
            ArrowFlowThemeId.FOREST -> ArrowFlowForestTokens.copy(themeId = themeId)
            ArrowFlowThemeId.OCEAN -> ArrowFlowOceanTokens.copy(themeId = themeId)
            ArrowFlowThemeId.MONO -> ArrowFlowMonoTokens.copy(themeId = themeId)
        }

    public fun colorSchemeFor(themeId: ArrowFlowThemeId): ColorScheme {
        val c = tokensFor(themeId)
        return if (c.isDark) {
            darkColorScheme(
                primary = c.ctaPrimary,
                onPrimary = c.onPrimaryButton,
                primaryContainer = c.surfaceRaised,
                onPrimaryContainer = c.textPrimary,
                secondary = c.ctaInfo,
                onSecondary = c.onCta,
                secondaryContainer = c.surface,
                onSecondaryContainer = c.textPrimary,
                tertiary = c.ctaReward,
                onTertiary = c.onRewardButton,
                background = c.bg,
                onBackground = c.textPrimary,
                surface = c.surface,
                onSurface = c.textPrimary,
                surfaceVariant = c.surfaceRaised,
                onSurfaceVariant = c.textMuted,
                outline = c.boardBorder,
                error = c.danger,
                onError = c.onCta,
            )
        } else {
            lightColorScheme(
                primary = c.ctaPrimary,
                onPrimary = c.onPrimaryButton,
                primaryContainer = c.surfaceRaised,
                onPrimaryContainer = c.textPrimary,
                secondary = c.ctaInfo,
                onSecondary = PureWhite,
                secondaryContainer = c.surface,
                onSecondaryContainer = c.textPrimary,
                tertiary = c.ctaReward,
                onTertiary = c.onRewardButton,
                background = c.bg,
                onBackground = c.textPrimary,
                surface = c.surface,
                onSurface = c.textPrimary,
                surfaceVariant = c.surfaceRaised,
                onSurfaceVariant = c.textMuted,
                outline = c.boardBorder,
                error = c.danger,
                onError = PureWhite,
            )
        }
    }
}

public val ArrowFlowLightColorScheme: ColorScheme =
    ArrowFlowThemeCatalog.colorSchemeFor(ArrowFlowThemeId.CLASSIC_PAPER)

public val ArrowFlowDarkColorScheme: ColorScheme =
    ArrowFlowThemeCatalog.colorSchemeFor(ArrowFlowThemeId.MIDNIGHT)
