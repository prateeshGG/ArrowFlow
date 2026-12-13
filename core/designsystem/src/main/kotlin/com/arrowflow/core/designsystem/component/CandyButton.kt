package com.arrowflow.core.designsystem.component

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arrowflow.core.designsystem.theme.ArrowFlowColors
import com.arrowflow.core.designsystem.theme.ArrowFlowTheme
import com.arrowflow.core.designsystem.theme.DisplayFontFamily
import com.arrowflow.core.designsystem.theme.GameTokens

public val MinTouchTargetSize: Dp = GameTokens.Sizes.minTouchTarget
internal const val CANDY_BUTTON_FACE_TAG: String = "candy_button_face"
private val CandyBottomLipDp = 4.dp
private val CandyPressedLipDp = 1.dp
private val CandyPressedShiftDp = 3.dp
private val CandyHighlightHeightDp = 10.dp
private const val DARKEN_LIP_FRACTION = 0.22f
private const val PRESSED_DARKEN_FRACTION = 0.08f
private const val TOP_HIGHLIGHT_ALPHA = 0.22f
private const val DISABLED_ALPHA = 0.65f
private const val INFO_SOFTEN_FRACTION = 0.4f

/**
 * Semantic variants for [CandyButton].
 */
public enum class CandyButtonVariant {
    PRIMARY,
    REWARD,
    SECONDARY,
    DANGER,
    INFO,
}

private data class CandyButtonColors(
    val face: Color,
    val lip: Color,
    val text: Color,
    val textOutline: Color?,
    val border: Color,
    val minHeight: Dp,
)

private fun resolveCandyColors(
    variant: CandyButtonVariant,
    colors: ArrowFlowColors,
): CandyButtonColors =
    when (variant) {
        CandyButtonVariant.PRIMARY ->
            CandyButtonColors(
                face = colors.primaryButtonFill,
                lip = colors.primaryButtonLip,
                text = colors.onPrimaryButton,
                textOutline = colors.primaryButtonTextOutline,
                border = colors.primaryButtonLip,
                minHeight = GameTokens.Sizes.primaryButtonHeight,
            )
        CandyButtonVariant.REWARD ->
            CandyButtonColors(
                face = colors.ctaReward,
                lip = lerp(colors.ctaReward, Color.Black, DARKEN_LIP_FRACTION),
                text = colors.onRewardButton,
                textOutline = null,
                border = lerp(colors.ctaReward, Color.Black, DARKEN_LIP_FRACTION),
                minHeight = GameTokens.Sizes.primaryButtonHeight,
            )
        CandyButtonVariant.SECONDARY ->
            CandyButtonColors(
                face = colors.surface,
                lip = colors.boardBorder,
                text = colors.navInk,
                textOutline = null,
                border = colors.boardBorder,
                minHeight = GameTokens.Sizes.secondaryButtonHeight,
            )
        CandyButtonVariant.DANGER ->
            CandyButtonColors(
                face = colors.dangerCoral,
                lip = colors.dangerCoralLip,
                text = colors.onPrimaryButton,
                textOutline = colors.dangerCoralLip,
                border = colors.dangerCoralLip,
                minHeight = GameTokens.Sizes.primaryButtonHeight,
            )
        CandyButtonVariant.INFO -> {
            // Soft periwinkle face (the Home button in the paused reference), not the full-strength info blue.
            val face = lerp(colors.ctaInfo, Color.White, INFO_SOFTEN_FRACTION)
            val lip = lerp(face, Color.Black, DARKEN_LIP_FRACTION)
            CandyButtonColors(
                face = face,
                lip = lip,
                text = colors.onPrimaryButton,
                textOutline = lip,
                border = lip,
                minHeight = GameTokens.Sizes.primaryButtonHeight,
            )
        }
    }

