package com.arrowflow.core.designsystem.component

import androidx.compose.ui.geometry.Offset
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max

private const val POLYLINE_EPSILON = 1e-4f
private const val COLLINEAR_DOT_THRESHOLD = 0.999f
private const val ESCAPE_EXIT_MARGIN_CELLS = 1.5f
private const val MIN_CELLS_TO_EDGE = 0.5f

internal data class EscapingArrowSlice(
    val centers: List<Offset>,
    val headDir: ArrowBoardDirection,
)

internal fun directionUnitOffset(dir: ArrowBoardDirection): Offset =
    when (dir) {
        ArrowBoardDirection.UP -> Offset(0f, -1f)
        ArrowBoardDirection.DOWN -> Offset(0f, 1f)
        ArrowBoardDirection.LEFT -> Offset(-1f, 0f)
        ArrowBoardDirection.RIGHT -> Offset(1f, 0f)
    }

internal fun polylineArcLength(points: List<Offset>): Float {
    if (points.size < 2) return 0f
    var total = 0f
    for (i in 1 until points.size) {
        total += hypot(points[i].x - points[i - 1].x, points[i].y - points[i - 1].y)
    }
    return total
}

internal fun computeEscapeTravelPx(
    baseCenters: List<Offset>,
    headDir: ArrowBoardDirection,
    canvasWidth: Float,
    canvasHeight: Float,
    cellSize: Float,
): Float {
    if (baseCenters.isEmpty() || cellSize <= 0f) return 0f
    val arcLength = polylineArcLength(baseCenters)
    val headCenter = baseCenters.last()
    val rawDistToEdge =
        when (headDir) {
            ArrowBoardDirection.UP -> headCenter.y
            ArrowBoardDirection.DOWN -> canvasHeight - headCenter.y
            ArrowBoardDirection.LEFT -> headCenter.x
            ArrowBoardDirection.RIGHT -> canvasWidth - headCenter.x
        }
    val distToEdge = max(rawDistToEdge, cellSize * MIN_CELLS_TO_EDGE)
    return arcLength + distToEdge + cellSize * ESCAPE_EXIT_MARGIN_CELLS
}

internal fun buildEscapeRail(
    baseCenters: List<Offset>,
    headDir: ArrowBoardDirection,
    totalTravelPx: Float,
): List<Offset> {
    if (baseCenters.isEmpty() || totalTravelPx <= 0f) return baseCenters
    val dirUnit = directionUnitOffset(headDir)
    val head = baseCenters.last()
    val exitPoint = Offset(head.x + dirUnit.x * totalTravelPx, head.y + dirUnit.y * totalTravelPx)
    return baseCenters + exitPoint
}

internal fun computeEscapingArrowSlice(
    baseCenters: List<Offset>,
    headDir: ArrowBoardDirection,
    totalTravelPx: Float,
    progress: Float,
): EscapingArrowSlice {
    if (baseCenters.isEmpty()) {
        return EscapingArrowSlice(emptyList(), headDir)
    }
    val clampedProgress = progress.coerceIn(0f, 1f)
    if (clampedProgress <= 0f || totalTravelPx <= 0f) {
        return EscapingArrowSlice(baseCenters, headDir)
    }
    val arcLength = polylineArcLength(baseCenters)
    val rail = buildEscapeRail(baseCenters, headDir, totalTravelPx)
    val traveled = clampedProgress * totalTravelPx
    return sliceArrowRailPolyline(
        rail = rail,
        startDist = traveled,
        endDist = traveled + arcLength,
        fallbackHeadDir = headDir,
    )
}

internal fun computeEscapingGhostSlice(
    baseCenters: List<Offset>,
    headDir: ArrowBoardDirection,
    totalTravelPx: Float,
    progress: Float,
    trailLagPx: Float,
): EscapingArrowSlice? {
    if (baseCenters.isEmpty()) return null
    val clampedProgress = progress.coerceIn(0f, 1f)
    if (clampedProgress <= 0f || totalTravelPx <= 0f) return null
    val arcLength = polylineArcLength(baseCenters)
    val traveled = clampedProgress * totalTravelPx
    val startDist = (traveled - trailLagPx).coerceAtLeast(0f)
    val endDist = (traveled + arcLength - trailLagPx).coerceAtLeast(0f)
    if (endDist <= 0f) return null
    val rail = buildEscapeRail(baseCenters, headDir, totalTravelPx)
    return sliceArrowRailPolyline(
        rail = rail,
        startDist = startDist,
        endDist = endDist,
        fallbackHeadDir = headDir,
    )
}

