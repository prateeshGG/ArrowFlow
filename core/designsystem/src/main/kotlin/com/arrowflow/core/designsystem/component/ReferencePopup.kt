package com.arrowflow.core.designsystem.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.gestures.detectTapGestures
import com.arrowflow.core.designsystem.theme.ArrowFlowTheme
import com.arrowflow.core.designsystem.theme.DisplayFontFamily
import com.arrowflow.core.designsystem.theme.GameTokens

/**
 * Colours and metrics measured pixel-for-pixel from the reference popups (paused / level-complete family).
 * Reference frame: 640 px wide = 360 dp, so 1 dp = 1.778 px.
 */
public object ReferencePopupSpec {
    public val Ink: Color = Color(0xFF7A5048)
    public val PopupBorder: Color = Color(0xFFD1BDB6)
    public val PopupBottomBand: Color = Color(0xFFEFE4DE)
    public val DropShadow: Color = Color(0xFFDCCEC6)
    public val Scrim: Color = Color(0xB3221E1A)
    public val Cream: Color = Color(0xFFFFFAF1)

    public val CornerRadius: Dp = 22.dp
    public const val WidthFraction: Float = 0.714f
    public val SidePadding: Dp = 28.7.dp
    public val ButtonFaceHeight: Dp = 48.4.dp
    public val ButtonShadowOffset: Dp = 4.5.dp
    public val ToggleDiameter: Dp = 53.4.dp
    public val ToggleShadowOffset: Dp = 4.dp
}

/** Face / inner-bottom band / outline colours of a reference button or toggle. */
public class ReferenceTone(
    public val face: Color,
    public val band: Color,
    public val outline: Color,
) {
    public companion object {
        public val Teal: ReferenceTone = ReferenceTone(Color(0xFF68AAA8), Color(0xFF418F9A), Color(0xFF387379))
        public val Coral: ReferenceTone = ReferenceTone(Color(0xFFF77F6E), Color(0xFFDB6262), Color(0xFFB34C46))
        public val Periwinkle: ReferenceTone = ReferenceTone(Color(0xFF8EA1BD), Color(0xFF74849F), Color(0xFF5F7189))
        public val ToggleOn: ReferenceTone = ReferenceTone(Color(0xFF66A8A6), Color(0xFF3F8D94), Color(0xFF2C6869))
        public val ToggleOff: ReferenceTone = ReferenceTone(Color(0xFFC8C4C0), Color(0xFFB4AFAB), Color(0xFFA49C98))
    }
}

/** Dialog with the reference popup anatomy: cream card, soft bottom band, 71.4% screen width, dark brown scrim. */
@Composable
public fun ReferenceDialog(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = ArrowFlowTheme.colors
    val motion = ArrowFlowTheme.motion
    val enterScale = remember { Animatable(if (motion.reducedMotion) 1f else 0.88f) }
    val enterAlpha = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        enterAlpha.animateTo(1f, tween(motion.scaledDuration(GameTokens.Motion.POPUP_OUT_MS)))
    }
    LaunchedEffect(Unit) {
        if (!motion.reducedMotion) {
            enterScale.animateTo(
                GameTokens.Motion.POPUP_OVERSHOOT,
                tween(motion.scaledDuration(160), easing = FastOutSlowInEasing),
            )
            enterScale.animateTo(1f, tween(motion.scaledDuration(80), easing = FastOutSlowInEasing))
        }
    }

    val shape = RoundedCornerShape(ReferencePopupSpec.CornerRadius)
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = enterAlpha.value }
                        .background(ReferencePopupSpec.Scrim)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onDismiss,
                        ),
            )
            Column(
                modifier =
                    Modifier
                        .offset(y = (-5.8).dp)
                        .fillMaxWidth(ReferencePopupSpec.WidthFraction)
                        .graphicsLayer {
                            scaleX = enterScale.value
                            scaleY = enterScale.value
                            alpha = enterAlpha.value
                        }.pointerInput(Unit) { detectTapGestures {} }
                        .clip(shape)
                        .background(colors.surface, shape)
                        .drawBehind {
                            val band = 4.dp.toPx()
                            drawRect(
                                color = ReferencePopupSpec.PopupBottomBand,
                                topLeft = Offset(0f, size.height - band),
                                size = Size(size.width, band),
                            )
                        }.border(2.4.dp, ReferencePopupSpec.PopupBorder, shape)
                        .padding(horizontal = ReferencePopupSpec.SidePadding),
                horizontalAlignment = Alignment.CenterHorizontally,
                content = content,
            )
        }
    }
}

