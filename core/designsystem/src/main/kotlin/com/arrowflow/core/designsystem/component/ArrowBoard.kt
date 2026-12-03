package com.arrowflow.core.designsystem.component

import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.arrowflow.core.designsystem.theme.ArrowFlowPalette
import com.arrowflow.core.designsystem.theme.ArrowFlowTheme
import com.arrowflow.core.designsystem.theme.ArrowLinePattern
import com.arrowflow.core.designsystem.theme.ArrowTailMark
import com.arrowflow.core.designsystem.theme.ArrowVisualToken
import com.arrowflow.core.designsystem.theme.ColorblindMode
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.min

public enum class ArrowBoardDirection {
    UP,
    DOWN,
    LEFT,
    RIGHT,
}

public enum class ArrowVisualState {
    IDLE,
    PRESSED,
    ESCAPING,
    BLOCKED,
    HINT,
    REMOVED,
}

@Immutable
public data class ArrowRenderCell(
    public val x: Int,
    public val y: Int,
)

@Immutable
public data class ArrowRenderModel(
    public val id: Int,
    public val cells: List<ArrowRenderCell>,
    public val headDir: ArrowBoardDirection,
    public val colorIndex: Int,
    public val state: ArrowVisualState = ArrowVisualState.IDLE,
)

@Immutable
public data class ArrowBoardUiModel(
    public val width: Int,
    public val height: Int,
    public val arrows: List<ArrowRenderModel>,
)

private const val NORMAL_BODY_STROKE_RATIO = 0.44f
private const val DENSE_BODY_STROKE_RATIO = 0.50f
private const val DENSE_CELL_THRESHOLD_DP = 28f
private const val BEND_CORNER_MAX_RATIO = 0.48f
private const val HEAD_WIDTH_RATIO = 0.70f
private const val HEAD_LENGTH_RATIO = 0.55f
private const val GRID_DOT_RADIUS_RATIO = 0.055f
private const val TAIL_MARK_RADIUS_RATIO = 0.13f
private const val TAIL_RING_STROKE_PX = 2.5f
private const val PRESSED_BRIGHTNESS_BOOST = 0.16f
private const val SHADOW_OFFSET_DP = 2f
private const val OUTLINE_EXTRA_DP = 3f
private const val HINT_STROKE_ADD_DP = 5f
private const val HIGHLIGHT_STROKE_RATIO = 0.30f
private const val HIGHLIGHT_SHIFT_RATIO = 0.10f
private const val BODY_END_HEAD_BACKSET = 0.35f
private const val CELL_CENTER_OFFSET = 0.5f
private const val HEAD_TIP_ADVANCE_RATIO = 0.36f
private const val HEAD_TIP_LENGTH_FACTOR = 0.55f
private const val HEAD_ROUND_STROKE_RATIO = 0.15f
private const val STRAIGHT_MIN_RADIUS_PX = 0.5f
private const val GHOST_FRAME_COUNT = 3
private const val GHOST_STEP_CELLS = 0.75f
private const val GHOST_BASE_ALPHA = 0.42f
private const val GHOST_ALPHA_STEP = 0.13f
private const val GHOST_MIN_ALPHA = 0.08f
private const val COLLINEAR_DOT_LIMIT = 0.999f
private const val SPARK_ORIGIN_OFFSET = 0.36f
private const val SPARK_SPREAD = 0.7f
private const val SPARK_INNER_DIST = 0.08f
private const val SPARK_OUTER_DIST = 0.28f
private const val SPARK_STROKE_PX = 3f

internal data class ArrowGeometrySpec(
    val bodyStrokeRatio: Float,
    val headWidthRatio: Float,
    val headLengthRatio: Float,
    val headRoundStrokeRatio: Float,
) {
    val effectiveHeadWidthRatio: Float
        get() = headWidthRatio + headRoundStrokeRatio * bodyStrokeRatio

    val minAdjacentHeadHeadGapRatio: Float
        get() = 1.0f - effectiveHeadWidthRatio

    val minAdjacentBodyBodyGapRatio: Float
        get() = 1.0f - bodyStrokeRatio

    val minAdjacentHeadBodyGapRatio: Float
        get() = 1.0f - (effectiveHeadWidthRatio / 2f + bodyStrokeRatio / 2f)

    val maxHeadTipAdvanceRatio: Float
        get() = min(HEAD_TIP_ADVANCE_RATIO, headLengthRatio * HEAD_TIP_LENGTH_FACTOR)
}

