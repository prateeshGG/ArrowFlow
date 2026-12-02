package com.arrowflow.feature.game

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.arrowflow.core.designsystem.component.ArrowBoard
import com.arrowflow.core.designsystem.component.ArrowBoardUiModel
import com.arrowflow.core.designsystem.component.ArrowVisualState
import com.arrowflow.core.designsystem.component.GameChip
import com.arrowflow.core.designsystem.theme.ArrowFlowTheme
import com.arrowflow.core.designsystem.theme.ColorblindMode
import com.arrowflow.core.designsystem.theme.GameTokens
import kotlin.math.roundToInt

private const val MIN_ZOOM_SCALE = 1f
private const val MAX_ZOOM_SCALE = 3.5f
private const val ZOOM_THRESHOLD_SIZE = 6
private const val RESET_SCALE_THRESHOLD = 1.01f
private const val PAN_CLAMP_PX = 400f
private const val MINIMAP_THRESHOLD_SIZE = 16
private const val BUMP_SHAKE_OFFSET_PX = 14f

/**
 * Renderer abstraction allowing Compose Canvas default with SurfaceView/TextureView fallback (§4.1).
 */
public interface BoardRenderer {
    @Composable
    public fun Render(
        board: ArrowBoardUiModel,
        colorblindMode: ColorblindMode,
        escapingProgress: Map<Int, Float>,
        bumpedArrowId: Int?,
        onArrowTap: (Int) -> Unit,
        modifier: Modifier,
    )
}

public class ComposeCanvasBoardRenderer : BoardRenderer {
    @Composable
    override fun Render(
        board: ArrowBoardUiModel,
        colorblindMode: ColorblindMode,
        escapingProgress: Map<Int, Float>,
        bumpedArrowId: Int?,
        onArrowTap: (Int) -> Unit,
        modifier: Modifier,
    ) {
        val motion = ArrowFlowTheme.motion
        var scale by remember(board.width, board.height) { mutableFloatStateOf(1f) }
        var pan by remember(board.width, board.height) { mutableStateOf(Offset.Zero) }
        val shakeOffset = remember { Animatable(0f) }

        LaunchedEffect(bumpedArrowId, motion.reducedMotion) {
            if (bumpedArrowId != null && !motion.reducedMotion) {
                shakeOffset.snapTo(BUMP_SHAKE_OFFSET_PX)
                shakeOffset.animateTo(-BUMP_SHAKE_OFFSET_PX, tween(45))
                shakeOffset.animateTo(BUMP_SHAKE_OFFSET_PX * 0.6f, tween(45))
                shakeOffset.animateTo(0f, tween(60))
            } else {
                shakeOffset.snapTo(0f)
            }
        }

        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            val zoomModifier =
                boardZoomModifier(
                    boardWidth = board.width,
                    boardHeight = board.height,
                    currentScale = { scale },
                    currentPan = { pan },
                    onTransform = { nextScale, nextPan ->
                        scale = nextScale
                        pan = nextPan
                    },
                )

            val remaining = board.arrows.count { it.state != ArrowVisualState.REMOVED }
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .then(zoomModifier)
                        .offset { IntOffset(shakeOffset.value.roundToInt(), 0) },
                contentAlignment = Alignment.Center,
            ) {
                ArrowBoard(
                    board = board,
                    onArrowTap = onArrowTap,
                    colorblindMode = colorblindMode,
                    escapingProgress = escapingProgress,
                    boardContentDescription = stringResource(R.string.game_board_desc, remaining),
                    modifier =
                        Modifier.graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = pan.x
                            translationY = pan.y
                        },
                )
            }

            if (scale > 1.05f) {
                GameChip(
                    label = stringResource(R.string.game_fit_board),
                    selected = true,
                    onClick = {
                        scale = 1f
                        pan = Offset.Zero
                    },
                    modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
                )
            }

            if (board.width > MINIMAP_THRESHOLD_SIZE || board.height > MINIMAP_THRESHOLD_SIZE) {
                BoardMinimap(
                    board = board,
                    modifier =
                        Modifier
                            .align(Alignment.BottomEnd)
                            .padding(10.dp)
                            .size(64.dp),
                )
            }
        }
    }
}

