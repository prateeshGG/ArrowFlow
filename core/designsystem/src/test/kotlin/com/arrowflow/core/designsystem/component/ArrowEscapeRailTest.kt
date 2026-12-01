package com.arrowflow.core.designsystem.component

import androidx.compose.ui.geometry.Offset
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import kotlin.math.hypot

class ArrowEscapeRailTest {
    @Test
    fun lShapeEscapeSlicesConstantArcLengthAndTailRoundsCornerOntoOutgoingRay() {
        val cellSize = 100f
        // Tail (0, 1) -> corner (1, 1) -> head (1, 0), pointing UP
        val baseCenters =
            listOf(
                Offset(50f, 150f),
                Offset(150f, 150f),
                Offset(150f, 50f),
            )
        val expectedLength = 200f
        val totalTravelPx = 400f

        // At s = 50f (p = 0.125): tail still on horizontal leg, corner preserved, head on UP exit ray
        val early = computeEscapingArrowSlice(baseCenters, ArrowBoardDirection.UP, totalTravelPx, 0.125f)
        assertThat(polylineArcLength(early.centers)).isWithin(TOLERANCE).of(expectedLength)
        assertThat(early.headDir).isEqualTo(ArrowBoardDirection.UP)
        assertThat(early.centers).hasSize(3)
        assertThat(early.centers[0].x).isWithin(TOLERANCE).of(100f)
        assertThat(early.centers[0].y).isWithin(TOLERANCE).of(150f)
        assertThat(early.centers[1].x).isWithin(TOLERANCE).of(150f)
        assertThat(early.centers[1].y).isWithin(TOLERANCE).of(150f)
        assertThat(early.centers[2].x).isWithin(TOLERANCE).of(150f)
        assertThat(early.centers[2].y).isWithin(TOLERANCE).of(0f)

        // At s = 100f (p = 0.25): tail reaches the exact corner (150, 150)
        val atCorner = computeEscapingArrowSlice(baseCenters, ArrowBoardDirection.UP, totalTravelPx, 0.25f)
        assertThat(polylineArcLength(atCorner.centers)).isWithin(TOLERANCE).of(expectedLength)
        assertThat(atCorner.centers.first().x).isWithin(TOLERANCE).of(150f)
        assertThat(atCorner.centers.first().y).isWithin(TOLERANCE).of(150f)
        assertThat(atCorner.centers.last().x).isWithin(TOLERANCE).of(150f)
        assertThat(atCorner.centers.last().y).isWithin(TOLERANCE).of(-50f)

        // At s = 200f (p = 0.5): tail has rounded corner onto vertical ray (x == 150f, y == 50f)
        val pastCorner = computeEscapingArrowSlice(baseCenters, ArrowBoardDirection.UP, totalTravelPx, 0.5f)
        assertThat(polylineArcLength(pastCorner.centers)).isWithin(TOLERANCE).of(expectedLength)
        assertThat(pastCorner.headDir).isEqualTo(ArrowBoardDirection.UP)
        assertThat(pastCorner.centers).hasSize(2)
        assertThat(pastCorner.centers.first().x).isWithin(TOLERANCE).of(150f)
        assertThat(pastCorner.centers.first().y).isWithin(TOLERANCE).of(50f)
        assertThat(pastCorner.centers.last().x).isWithin(TOLERANCE).of(150f)
        assertThat(pastCorner.centers.last().y).isWithin(TOLERANCE).of(-150f)
        assertThat(cellSize).isGreaterThan(0f)
    }