internal fun resolveArrowGeometrySpec(denseMode: Boolean): ArrowGeometrySpec =
    if (denseMode) {
        ArrowGeometrySpec(
            bodyStrokeRatio = DENSE_BODY_STROKE_RATIO,
            headWidthRatio = HEAD_WIDTH_RATIO,
            headLengthRatio = HEAD_LENGTH_RATIO,
            headRoundStrokeRatio = HEAD_ROUND_STROKE_RATIO,
        )
    } else {
        ArrowGeometrySpec(
            bodyStrokeRatio = NORMAL_BODY_STROKE_RATIO,
            headWidthRatio = HEAD_WIDTH_RATIO,
            headLengthRatio = HEAD_LENGTH_RATIO,
            headRoundStrokeRatio = HEAD_ROUND_STROKE_RATIO,
        )
    }

private data class ArrowRenderMetrics(
    val cellSize: Float,
    val origin: Offset,
    val canvasWidth: Float,
    val canvasHeight: Float,
    val denseMode: Boolean,
    val shadowOffsetPx: Float,
    val outlineExtraPx: Float,
    val hintAddPx: Float,
    val showColorblindCues: Boolean,
    val debugOverlay: Boolean,
)

/**
 * Grid puzzle [ArrowBoard] Canvas renderer.
 * Draws strictly from engine-supplied [ArrowBoardUiModel] cell paths with darker outlines,
 * soft shadows, slide-out ghost trails, bump sparks, and colorblind line+tail cues.
 */
@Composable
public fun ArrowBoard(
    board: ArrowBoardUiModel,
    onArrowTap: (Int) -> Unit,
    modifier: Modifier = Modifier,
    colorblindMode: ColorblindMode = ArrowFlowTheme.palette.colorblindMode,
    escapingProgress: Map<Int, Float> = emptyMap(),
    debugOverlay: Boolean = false,
    boardContentDescription: String? = null,
    /** Draws a dotted escape guide from this arrow's head to the board edge (tutorial). */
    guideArrowId: Int? = null,
    /** Optional pointer icon (for example a hand) drawn over the guided arrow's head. */
    guidePointer: Painter? = null,
) {
    val palette = ArrowFlowTheme.palette
    val motion = ArrowFlowTheme.motion
    val boardShape = ArrowFlowTheme.shapes.boardPanel
    val density = LocalDensity.current
    val hasHint = board.arrows.any { it.state == ArrowVisualState.HINT }
    val hintPulse =
        if (hasHint && !motion.reducedMotion) {
            val transition = rememberInfiniteTransition(label = "hintPulse")
            transition.animateFloat(
                initialValue = 0.75f,
                targetValue = 1.45f,
                animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
                label = "hintGlow",
            ).value
        } else {
            1f
        }
    val currentOnArrowTap by rememberUpdatedState(onArrowTap)
    val safeWidth = board.width.coerceAtLeast(1)
    val safeHeight = board.height.coerceAtLeast(1)

    Box(
        modifier =
            modifier
                .aspectRatio(safeWidth.toFloat() / safeHeight.toFloat())
                .clip(boardShape)
                .background(palette.boardPanel, boardShape)
                .border(BorderStroke(2.dp, palette.boardBorder), boardShape)
                .padding(12.dp)
                .semantics {
                    if (boardContentDescription != null) {
                        contentDescription = boardContentDescription
                    }
                },
    ) {
        Canvas(
            modifier =
                Modifier
                    .fillMaxSize()
                    .clipToBounds()
                    .pointerInput(board) {
                        detectTapGestures { offset ->
                            hitTestArrowId(
                                board,
                                safeWidth,
                                safeHeight,
                                size.width.toFloat(),
                                size.height.toFloat(),
                                offset,
                            )?.let { arrowId -> currentOnArrowTap(arrowId) }
                        }
                    },
        ) {
            val cellSize = min(size.width / safeWidth.toFloat(), size.height / safeHeight.toFloat())
            val cellSizeDp = with(density) { cellSize.toDp().value }
            val origin =
                Offset(
                    x = (size.width - cellSize * safeWidth) / 2f,
                    y = (size.height - cellSize * safeHeight) / 2f,
                )
            drawGridDots(safeWidth, safeHeight, cellSize, origin, palette.gridDot)
            if (debugOverlay) {
                drawDebugGridLines(safeWidth, safeHeight, cellSize, origin, palette.boardBorder)
            }
            val metrics =
                ArrowRenderMetrics(
                    cellSize = cellSize,
                    origin = origin,
                    canvasWidth = size.width,
                    canvasHeight = size.height,
                    denseMode = cellSizeDp < DENSE_CELL_THRESHOLD_DP,
                    shadowOffsetPx = with(density) { SHADOW_OFFSET_DP.dp.toPx() },
                    outlineExtraPx = with(density) { OUTLINE_EXTRA_DP.dp.toPx() },
                    hintAddPx = with(density) { HINT_STROKE_ADD_DP.dp.toPx() } * hintPulse,
                    showColorblindCues = colorblindMode == ColorblindMode.COLORBLIND,
                    debugOverlay = debugOverlay,
                )
            board.arrows
                .filter { it.state != ArrowVisualState.REMOVED && it.cells.isNotEmpty() }
                .forEach { arrow ->
                    val token = palette.arrowTokens[Math.floorMod(arrow.colorIndex, palette.arrowTokens.size)]
                    val progress = escapingProgress[arrow.id] ?: 0f
                    drawArrow(arrow, token, palette, metrics, progress)
                }
            guideArrowId?.let { id ->
                board.arrows.firstOrNull { it.id == id && it.state != ArrowVisualState.REMOVED }?.let { arrow ->
                    drawEscapeGuide(arrow, cellSize, origin, palette.boardBorder)
                    guidePointer?.let { painter ->
                        drawGuidePointer(painter, arrow, cellSize, origin, hintPulse, palette.boardBorder)
                    }
                }
            }
        }
    }
}