@Composable
private fun BoardMinimap(
    board: ArrowBoardUiModel,
    modifier: Modifier = Modifier,
) {
    val colors = ArrowFlowTheme.colors
    val palette = ArrowFlowTheme.palette
    val shape = RoundedCornerShape(GameTokens.Radius.sm)
    Box(
        modifier =
            modifier
                .clip(shape)
                .background(colors.surface.copy(alpha = 0.88f), shape)
                .border(BorderStroke(1.dp, colors.boardBorder), shape)
                .padding(4.dp),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cellW = size.width / board.width.coerceAtLeast(1)
            val cellH = size.height / board.height.coerceAtLeast(1)
            board.arrows
                .filter { it.state != ArrowVisualState.REMOVED }
                .forEach { arrow ->
                    val token = palette.arrowTokens[Math.floorMod(arrow.colorIndex, palette.arrowTokens.size)]
                    arrow.cells.forEach { cell ->
                        drawRect(
                            color = token.fill,
                            topLeft = Offset(cell.x * cellW, cell.y * cellH),
                            size = Size(cellW * 0.85f, cellH * 0.85f),
                        )
                    }
                }
        }
    }
}

@Composable
internal fun WinConfettiOverlay(
    visible: Boolean,
    reducedMotion: Boolean,
    modifier: Modifier = Modifier,
) {
    if (!visible || reducedMotion) return
    val palette = ArrowFlowTheme.palette
    val progress = remember { Animatable(0f) }

    LaunchedEffect(visible) {
        progress.snapTo(0f)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
        )
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        val t = progress.value
        val count = 42
        for (i in 0 until count) {
            val token = palette.arrowTokens[i % palette.arrowTokens.size]
            val xFrac = ((i * 37 + 11) % 94 + 3) / 100f
            val drift = kotlin.math.sin((t * 6f + i).toDouble()).toFloat() * 18f
            val yStart = -24f - (i % 5) * 18f
            val yEnd = size.height * (0.28f + ((i * 19) % 62) / 100f)
            val cx = (size.width * xFrac + drift).coerceIn(0f, size.width)
            val cy = yStart + (yEnd - yStart) * t
            val alpha = (1f - t * 0.85f).coerceIn(0f, 1f)
            val color = token.fill.copy(alpha = alpha)
            if (i % 3 == 0) {
                drawCircle(color = color, radius = 6.5f, center = Offset(cx, cy))
            } else {
                drawRect(
                    color = color,
                    topLeft = Offset(cx - 5f, cy - 3f),
                    size = Size(if (i % 2 == 0) 12f else 8f, if (i % 2 == 0) 6f else 11f),
                )
            }
        }
    }
}

private fun boardZoomModifier(
    boardWidth: Int,
    boardHeight: Int,
    currentScale: () -> Float,
    currentPan: () -> Offset,
    onTransform: (Float, Offset) -> Unit,
): Modifier {
    if (boardWidth <= ZOOM_THRESHOLD_SIZE && boardHeight <= ZOOM_THRESHOLD_SIZE) {
        return Modifier
    }
    return Modifier
        .pointerInput(boardWidth, boardHeight) {
            detectTransformGestures { _, panDelta, zoomDelta, _ ->
                val nextScale = (currentScale() * zoomDelta).coerceIn(MIN_ZOOM_SCALE, MAX_ZOOM_SCALE)
                val nextPan =
                    if (nextScale <= RESET_SCALE_THRESHOLD) {
                        Offset.Zero
                    } else {
                        val pan = currentPan()
                        Offset(
                            x = (pan.x + panDelta.x).coerceIn(-PAN_CLAMP_PX, PAN_CLAMP_PX),
                            y = (pan.y + panDelta.y).coerceIn(-PAN_CLAMP_PX, PAN_CLAMP_PX),
                        )
                    }
                onTransform(nextScale, nextPan)
            }
        }.pointerInput(boardWidth, boardHeight) {
            detectTapGestures(
                onDoubleTap = { onTransform(MIN_ZOOM_SCALE, Offset.Zero) },
            )
        }
}
