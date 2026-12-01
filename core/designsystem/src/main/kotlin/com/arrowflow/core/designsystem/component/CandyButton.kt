package com.arrowflow.core.designsystem.component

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.arrowflow.core.designsystem.theme.ArrowFlowColors
import com.arrowflow.core.designsystem.theme.ArrowFlowTheme
import com.arrowflow.core.designsystem.theme.GameTokens

public val MinTouchTargetSize: Dp = GameTokens.Sizes.minTouchTarget
internal const val CANDY_BUTTON_FACE_TAG: String = "candy_button_face"
private val CandyBottomLipDp = 4.dp
private val CandyPressedLipDp = 1.dp
private val CandyHighlightHeightDp = 10.dp
private const val DARKEN_LIP_FRACTION = 0.25f
private const val PRESSED_DARKEN_FRACTION = 0.08f
private const val TOP_HIGHLIGHT_ALPHA = 0.24f
private const val DISABLED_ALPHA = 0.40f

/**
 * Semantic variants for [CandyButton].
 */
public enum class CandyButtonVariant {
    PRIMARY,
    REWARD,
    SECONDARY,
    DANGER,
}

private data class CandyButtonColors(
    val face: Color,
    val text: Color,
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
                face = colors.ctaPrimary,
                text = colors.onPrimaryButton,
                border = lerp(colors.ctaPrimary, Color.Black, DARKEN_LIP_FRACTION),
                minHeight = GameTokens.Sizes.primaryButtonHeight,
            )
        CandyButtonVariant.REWARD ->
            CandyButtonColors(
                face = colors.ctaReward,
                text = colors.onRewardButton,
                border = lerp(colors.ctaReward, Color.Black, DARKEN_LIP_FRACTION),
                minHeight = GameTokens.Sizes.primaryButtonHeight,
            )
        CandyButtonVariant.SECONDARY ->
            CandyButtonColors(
                face = colors.surface,
                text = colors.ctaPrimary,
                border = colors.ctaPrimary,
                minHeight = GameTokens.Sizes.secondaryButtonHeight,
            )
        CandyButtonVariant.DANGER ->
            CandyButtonColors(
                face = colors.danger,
                text = colors.onPrimaryButton,
                border = lerp(colors.danger, Color.Black, DARKEN_LIP_FRACTION),
                minHeight = GameTokens.Sizes.secondaryButtonHeight,
            )
    }

@Composable
public fun CandyButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: CandyButtonVariant = CandyButtonVariant.PRIMARY,
    enabled: Boolean = true,
    isLoading: Boolean = false,
    leadingIcon: ImageVector? = if (variant == CandyButtonVariant.REWARD) Icons.Rounded.PlayArrow else null,
    contentDescription: String? = null,
) {
    val palette = resolveCandyColors(variant, ArrowFlowTheme.colors)
    val motion = ArrowFlowTheme.motion
    val pillShape = RoundedCornerShape(GameTokens.Radius.pill)
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val active = enabled && !isLoading
    val animatePress = isPressed && active && !motion.reducedMotion
    val faceColor = if (isPressed && active) lerp(palette.face, Color.Black, PRESSED_DARKEN_FRACTION) else palette.face
    val lipColor = lerp(palette.face, Color.Black, DARKEN_LIP_FRACTION)
    val scale = if (animatePress) GameTokens.Motion.PRESSED_SCALE else 1f
    val bottomPadding = if (animatePress) CandyPressedLipDp else CandyBottomLipDp

    Box(
        modifier =
            modifier
                .scale(scale)
                .defaultMinSize(minWidth = MinTouchTargetSize, minHeight = palette.minHeight)
                .alpha(if (enabled) 1f else DISABLED_ALPHA)
                .clip(pillShape)
                .background(color = lipColor, shape = pillShape)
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
        )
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
            CandyButtonLabelRow(text = text, tint = palette.text, leadingIcon = leadingIcon)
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
    leadingIcon: ImageVector?,
) {
    Row(
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leadingIcon != null) {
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
            style = MaterialTheme.typography.labelLarge,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