private fun hitTestArrowId(
    board: ArrowBoardUiModel,
    safeWidth: Int,
    safeHeight: Int,
    canvasWidth: Float,
    canvasHeight: Float,
    offset: Offset,
): Int? {
    val cellSize = min(canvasWidth / safeWidth.toFloat(), canvasHeight / safeHeight.toFloat())
    val originX = (canvasWidth - cellSize * safeWidth) / 2f
    val originY = (canvasHeight - cellSize * safeHeight) / 2f
    val gx = floor((offset.x - originX) / cellSize).toInt()
    val gy = floor((offset.y - originY) / cellSize).toInt()
    if (gx !in 0 until safeWidth || gy !in 0 until safeHeight) {
        return null
    }
    return board.arrows
        .firstOrNull { arrow ->
            arrow.state != ArrowVisualState.REMOVED &&
                arrow.cells.any { it.x == gx && it.y == gy }
        }?.id
}

private fun DrawScope.drawGridDots(
    width: Int,
    height: Int,
    cellSize: Float,
    origin: Offset,
    dotColor: Color,
) {
    val dotRadius = cellSize * GRID_DOT_RADIUS_RATIO
    for (y in 0 until height) {
        for (x in 0 until width) {
            drawCircle(
                color = dotColor,
                radius = dotRadius,
                center = cellCenter(x, y, cellSize, origin),
            )
        }
    }
}

private fun DrawScope.drawDebugGridLines(
    width: Int,
    height: Int,
    cellSize: Float,
    origin: Offset,
    lineColor: Color,
) {
    val debugLineColor = lineColor.copy(alpha = 0.45f)
    for (x in 0..width) {
        val px = origin.x + x * cellSize
        drawLine(debugLineColor, Offset(px, origin.y), Offset(px, origin.y + height * cellSize), strokeWidth = 1f)
    }
    for (y in 0..height) {
        val py = origin.y + y * cellSize
        drawLine(debugLineColor, Offset(origin.x, py), Offset(origin.x + width * cellSize, py), strokeWidth = 1f)
    }
}