    @Test
    fun uShapeEscapePreservesConstantArcLengthAcrossAllStepsAndFollowsBothCorners() {
        // U-shape: (0,0) -> (0,1) -> (1,1) -> (1,0), headDir = UP
        val baseCenters =
            listOf(
                Offset(50f, 50f),
                Offset(50f, 150f),
                Offset(150f, 150f),
                Offset(150f, 50f),
            )
        val expectedLength = 300f
        val totalTravelPx = 600f

        for (step in 0..12) {
            val p = step / 12f
            val slice = computeEscapingArrowSlice(baseCenters, ArrowBoardDirection.UP, totalTravelPx, p)
            assertThat(polylineArcLength(slice.centers)).isWithin(TOLERANCE).of(expectedLength)
            assertThat(slice.headDir).isEqualTo(ArrowBoardDirection.UP)
        }

        // At s = 150f (p = 0.25): tail rounded first corner onto bottom leg (100, 150), second corner (150, 150) kept
        val mid = computeEscapingArrowSlice(baseCenters, ArrowBoardDirection.UP, totalTravelPx, 0.25f)
        assertThat(mid.centers).hasSize(3)
        assertThat(mid.centers[0].x).isWithin(TOLERANCE).of(100f)
        assertThat(mid.centers[0].y).isWithin(TOLERANCE).of(150f)
        assertThat(mid.centers[1].x).isWithin(TOLERANCE).of(150f)
        assertThat(mid.centers[1].y).isWithin(TOLERANCE).of(150f)
        assertThat(mid.centers[2].x).isWithin(TOLERANCE).of(150f)
        assertThat(mid.centers[2].y).isWithin(TOLERANCE).of(-100f)
    }

    @Test
    fun ghostTrailSlicesRemainOnRailAndFollowCornerDirections() {
        val cellSize = 100f
        // L-shape: (0, 0) -> (2, 0) -> (2, 1), headDir = DOWN
        val baseCenters =
            listOf(
                Offset(50f, 50f),
                Offset(250f, 50f),
                Offset(250f, 150f),
            )
        val arcLength = polylineArcLength(baseCenters) // 300f
        val totalTravelPx = 600f
        val rail = buildEscapeRail(baseCenters, ArrowBoardDirection.DOWN, totalTravelPx)

        // Check ghost slices [max(0, s - lag), max(0, s + L - lag)] across multiple progress values
        for (progress in listOf(0.08f, 0.25f, 0.5f, 0.8f)) {
            val s = progress * totalTravelPx
            for (ghostIdx in 1..3) {
                val lag = cellSize * 0.75f * ghostIdx
                val expectedStart = (s - lag).coerceAtLeast(0f)
                val expectedEnd = (s + arcLength - lag).coerceAtLeast(0f)
                val directSlice = sliceArrowRailPolyline(rail, expectedStart, expectedEnd, ArrowBoardDirection.DOWN)
                assertThat(polylineArcLength(directSlice.centers))
                    .isWithin(TOLERANCE)
                    .of(expectedEnd - expectedStart)
                directSlice.centers.forEach { pt ->
                    assertThat(distanceToPolyline(pt, rail)).isLessThan(TOLERANCE)
                }
            }
        }

        // Specifically when s = 25f and lag = 225f: ghost window is [0f, 100f], which ends on horizontal RIGHT leg!
        val trailingGhost =
            computeEscapingGhostSlice(
                baseCenters = baseCenters,
                headDir = ArrowBoardDirection.DOWN,
                totalTravelPx = totalTravelPx,
                progress = 25f / totalTravelPx,
                trailLagPx = 225f,
            )
        assertThat(trailingGhost).isNotNull()
        assertThat(trailingGhost!!.headDir).isEqualTo(ArrowBoardDirection.RIGHT)
        assertThat(trailingGhost.centers.last().x).isWithin(TOLERANCE).of(150f)
        assertThat(trailingGhost.centers.last().y).isWithin(TOLERANCE).of(50f)
    }