@Composable
public fun CandyButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: CandyButtonVariant = CandyButtonVariant.PRIMARY,
    enabled: Boolean = true,
    isLoading: Boolean = false,
    leadingIcon: ImageVector? = null,
    @DrawableRes leadingIconRes: Int? = if (variant == CandyButtonVariant.REWARD && leadingIcon == null) ArrowFlowIconRes.PlayReward else null,
    badgeCount: Int? = null,
    contentDescription: String? = null,
) {
    val colors = ArrowFlowTheme.colors
    val palette = resolveCandyColors(variant, colors)
    val motion = ArrowFlowTheme.motion
    val pillShape = RoundedCornerShape(GameTokens.Radius.pill)
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val active = enabled && !isLoading
    val animatePress = isPressed && active && !motion.reducedMotion
    val faceColor = if (isPressed && active) lerp(palette.face, Color.Black, PRESSED_DARKEN_FRACTION) else palette.face
    val pressMs = motion.scaledDuration(GameTokens.Motion.MICRO_MS)
    val pressScale by animateFloatAsState(
        targetValue = if (animatePress) GameTokens.Motion.PRESSED_SCALE else 1f,
        animationSpec = tween(durationMillis = pressMs),
        label = "candyPressScale",
    )
    val bottomPadding by animateDpAsState(
        targetValue = if (animatePress) CandyPressedLipDp else CandyBottomLipDp,
        animationSpec = tween(durationMillis = pressMs),
        label = "candyLip",
    )
    val yOffset by animateDpAsState(
        targetValue = if (animatePress) CandyPressedShiftDp else 0.dp,
        animationSpec = tween(durationMillis = pressMs),
        label = "candyShift",
    )

    Box(
        modifier = modifier.scale(pressScale),
        propagateMinConstraints = badgeCount == null,
    ) {
        Box(
            modifier =
                Modifier
                    .then(if (badgeCount != null) Modifier.fillMaxWidth() else Modifier)
                    .offset(y = yOffset)
                    .defaultMinSize(minWidth = MinTouchTargetSize, minHeight = palette.minHeight)
                    .alpha(if (enabled) 1f else DISABLED_ALPHA)
                    .clip(pillShape)
                    .background(color = palette.lip, shape = pillShape)
                    .clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        enabled = active,
                        role = Role.Button,
                        onClick = onClick,
                    ).semantics {
                        if (contentDescription != null) {
                            this.contentDescription = contentDescription
                        }
                    }.padding(bottom = bottomPadding),
            propagateMinConstraints = true,
        ) {
            CandyButtonFace(
                text = text,
                faceColor = faceColor,
                palette = palette,
                outlined = variant == CandyButtonVariant.SECONDARY,
                pillShape = pillShape,
                isLoading = isLoading,
                leadingIcon = leadingIcon,
                leadingIconRes = leadingIconRes,
            )
        }

        if (badgeCount != null) {
            Box(
                modifier =
                    Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = (-4).dp, y = (-8).dp)
                        .defaultMinSize(minWidth = 26.dp, minHeight = 22.dp)
                        .clip(CircleShape)
                        .background(colors.navInk, CircleShape)
                        .border(1.5.dp, colors.surface, CircleShape)
                        .padding(horizontal = 7.dp, vertical = 2.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "x$badgeCount",
                    color = colors.surface,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun CandyButtonFace(
    text: String,
    faceColor: Color,
    palette: CandyButtonColors,
    outlined: Boolean,
    pillShape: Shape,
    isLoading: Boolean,
    leadingIcon: ImageVector?,
    @DrawableRes leadingIconRes: Int?,
) {
    val borderWidth = if (outlined) 2.dp else 1.5.dp
    Box(
        modifier =
            Modifier
                .testTag(CANDY_BUTTON_FACE_TAG)
                .defaultMinSize(minWidth = MinTouchTargetSize, minHeight = palette.minHeight - CandyBottomLipDp)
                .clip(pillShape)
                .background(color = faceColor, shape = pillShape)
                .border(BorderStroke(borderWidth, palette.border), shape = pillShape),
        contentAlignment = Alignment.Center,
    ) {
        CandyButtonHighlight(pillShape = pillShape, modifier = Modifier.matchParentSize())
        if (isLoading) {
            CircularProgressIndicator(
                color = palette.text,
                strokeWidth = 2.5.dp,
                modifier = Modifier.size(22.dp),
            )
        } else {
            CandyButtonLabelRow(
                text = text,
                tint = palette.text,
                outlineColor = palette.textOutline,
                leadingIcon = leadingIcon,
                leadingIconRes = leadingIconRes,
            )
        }
    }
}

@Composable
private fun CandyButtonHighlight(
    pillShape: Shape,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier) {
        Box(
            modifier =
                Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(CandyHighlightHeightDp)
                    .padding(horizontal = 14.dp)
                    .background(
                        brush =
                            Brush.verticalGradient(
                                colors =
                                    listOf(
                                        Color.White.copy(alpha = TOP_HIGHLIGHT_ALPHA),
                                        Color.Transparent,
                                    ),
                            ),
                        shape = pillShape,
                    ),
        )
    }
}

@Composable
private fun CandyButtonLabelRow(
    text: String,
    tint: Color,
    outlineColor: Color?,
    leadingIcon: ImageVector?,
    @DrawableRes leadingIconRes: Int?,
) {
    val baseStyle =
        MaterialTheme.typography.labelLarge.copy(
            fontFamily = DisplayFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 16.sp,
            shadow =
                outlineColor?.let {
                    Shadow(color = it, offset = Offset(0f, 1.5f), blurRadius = 1.5f)
                },
        )
    Row(
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leadingIconRes != null) {
            ArrowFlowIcon(
                resId = leadingIconRes,
                contentDescription = null,
                size = 22.dp,
            )
        } else if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(20.dp),
            )
        }
        Text(
            text = text,
            color = tint,
            style = baseStyle,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