private fun DrawScope.drawArrow(
    arrow: ArrowRenderModel,
    token: ArrowVisualToken,
    palette: ArrowFlowPalette,
    metrics: ArrowRenderMetrics,
    escapeProgress: Float,
) {
    val cellSize = metrics.cellSize
    val geometry = resolveArrowGeometrySpec(metrics.denseMode)
    val bodyStrokeWidth = cellSize * geometry.bodyStrokeRatio
    val headWidth = cellSize * geometry.headWidthRatio
    val headLength = cellSize * geometry.headLengthRatio
    val baseColor = resolveArrowBaseColor(arrow.state, token, palette)
    val baseCenters = arrow.cells.map { cellCenter(it.x, it.y, cellSize, metrics.origin) }
    val isEscaping = arrow.state == ArrowVisualState.ESCAPING && escapeProgress > 0f

    val centers: List<Offset>
    val effectiveHeadDir: ArrowBoardDirection
    if (isEscaping) {
        val totalTravelPx =
            computeEscapeTravelPx(
                baseCenters = baseCenters,
                headDir = arrow.headDir,
                canvasWidth = metrics.canvasWidth,
                canvasHeight = metrics.canvasHeight,
                cellSize = cellSize,
            )
        val slice =
            computeEscapingArrowSlice(
                baseCenters = baseCenters,
                headDir = arrow.headDir,
                totalTravelPx = totalTravelPx,
                progress = escapeProgress,
            )
        centers = slice.centers
        effectiveHeadDir = slice.headDir
        drawGhostTrail(
            baseCenters = baseCenters,
            headDir = arrow.headDir,
            totalTravelPx = totalTravelPx,
            escapeProgress = escapeProgress,
            isSingleCell = arrow.cells.size == 1,
            bodyStrokeWidth = bodyStrokeWidth,
            headWidth = headWidth,
            headLength = headLength,
            baseColor = baseColor,
            cellSize = cellSize,
        )
    } else {
        centers = baseCenters
        effectiveHeadDir = arrow.headDir
    }

    val bodyPath = buildRoundedCenterlinePath(centers, effectiveHeadDir, cellSize, headLength)
    val headPath = buildArrowHeadPath(centers.last(), effectiveHeadDir, cellSize, headWidth, headLength)

    drawArrowDecorations(arrow, token, palette, metrics, bodyPath, headPath, bodyStrokeWidth)
    drawArrowCore(bodyPath, headPath, baseColor, token.outline, bodyStrokeWidth, metrics.outlineExtraPx)
    drawArrowOverlays(arrow, token, palette, metrics, bodyPath, centers, effectiveHeadDir, bodyStrokeWidth)
}