internal fun sliceArrowRailPolyline(
    rail: List<Offset>,
    startDist: Float,
    endDist: Float,
    fallbackHeadDir: ArrowBoardDirection,
): EscapingArrowSlice {
    if (rail.isEmpty()) return EscapingArrowSlice(emptyList(), fallbackHeadDir)
    if (rail.size == 1) return EscapingArrowSlice(listOf(rail.first()), fallbackHeadDir)

    val cumDist = FloatArray(rail.size)
    for (i in 1 until rail.size) {
        cumDist[i] = cumDist[i - 1] + hypot(rail[i].x - rail[i - 1].x, rail[i].y - rail[i - 1].y)
    }
    val totalLen = cumDist.last()
    if (totalLen <= POLYLINE_EPSILON) {
        return EscapingArrowSlice(listOf(rail.first()), fallbackHeadDir)
    }

    val clampedStart = startDist.coerceIn(0f, totalLen)
    val clampedEnd = endDist.coerceIn(clampedStart, totalLen)

    if (clampedEnd - clampedStart <= POLYLINE_EPSILON) {
        val pt = samplePointAt(rail, cumDist, clampedStart)
        val dir = resolveDirectionAtDistance(rail, cumDist, clampedStart, fallbackHeadDir)
        return EscapingArrowSlice(listOf(pt), dir)
    }

    val rawPoints = ArrayList<Offset>(rail.size + 2)
    rawPoints.add(samplePointAt(rail, cumDist, clampedStart))
    for (i in 1 until rail.lastIndex) {
        val d = cumDist[i]
        if (d > clampedStart + POLYLINE_EPSILON && d < clampedEnd - POLYLINE_EPSILON) {
            rawPoints.add(rail[i])
        }
    }
    rawPoints.add(samplePointAt(rail, cumDist, clampedEnd))

    val simplified = simplifyCollinearAndDuplicates(rawPoints)
    val resolvedDir = resolveLastSegmentDirection(simplified, fallbackHeadDir)
    return EscapingArrowSlice(simplified, resolvedDir)
}

internal fun trimPolylineEnd(
    points: List<Offset>,
    backsetPx: Float,
): List<Offset> {
    if (points.size < 2 || backsetPx <= 0f) return points
    val totalLen = polylineArcLength(points)
    if (totalLen <= backsetPx + POLYLINE_EPSILON) return emptyList()
    return sliceArrowRailPolyline(
        rail = points,
        startDist = 0f,
        endDist = totalLen - backsetPx,
        fallbackHeadDir = ArrowBoardDirection.RIGHT,
    ).centers
}

private fun samplePointAt(
    rail: List<Offset>,
    cumDist: FloatArray,
    dist: Float,
): Offset {
    if (dist <= 0f) return rail.first()
    if (dist >= cumDist.last()) return rail.last()
    for (i in 1 until rail.size) {
        val segStart = cumDist[i - 1]
        val segEnd = cumDist[i]
        val segLen = segEnd - segStart
        if (dist <= segEnd + POLYLINE_EPSILON && segLen > POLYLINE_EPSILON) {
            val t = ((dist - segStart) / segLen).coerceIn(0f, 1f)
            return Offset(
                x = rail[i - 1].x + (rail[i].x - rail[i - 1].x) * t,
                y = rail[i - 1].y + (rail[i].y - rail[i - 1].y) * t,
            )
        }
    }
    return rail.last()
}

private fun resolveDirectionAtDistance(
    rail: List<Offset>,
    cumDist: FloatArray,
    dist: Float,
    fallback: ArrowBoardDirection,
): ArrowBoardDirection {
    for (i in 1 until rail.size) {
        val segLen = cumDist[i] - cumDist[i - 1]
        if (segLen > POLYLINE_EPSILON && (dist <= cumDist[i] + POLYLINE_EPSILON || i == rail.lastIndex)) {
            return deltaToDirection(rail[i].x - rail[i - 1].x, rail[i].y - rail[i - 1].y, fallback)
        }
    }
    return fallback
}

private fun resolveLastSegmentDirection(
    points: List<Offset>,
    fallback: ArrowBoardDirection,
): ArrowBoardDirection {
    for (i in points.lastIndex downTo 1) {
        val dx = points[i].x - points[i - 1].x
        val dy = points[i].y - points[i - 1].y
        if (hypot(dx, dy) > POLYLINE_EPSILON) {
            return deltaToDirection(dx, dy, fallback)
        }
    }
    return fallback
}

private fun deltaToDirection(
    dx: Float,
    dy: Float,
    fallback: ArrowBoardDirection,
): ArrowBoardDirection =
    when {
        abs(dx) >= abs(dy) && abs(dx) > POLYLINE_EPSILON ->
            if (dx > 0f) ArrowBoardDirection.RIGHT else ArrowBoardDirection.LEFT
        abs(dy) > POLYLINE_EPSILON ->
            if (dy > 0f) ArrowBoardDirection.DOWN else ArrowBoardDirection.UP
        else -> fallback
    }

private fun simplifyCollinearAndDuplicates(points: List<Offset>): List<Offset> {
    if (points.size <= 1) return points
    val deduped = ArrayList<Offset>(points.size)
    points.forEach { pt ->
        if (deduped.isEmpty() || hypot(pt.x - deduped.last().x, pt.y - deduped.last().y) > POLYLINE_EPSILON) {
            deduped.add(pt)
        }
    }
    if (deduped.size <= 2) return deduped

    val simplified = ArrayList<Offset>(deduped.size)
    simplified.add(deduped.first())
    for (i in 1 until deduped.lastIndex) {
        val prev = simplified.last()
        val curr = deduped[i]
        val next = deduped[i + 1]
        val lenIn = hypot(curr.x - prev.x, curr.y - prev.y)
        val lenOut = hypot(next.x - curr.x, next.y - curr.y)
        if (lenIn > POLYLINE_EPSILON && lenOut > POLYLINE_EPSILON) {
            val dot =
                ((curr.x - prev.x) / lenIn) * ((next.x - curr.x) / lenOut) +
                    ((curr.y - prev.y) / lenIn) * ((next.y - curr.y) / lenOut)
            if (dot <= COLLINEAR_DOT_THRESHOLD) {
                simplified.add(curr)
            }
        }
    }
    simplified.add(deduped.last())
    return simplified
}