    @Test
    fun singleCellArrowSlidesStraightAlongHeadDirAndGhostTrailsCleanly() {
        val baseCenters = listOf(Offset(150f, 150f))
        val totalTravelPx = 300f

        val mid = computeEscapingArrowSlice(baseCenters, ArrowBoardDirection.RIGHT, totalTravelPx, 0.5f)
        assertThat(mid.centers).hasSize(1)
        assertThat(mid.centers.first().x).isWithin(TOLERANCE).of(300f)
        assertThat(mid.centers.first().y).isWithin(TOLERANCE).of(150f)
        assertThat(mid.headDir).isEqualTo(ArrowBoardDirection.RIGHT)

        // Ghost before arrow has traveled past lag (s = 50f < lag = 75f) -> null
        val earlyGhost =
            computeEscapingGhostSlice(
                baseCenters = baseCenters,
                headDir = ArrowBoardDirection.RIGHT,
                totalTravelPx = totalTravelPx,
                progress = 50f / totalTravelPx,
                trailLagPx = 75f,
            )
        assertThat(earlyGhost).isNull()

        // Ghost once arrow has traveled past lag (s = 150f, lag = 75f) -> (225, 150)
        val activeGhost =
            computeEscapingGhostSlice(
                baseCenters = baseCenters,
                headDir = ArrowBoardDirection.RIGHT,
                totalTravelPx = totalTravelPx,
                progress = 0.5f,
                trailLagPx = 75f,
            )
        assertThat(activeGhost).isNotNull()
        assertThat(activeGhost!!.centers).hasSize(1)
        assertThat(activeGhost.centers.first().x).isWithin(TOLERANCE).of(225f)
        assertThat(activeGhost.centers.first().y).isWithin(TOLERANCE).of(150f)
    }

    @Test
    fun computeEscapeTravelPxClearsBoardBoundsInAllFourDirections() {
        val cellSize = 100f
        val canvasWidth = 400f
        val canvasHeight = 400f
        val cases =
            listOf(
                ArrowBoardDirection.UP to listOf(Offset(150f, 250f), Offset(150f, 150f)),
                ArrowBoardDirection.DOWN to listOf(Offset(150f, 150f), Offset(150f, 250f)),
                ArrowBoardDirection.LEFT to listOf(Offset(250f, 150f), Offset(150f, 150f)),
                ArrowBoardDirection.RIGHT to listOf(Offset(150f, 150f), Offset(250f, 150f)),
            )
        cases.forEach { (dir, centers) ->
            val travel = computeEscapeTravelPx(centers, dir, canvasWidth, canvasHeight, cellSize)
            val finalSlice = computeEscapingArrowSlice(centers, dir, travel, 1f)
            val tail = finalSlice.centers.first()
            when (dir) {
                ArrowBoardDirection.UP -> assertThat(tail.y).isLessThan(-cellSize)
                ArrowBoardDirection.DOWN -> assertThat(tail.y).isGreaterThan(canvasHeight + cellSize)
                ArrowBoardDirection.LEFT -> assertThat(tail.x).isLessThan(-cellSize)
                ArrowBoardDirection.RIGHT -> assertThat(tail.x).isGreaterThan(canvasWidth + cellSize)
            }
        }
    }

    @Test
    fun trimPolylineEndWrapsBackAroundCornerWithoutOvershoot() {
        val pts = listOf(Offset(0f, 0f), Offset(100f, 0f), Offset(100f, 10f))
        val trimmed = trimPolylineEnd(pts, backsetPx = 20f)
        assertThat(trimmed).hasSize(2)
        assertThat(trimmed.first().x).isWithin(TOLERANCE).of(0f)
        assertThat(trimmed.last().x).isWithin(TOLERANCE).of(90f)
        assertThat(trimmed.last().y).isWithin(TOLERANCE).of(0f)
    }

    private fun distanceToPolyline(
        point: Offset,
        polyline: List<Offset>,
    ): Float {
        var best = Float.MAX_VALUE
        for (i in 1 until polyline.size) {
            val a = polyline[i - 1]
            val b = polyline[i]
            val dx = b.x - a.x
            val dy = b.y - a.y
            val lenSq = dx * dx + dy * dy
            val t =
                if (lenSq <= 1e-6f) {
                    0f
                } else {
                    (((point.x - a.x) * dx + (point.y - a.y) * dy) / lenSq).coerceIn(0f, 1f)
                }
            val proj = Offset(a.x + t * dx, a.y + t * dy)
            val d = hypot(point.x - proj.x, point.y - proj.y)
            if (d < best) best = d
        }
        return best
    }

    private companion object {
        private const val TOLERANCE = 1e-3f
    }
}