@Composable
public fun ReferenceTitle(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        style =
            TextStyle(
                fontFamily = DisplayFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 32.sp,
                color = ReferencePopupSpec.Ink,
                textAlign = TextAlign.Center,
            ),
        modifier = modifier,
    )
}

/** Pill button: coloured face, thin outline, darker inner bottom band, flat beige drop shadow, cream outlined caption. */
@Composable
public fun ReferenceButton(
    text: String,
    onClick: () -> Unit,
    tone: ReferenceTone,
    modifier: Modifier = Modifier,
    icon: (DrawScope.(outline: Color) -> Unit)? = null,
) {
    val pill = RoundedCornerShape(percent = 50)
    val faceHeight = ReferencePopupSpec.ButtonFaceHeight
    val shadow = ReferencePopupSpec.ButtonShadowOffset
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .height(faceHeight + shadow)
                .clickable(role = Role.Button, onClick = onClick),
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(faceHeight)
                    .offset(y = shadow)
                    .background(ReferencePopupSpec.DropShadow, pill),
        )
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(faceHeight)
                    .clip(pill)
                    .background(tone.face, pill)
                    .drawBehind {
                        val band = 2.8.dp.toPx()
                        drawRect(
                            color = tone.band,
                            topLeft = Offset(0f, size.height - band),
                            size = Size(size.width, band),
                        )
                    }.border(1.4.dp, tone.outline, pill),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (icon != null) {
                    Canvas(modifier = Modifier.size(27.dp)) { icon(tone.outline) }
                }
                OutlinedCaption(text = text, outline = tone.outline)
            }
        }
    }
}

@Composable
private fun OutlinedCaption(
    text: String,
    outline: Color,
) {
    val base =
        TextStyle(
            fontFamily = DisplayFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 20.sp,
        )
    Box {
        Text(
            text = text,
            style =
                base.copy(
                    color = outline,
                    drawStyle = Stroke(width = 8f, join = StrokeJoin.Round),
                ),
        )
        Text(text = text, style = base.copy(color = ReferencePopupSpec.Cream))
    }
}