@Suppress("LongParameterList")
private fun DrawScope.drawGhostTrail(
    baseCenters: List<Offset>,
    headDir: ArrowBoardDirection,
    totalTravelPx: Float,
    escapeProgress: Float,
    isSingleCell: Boolean,
    bodyStrokeWidth: Float,
    headWidth: Float,
    headLength: Float,
    baseColor: Color,
    cellSize: Float,
) {
    for (ghostIdx in 1..GHOST_FRAME_COUNT) {
        val trailLagPx = cellSize * GHOST_STEP_CELLS * ghostIdx
        val ghostSlice =
            computeEscapingGhostSlice(
                baseCenters = baseCenters,
                headDir = headDir,
                totalTravelPx = totalTravelPx,
                progress = escapeProgress,
                trailLagPx = trailLagPx,
            ) ?: continue
        val ghostCenters = ghostSlice.centers
        val ghostHeadDir = ghostSlice.headDir
        val alpha = (GHOST_BASE_ALPHA - ghostIdx * GHOST_ALPHA_STEP).coerceAtLeast(GHOST_MIN_ALPHA)
        val ghostColor = baseColor.copy(alpha = alpha)
        if (ghostCenters.size >= 2 || isSingleCell) {
            val ghostBody = buildRoundedCenterlinePath(ghostCenters, ghostHeadDir, cellSize, headLength)
            drawPath(
                path = ghostBody,
                color = ghostColor,
                style = Stroke(width = bodyStrokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }
        val ghostHead = buildArrowHeadPath(ghostCenters.last(), ghostHeadDir, cellSize, headWidth, headLength)
        drawPath(path = ghostHead, color = ghostColor)
    }
}

private fun DrawScope.drawArrowDecorations(
    arrow: ArrowRenderModel,
    token: ArrowVisualToken,
    palette: ArrowFlowPalette,
    metrics: ArrowRenderMetrics,
    bodyPath: Path,
    headPath: Path,
    bodyStrokeWidth: Float,
) {
    if (arrow.state == ArrowVisualState.HINT) {
        drawHintGlow(bodyPath, headPath, palette.hintGlow, bodyStrokeWidth, metrics.hintAddPx)
    }
    if (!metrics.denseMode) {
        drawDropShadow(bodyPath, headPath, token.shadow, bodyStrokeWidth, metrics.shadowOffsetPx)
    }
}

private fun DrawScope.drawArrowCore(
    bodyPath: Path,
    headPath: Path,
    fillColor: Color,
    outlineColor: Color,
    bodyStrokeWidth: Float,
    outlineExtraPx: Float,
) {
    drawPath(
        path = bodyPath,
        color = outlineColor,
        style = Stroke(width = bodyStrokeWidth + outlineExtraPx, cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
    drawPath(
        path = headPath,
        color = outlineColor,
        style = Stroke(width = bodyStrokeWidth * HEAD_ROUND_STROKE_RATIO + outlineExtraPx, join = StrokeJoin.Round),
    )
    drawPath(
        path = bodyPath,
        color = fillColor,
        style = Stroke(width = bodyStrokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
    drawPath(path = headPath, color = fillColor)
    drawPath(
        path = headPath,
        color = fillColor,
        style = Stroke(width = bodyStrokeWidth * HEAD_ROUND_STROKE_RATIO, join = StrokeJoin.Round),
    )
}

private fun DrawScope.drawArrowOverlays(
    arrow: ArrowRenderModel,
    token: ArrowVisualToken,
    palette: ArrowFlowPalette,
    metrics: ArrowRenderMetrics,
    bodyPath: Path,
    centers: List<Offset>,
    headDir: ArrowBoardDirection,
    bodyStrokeWidth: Float,
) {
    if (!metrics.denseMode) {
        val highlightShift = -bodyStrokeWidth * HIGHLIGHT_SHIFT_RATIO
        val highlightPath = Path().apply { addPath(bodyPath, Offset(highlightShift, highlightShift)) }
        drawPath(
            path = highlightPath,
            color = token.highlight,
            style =
                Stroke(
                    width = bodyStrokeWidth * HIGHLIGHT_STROKE_RATIO,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                ),
        )
    }
    if (metrics.showColorblindCues) {
        drawColorblindPatternLine(bodyPath, token.linePattern, token.onFill, bodyStrokeWidth)
        drawTailMark(token.tailMark, centers.first(), metrics.cellSize * TAIL_MARK_RADIUS_RATIO, token.onFill)
    }
    if (arrow.state == ArrowVisualState.BLOCKED) {
        drawBumpSparks(centers.last(), headDir, metrics.cellSize, palette.blockerFlash)
    }
    if (metrics.debugOverlay) {
        drawPath(path = bodyPath, color = Color.Magenta, style = Stroke(width = 1.5f))
    }
}

private fun DrawScope.drawColorblindPatternLine(
    bodyPath: Path,
    pattern: ArrowLinePattern,
    inkColor: Color,
    bodyStrokeWidth: Float,
) {
    val dashEffect =
        when (pattern) {
            ArrowLinePattern.SOLID -> null
            ArrowLinePattern.DASHED -> PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
            ArrowLinePattern.DOTTED -> PathEffect.dashPathEffect(floatArrayOf(3f, 8f), 0f)
            ArrowLinePattern.DASH_DOT -> PathEffect.dashPathEffect(floatArrayOf(14f, 6f, 3f, 6f), 0f)
            ArrowLinePattern.LONG_DASH -> PathEffect.dashPathEffect(floatArrayOf(22f, 10f), 0f)
            ArrowLinePattern.DOUBLE_DOT -> PathEffect.dashPathEffect(floatArrayOf(3f, 5f, 3f, 12f), 0f)
        }
    if (dashEffect != null) {
        drawPath(
            path = bodyPath,
            color = inkColor.copy(alpha = 0.78f),
            style =
                Stroke(
                    width = (bodyStrokeWidth * 0.22f).coerceAtLeast(2f),
                    cap = StrokeCap.Round,
                    pathEffect = dashEffect,
                ),
        )
    }
}

private fun DrawScope.drawBumpSparks(
    headCenter: Offset,
    headDir: ArrowBoardDirection,
    cellSize: Float,
    sparkColor: Color,
) {
    val fwd = directionUnit(headDir)
    val perp = Offset(-fwd.y, fwd.x)
    val origin =
        Offset(
            x = headCenter.x + fwd.x * cellSize * SPARK_ORIGIN_OFFSET,
            y = headCenter.y + fwd.y * cellSize * SPARK_ORIGIN_OFFSET,
        )
    val rayDirs =
        listOf(
            Offset(fwd.x + perp.x * SPARK_SPREAD, fwd.y + perp.y * SPARK_SPREAD),
            fwd,
            Offset(fwd.x - perp.x * SPARK_SPREAD, fwd.y - perp.y * SPARK_SPREAD),
        )
    rayDirs.forEach { d ->
        drawLine(
            color = sparkColor,
            start = Offset(origin.x + d.x * cellSize * SPARK_INNER_DIST, origin.y + d.y * cellSize * SPARK_INNER_DIST),
            end = Offset(origin.x + d.x * cellSize * SPARK_OUTER_DIST, origin.y + d.y * cellSize * SPARK_OUTER_DIST),
            strokeWidth = SPARK_STROKE_PX,
            cap = StrokeCap.Round,
        )
    }
}

private fun resolveArrowBaseColor(
    state: ArrowVisualState,
    token: ArrowVisualToken,
    palette: ArrowFlowPalette,
): Color =
    when (state) {
        ArrowVisualState.PRESSED -> lerp(token.fill, Color.White, PRESSED_BRIGHTNESS_BOOST)
        ArrowVisualState.BLOCKED -> palette.blockerFlash
        else -> token.fill
    }

private fun DrawScope.drawHintGlow(
    bodyPath: Path,
    headPath: Path,
    glowColor: Color,
    bodyStrokeWidth: Float,
    hintAddPx: Float,
) {
    drawPath(
        path = bodyPath,
        color = glowColor.copy(alpha = 0.75f),
        style = Stroke(width = bodyStrokeWidth + hintAddPx * 1.5f, cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
    drawPath(
        path = headPath,
        color = glowColor.copy(alpha = 0.75f),
        style = Stroke(width = hintAddPx * 1.5f, join = StrokeJoin.Round),
    )
}

private fun DrawScope.drawDropShadow(
    bodyPath: Path,
    headPath: Path,
    shadowColor: Color,
    bodyStrokeWidth: Float,
    shadowOffsetPx: Float,
) {
    val shadowBody = Path().apply { addPath(bodyPath, Offset(0f, shadowOffsetPx)) }
    val shadowHead = Path().apply { addPath(headPath, Offset(0f, shadowOffsetPx)) }
    drawPath(
        path = shadowBody,
        color = shadowColor,
        style = Stroke(width = bodyStrokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
    drawPath(path = shadowHead, color = shadowColor)
}

private fun cellCenter(
    x: Int,
    y: Int,
    cellSize: Float,
    origin: Offset,
): Offset = Offset(origin.x + (x + CELL_CENTER_OFFSET) * cellSize, origin.y + (y + CELL_CENTER_OFFSET) * cellSize)

private fun buildRoundedCenterlinePath(
    centers: List<Offset>,
    headDir: ArrowBoardDirection,
    cellSize: Float,
    headLength: Float,
): Path {
    val path = Path()
    if (centers.isEmpty()) {
        return path
    }
    val backset = headLength * BODY_END_HEAD_BACKSET
    val points =
        if (centers.size == 1) {
            val headTipOffset = directionUnit(headDir)
            val headCenter = centers.first()
            val bodyEnd =
                Offset(
                    x = headCenter.x - headTipOffset.x * backset,
                    y = headCenter.y - headTipOffset.y * backset,
                )
            listOf(headCenter, bodyEnd)
        } else {
            trimPolylineEnd(centers, backset)
        }
    if (points.size < 2) {
        return path
    }

    path.moveTo(points.first().x, points.first().y)
    if (points.size == 2) {
        path.lineTo(points.last().x, points.last().y)
        return path
    }

    val maxBendRadius = cellSize * BEND_CORNER_MAX_RATIO
    for (i in 1 until points.lastIndex) {
        val prev = points[i - 1]
        val curr = points[i]
        val next = points[i + 1]
        val dIn = Offset(curr.x - prev.x, curr.y - prev.y)
        val dOut = Offset(next.x - curr.x, next.y - curr.y)
        val lenIn = hypot(dIn.x, dIn.y)
        val lenOut = hypot(dOut.x, dOut.y)
        val radius = min(maxBendRadius, min(lenIn, lenOut) * BEND_CORNER_MAX_RATIO)
        if (radius <= STRAIGHT_MIN_RADIUS_PX || lenIn <= STRAIGHT_MIN_RADIUS_PX || lenOut <= STRAIGHT_MIN_RADIUS_PX) {
            path.lineTo(curr.x, curr.y)
        } else {
            val uIn = Offset(dIn.x / lenIn, dIn.y / lenIn)
            val uOut = Offset(dOut.x / lenOut, dOut.y / lenOut)
            val dot = uIn.x * uOut.x + uIn.y * uOut.y
            if (dot > COLLINEAR_DOT_LIMIT) {
                path.lineTo(curr.x, curr.y)
            } else {
                val entry = Offset(curr.x - uIn.x * radius, curr.y - uIn.y * radius)
                val exit = Offset(curr.x + uOut.x * radius, curr.y + uOut.y * radius)
                path.lineTo(entry.x, entry.y)
                path.quadraticTo(curr.x, curr.y, exit.x, exit.y)
            }
        }
    }
    path.lineTo(points.last().x, points.last().y)
    return path
}

private fun buildArrowHeadPath(
    headCellCenter: Offset,
    dir: ArrowBoardDirection,
    cellSize: Float,
    headWidth: Float,
    headLength: Float,
): Path {
    val forward = directionUnit(dir)
    val perp = Offset(-forward.y, forward.x)
    val tipAdvance = min(cellSize * HEAD_TIP_ADVANCE_RATIO, headLength * HEAD_TIP_LENGTH_FACTOR)
    val tip = Offset(headCellCenter.x + forward.x * tipAdvance, headCellCenter.y + forward.y * tipAdvance)
    val baseCenter = Offset(tip.x - forward.x * headLength, tip.y - forward.y * headLength)
    val halfWidth = headWidth / 2f
    val leftBase = Offset(baseCenter.x + perp.x * halfWidth, baseCenter.y + perp.y * halfWidth)
    val rightBase = Offset(baseCenter.x - perp.x * halfWidth, baseCenter.y - perp.y * halfWidth)

    return Path().apply {
        moveTo(tip.x, tip.y)
        lineTo(leftBase.x, leftBase.y)
        lineTo(rightBase.x, rightBase.y)
        close()
    }
}

private fun directionUnit(dir: ArrowBoardDirection): Offset =
    when (dir) {
        ArrowBoardDirection.UP -> Offset(0f, -1f)
        ArrowBoardDirection.DOWN -> Offset(0f, 1f)
        ArrowBoardDirection.LEFT -> Offset(-1f, 0f)
        ArrowBoardDirection.RIGHT -> Offset(1f, 0f)
    }

public fun DrawScope.drawTailMark(
    mark: ArrowTailMark,
    center: Offset,
    radius: Float,
    color: Color,
) {
    when (mark) {
        ArrowTailMark.DOT -> drawCircle(color = color, radius = radius, center = center)
        ArrowTailMark.RING ->
            drawCircle(
                color = color,
                radius = radius,
                center = center,
                style = Stroke(width = TAIL_RING_STROKE_PX),
            )
        ArrowTailMark.SQUARE ->
            drawRect(
                color = color,
                topLeft = Offset(center.x - radius, center.y - radius),
                size = Size(radius * 2f, radius * 2f),
            )
        ArrowTailMark.DIAMOND -> {
            val path =
                Path().apply {
                    moveTo(center.x, center.y - radius)
                    lineTo(center.x + radius, center.y)
                    lineTo(center.x, center.y + radius)
                    lineTo(center.x - radius, center.y)
                    close()
                }
            drawPath(path = path, color = color)
        }
        ArrowTailMark.BAR ->
            drawLine(
                color = color,
                start = Offset(center.x - radius, center.y),
                end = Offset(center.x + radius, center.y),
                strokeWidth = TAIL_RING_STROKE_PX,
                cap = StrokeCap.Round,
            )
        ArrowTailMark.TRIANGLE -> {
            val path =
                Path().apply {
                    moveTo(center.x, center.y - radius)
                    lineTo(center.x + radius, center.y + radius)
                    lineTo(center.x - radius, center.y + radius)
                    close()
                }
            drawPath(path = path, color = color)
        }
    }
}

@Composable
public fun ArrowFlowTailMarkBadge(
    tailMark: ArrowTailMark,
    fillColor: Color,
    markColor: Color,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    badgeSize: Dp = 24.dp,
) {
    Canvas(
        modifier =
            modifier
                .size(badgeSize)
                .semantics {
                    if (contentDescription != null) {
                        this.contentDescription = contentDescription
                    }
                },
    ) {
        drawCircle(color = fillColor, radius = size.minDimension / 2f, center = center)
        drawTailMark(
            mark = tailMark,
            center = center,
            radius = size.minDimension * 0.24f,
            color = markColor,
        )
    }
}

/** Dotted line from the head of [arrow] straight toward the board edge, in its facing direction. */
private fun DrawScope.drawEscapeGuide(
    arrow: ArrowRenderModel,
    cellSize: Float,
    origin: Offset,
    color: Color,
) {
    val head = arrow.cells.lastOrNull() ?: return
    val start = Offset(origin.x + (head.x + 0.5f) * cellSize, origin.y + (head.y + 0.5f) * cellSize)
    val (dx, dy) =
        when (arrow.headDir) {
            ArrowBoardDirection.UP -> 0f to -1f
            ArrowBoardDirection.DOWN -> 0f to 1f
            ArrowBoardDirection.LEFT -> -1f to 0f
            ArrowBoardDirection.RIGHT -> 1f to 0f
        }
    val reach = maxOf(size.width, size.height)
    drawLine(
        color = color,
        start = start,
        end = Offset(start.x + dx * reach, start.y + dy * reach),
        strokeWidth = 2.dp.toPx(),
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 8.dp.toPx())),
    )
}

/** Pulsing ring and pointer icon on the head of the guided arrow (tutorial reference). */
private fun DrawScope.drawGuidePointer(
    painter: Painter,
    arrow: ArrowRenderModel,
    cellSize: Float,
    origin: Offset,
    pulse: Float,
    ringColor: Color,
) {
    val head = arrow.cells.lastOrNull() ?: return
    val center = Offset(origin.x + (head.x + 0.5f) * cellSize, origin.y + (head.y + 0.5f) * cellSize)
    drawCircle(
        color = ringColor,
        radius = cellSize * 0.42f * pulse.coerceIn(0.8f, 1.2f),
        center = center,
        style = Stroke(width = 2.dp.toPx()),
    )
    val iconSize = cellSize * 0.9f
    // Hand sits just below-right of the arrowhead so it does not hide the arrow.
    translate(left = center.x + cellSize * 0.12f, top = center.y + cellSize * 0.12f) {
        with(painter) { draw(size = Size(iconSize, iconSize)) }
    }
}