/** Round setting toggle with a caption underneath; [icon] draws the cream glyph. */
@Composable
public fun ReferenceToggle(
    label: String,
    enabled: Boolean,
    stateOn: String,
    stateOff: String,
    onClick: () -> Unit,
    icon: DrawScope.(enabled: Boolean, outline: Color) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tone = if (enabled) ReferenceTone.ToggleOn else ReferenceTone.ToggleOff
    val d = ReferencePopupSpec.ToggleDiameter
    val shadow = ReferencePopupSpec.ToggleShadowOffset
    Column(
        modifier =
            modifier
                .clickable(role = Role.Switch, onClick = onClick)
                .semantics {
                    contentDescription = label
                    stateDescription = if (enabled) stateOn else stateOff
                },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(modifier = Modifier.size(d, d + shadow)) {
            Box(
                modifier =
                    Modifier
                        .size(d)
                        .offset(y = shadow)
                        .background(ReferencePopupSpec.DropShadow, CircleShape),
            )
            Box(
                modifier =
                    Modifier
                        .size(d)
                        .clip(CircleShape)
                        .background(tone.face, CircleShape)
                        .drawBehind {
                            val band = 2.8.dp.toPx()
                            drawRect(
                                color = tone.band,
                                topLeft = Offset(0f, size.height - band),
                                size = Size(size.width, band),
                            )
                        }.border(1.6.dp, tone.outline, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(modifier = Modifier.size(38.dp)) { icon(enabled, tone.outline) }
            }
        }
        Text(
            text = label,
            style =
                TextStyle(
                    fontFamily = DisplayFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 16.sp,
                    color = ReferencePopupSpec.Ink,
                ),
            modifier = Modifier.padding(top = 0.dp).testTag("toggle_$label"),
        )
    }
}

// ---------------------------------------------------------------- glyphs (cream fill, tone-coloured outline)

private fun DrawScope.glyph(
    path: Path,
    outline: Color,
    fill: Color = ReferencePopupSpec.Cream,
) {
    drawPath(path, outline, style = Stroke(width = size.minDimension * 0.09f, join = StrokeJoin.Round, cap = StrokeCap.Round))
    drawPath(path, fill)
}

public fun DrawScope.drawPlayGlyph(outline: Color) {
    val s = size.minDimension
    val p =
        Path().apply {
            moveTo(s * 0.26f, s * 0.14f)
            lineTo(s * 0.86f, s * 0.50f)
            lineTo(s * 0.26f, s * 0.86f)
            close()
        }
    glyph(p, outline)
}

public fun DrawScope.drawRestartGlyph(outline: Color) {
    val s = size.minDimension
    val stroke = s * 0.20f
    val c = Offset(s * 0.5f, s * 0.54f)
    val r = s * 0.31f
    val arc = Path().apply {
        arcTo(
            androidx.compose.ui.geometry.Rect(c.x - r, c.y - r, c.x + r, c.y + r),
            startAngleDegrees = 40f,
            sweepAngleDegrees = 270f,
            forceMoveTo = true,
        )
    }
    drawPath(arc, outline, style = Stroke(width = stroke + s * 0.10f, cap = StrokeCap.Round))
    drawPath(arc, ReferencePopupSpec.Cream, style = Stroke(width = stroke, cap = StrokeCap.Round))
    // Arrow head at the arc end (310 deg), pointing along the clockwise tangent.
    val th = Math.toRadians(310.0)
    val ex = c.x + r * kotlin.math.cos(th).toFloat()
    val ey = c.y + r * kotlin.math.sin(th).toFloat()
    val tx = -kotlin.math.sin(th).toFloat()
    val ty = kotlin.math.cos(th).toFloat()
    val nx = kotlin.math.cos(th).toFloat()
    val ny = kotlin.math.sin(th).toFloat()
    val head = Path().apply {
        moveTo(ex + tx * s * 0.30f, ey + ty * s * 0.30f)
        lineTo(ex - tx * s * 0.02f + nx * s * 0.22f, ey - ty * s * 0.02f + ny * s * 0.22f)
        lineTo(ex - tx * s * 0.02f - nx * s * 0.22f, ey - ty * s * 0.02f - ny * s * 0.22f)
        close()
    }
    glyph(head, outline)
}

public fun DrawScope.drawHomeGlyph(outline: Color) {
    val s = size.minDimension
    val p =
        Path().apply {
            moveTo(s * 0.50f, s * 0.10f)
            lineTo(s * 0.94f, s * 0.50f)
            lineTo(s * 0.80f, s * 0.50f)
            lineTo(s * 0.80f, s * 0.88f)
            lineTo(s * 0.20f, s * 0.88f)
            lineTo(s * 0.20f, s * 0.50f)
            lineTo(s * 0.06f, s * 0.50f)
            close()
        }
    glyph(p, outline)
    drawRoundRect(outline, Offset(s * 0.42f, s * 0.62f), Size(s * 0.16f, s * 0.26f), androidx.compose.ui.geometry.CornerRadius(s * 0.04f))
}

public fun DrawScope.drawSoundGlyph(
    enabled: Boolean,
    outline: Color,
) {
    val s = size.minDimension
    val ink = if (enabled) ReferencePopupSpec.Cream else Color(0xFF9E9794)
    val body =
        Path().apply {
            moveTo(s * 0.14f, s * 0.38f)
            lineTo(s * 0.32f, s * 0.38f)
            lineTo(s * 0.52f, s * 0.20f)
            lineTo(s * 0.52f, s * 0.80f)
            lineTo(s * 0.32f, s * 0.62f)
            lineTo(s * 0.14f, s * 0.62f)
            close()
        }
    glyph(body, outline, ink)
    for ((i, r) in listOf(0.14f, 0.26f).withIndex()) {
        val wave = Path().apply {
            arcTo(
                androidx.compose.ui.geometry.Rect(s * (0.50f - r), s * (0.50f - r * 1.5f), s * (0.50f + r + 0.04f * i), s * (0.50f + r * 1.5f)),
                startAngleDegrees = -48f,
                sweepAngleDegrees = 96f,
                forceMoveTo = true,
            )
        }
        drawPath(wave, outline, style = Stroke(width = s * 0.13f, cap = StrokeCap.Round))
        drawPath(wave, ink, style = Stroke(width = s * 0.07f, cap = StrokeCap.Round))
    }
}

public fun DrawScope.drawMusicGlyph(
    enabled: Boolean,
    outline: Color,
) {
    val s = size.minDimension
    val ink = if (enabled) ReferencePopupSpec.Cream else Color(0xFFA8A19D)
    val stem = Path().apply {
        moveTo(s * 0.36f, s * 0.20f)
        lineTo(s * 0.80f, s * 0.10f)
        lineTo(s * 0.80f, s * 0.66f)
        lineTo(s * 0.70f, s * 0.66f)
        lineTo(s * 0.70f, s * 0.27f)
        lineTo(s * 0.46f, s * 0.33f)
        lineTo(s * 0.46f, s * 0.76f)
        lineTo(s * 0.36f, s * 0.76f)
        close()
    }
    glyph(stem, outline, ink)
    drawCircle(outline, s * 0.17f, Offset(s * 0.30f, s * 0.76f))
    drawCircle(ink, s * 0.12f, Offset(s * 0.30f, s * 0.76f))
    drawCircle(outline, s * 0.17f, Offset(s * 0.64f, s * 0.68f))
    drawCircle(ink, s * 0.12f, Offset(s * 0.64f, s * 0.68f))
    if (!enabled) {
        drawLine(outline, Offset(s * 0.14f, s * 0.16f), Offset(s * 0.88f, s * 0.86f), strokeWidth = s * 0.10f, cap = StrokeCap.Round)
    }
}

public fun DrawScope.drawHapticsGlyph(
    enabled: Boolean,
    outline: Color,
) {
    val s = size.minDimension
    val ink = if (enabled) ReferencePopupSpec.Cream else Color(0xFFA8A19D)
    val phone = androidx.compose.ui.geometry.RoundRect(s * 0.33f, s * 0.08f, s * 0.67f, s * 0.92f, androidx.compose.ui.geometry.CornerRadius(s * 0.08f))
    val path = Path().apply { addRoundRect(phone) }
    glyph(path, outline, ink)
    drawRoundRect(outline, Offset(s * 0.38f, s * 0.20f), Size(s * 0.24f, s * 0.46f), androidx.compose.ui.geometry.CornerRadius(s * 0.03f), style = Stroke(width = s * 0.05f))
    for (side in listOf(-1f, 1f)) {
        for (k in listOf(0.14f, 0.24f)) {
            val x = s * 0.50f + side * (s * 0.18f + s * k)
            val wave = Path().apply {
                moveTo(x, s * 0.36f)
                quadraticBezierTo(x + side * s * 0.05f, s * 0.50f, x, s * 0.64f)
            }
            drawPath(wave, outline, style = Stroke(width = s * 0.10f, cap = StrokeCap.Round))
            drawPath(wave, ink, style = Stroke(width = s * 0.05f, cap = StrokeCap.Round))
        }
    }
}
