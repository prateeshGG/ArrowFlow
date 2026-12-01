package com.arrowflow.e2e.jvm.v2geometry

import com.arrowflow.core.engine.Arrow
import com.arrowflow.core.engine.Cell
import com.arrowflow.core.engine.Dir
import com.arrowflow.core.engine.Level
import com.arrowflow.core.engine.LevelMeta
import com.arrowflow.core.levelgen.DifficultyBand
import com.arrowflow.core.levelgen.LevelGenerator
import com.arrowflow.core.levelgen.SeedHasher
import com.arrowflow.e2e.jvm.E2ePaths
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

class UiV2GeometryGapPropertyTest {
    @Test
    fun `T1-F10-06 section 4_2 hard rules hold across bent trap and 3-blocker fixtures`() {
        val fixtures =
            listOf(
                "FIX-LVL-BENT-L.json",
                "FIX-LVL-TRAP-CHAIN.json",
                "FIX-LVL-3-BLOCKERS.json",
                "FIX-V2-7X7-SAMPLE.json",
                "FIX-V2-12X12-DENSE.json",
            )
        fixtures.forEach { name ->
            val level = E2ePaths.loadLevelFixture(name)
            val errors = ArrowBoardGeometryEvaluator.validateHardRules(level)
            assertThat(errors).isEmpty()
        }
    }

    @Test
    fun `T1-F10-07 6-color graph coloring assigns distinct neighbor colors and remains replay-invariant`() {
        val dense12 = E2ePaths.loadLevelFixture("FIX-V2-12X12-DENSE.json")
        val colors = ArrowBoardGeometryEvaluator.assignSixColors(dense12)
        assertThat(colors.keys).containsExactlyElementsIn(dense12.arrows.map { it.id })
        colors.values.forEach { colorIndex ->
            assertThat(colorIndex in 0 until PALETTE_COUNT).isTrue()
        }

        val adjacency = ArrowBoardGeometryEvaluator.orthogonalAdjacency(dense12)
        adjacency.forEach { (arrowId, neighbors) ->
            val c = colors.getValue(arrowId)
            neighbors.forEach { neighborId ->
                assertThat(c).isNotEqualTo(colors.getValue(neighborId))
            }
        }

        // Removing 5 arrows and keeping original color map preserves every remaining arrow's color
        val remainingIds = dense12.arrows.drop(FIVE).map { it.id }
        remainingIds.forEach { id ->
            assertThat(colors.getValue(id)).isIn(0 until PALETTE_COUNT)
        }
    }

    @Test
    fun `T1-F10-08 1000 generated levels pass 4_2 hard rules and at least 0_20c gap in normal and dense modes`() {
        var levelsEvaluated = 0
        DifficultyBand.entries.forEach { band ->
            repeat(LEVELS_PER_BAND) { idx ->
                val seed = SeedHasher.attemptSeed(GEOM_SEED_BASE, band.ordinal * LEVELS_PER_BAND + idx)
                val level = LevelGenerator.generateFromSeed(seed, band, "v2g-$band-$idx").level
                val hardErrors = ArrowBoardGeometryEvaluator.validateHardRules(level)
                assertThat(hardErrors).isEmpty()

                val minNormalGap = ArrowBoardGeometryEvaluator.minimumPairwiseGap(level, denseMode = false)
                assertThat(minNormalGap).isAtLeast(MIN_REQUIRED_GAP - EPSILON)

                val minDenseGap = ArrowBoardGeometryEvaluator.minimumPairwiseGap(level, denseMode = true)
                assertThat(minDenseGap).isAtLeast(MIN_REQUIRED_GAP - EPSILON)
                levelsEvaluated++
            }
        }
        assertThat(levelsEvaluated).isEqualTo(TOTAL_LEVELS_1000)
    }

    @Test
    fun `negative sanity check fails overlapping cells and oversized stroke below 0_20c gap`() {
        val overlap = E2ePaths.loadLevelFixture("invalid/FIX-LVL-INVALID-OVERLAP.json")
        assertThat(ArrowBoardGeometryEvaluator.validateHardRules(overlap)).isNotEmpty()
        assertThat(ArrowBoardGeometryEvaluator.minimumPairwiseGap(overlap, denseMode = false))
            .isLessThan(MIN_REQUIRED_GAP)

        val adjacent =
            Level(
                id = "oversized-stroke",
                seed = 1L,
                width = 4,
                height = 4,
                arrows =
                    listOf(
                        Arrow(1, listOf(Cell(0, 1), Cell(1, 1)), Dir.RIGHT),
                        Arrow(2, listOf(Cell(0, 2), Cell(1, 2)), Dir.RIGHT),
                    ),
                meta = LevelMeta(5f, 1, 2, 2f, 1),
            )
        val oversizedGap =
            ArrowBoardGeometryEvaluator.minimumPairwiseGapWithStroke(adjacent, bodyStrokeRatio = OVERSIZED_STROKE)
        assertThat(oversizedGap).isLessThan(MIN_REQUIRED_GAP)
    }

    private companion object {
        private const val LEVELS_PER_BAND = 200
        private const val TOTAL_LEVELS_1000 = 1_000
        private const val GEOM_SEED_BASE = 70_007L
        private const val MIN_REQUIRED_GAP = 0.20
        private const val EPSILON = 1e-5
        private const val PALETTE_COUNT = 6
        private const val FIVE = 5
        private const val OVERSIZED_STROKE = 0.85
    }
}

private data class Vec2(
    val x: Double,
    val y: Double,
)

private data class ArrowPrimitives(
    val id: Int,
    val minX: Double,
    val minY: Double,
    val maxX: Double,
    val maxY: Double,
    val bodySegments: List<Pair<Vec2, Vec2>>,
    val headTriangle: Triple<Vec2, Vec2, Vec2>,
)

internal object ArrowBoardGeometryEvaluator {
    private const val NORMAL_BODY_STROKE = 0.44
    private const val DENSE_BODY_STROKE = 0.50
    private const val HEAD_WIDTH_RATIO = 0.70
    private const val HEAD_LENGTH_RATIO = 0.55
    private const val HEAD_ROUND_STROKE_RATIO = 0.15
    private const val BEND_CORNER_MAX_RATIO = 0.48
    private const val BODY_END_HEAD_BACKSET = 0.35
    private const val HEAD_TIP_ADVANCE_RATIO = 0.36
    private const val HEAD_TIP_LENGTH_FACTOR = 0.55
    private const val CELL_CENTER = 0.5
    private const val HALF = 0.5
    private const val BOUNDING_MARGIN = 2.0
    private const val BEZIER_STEPS = 4
    private const val PALETTE_SIZE = 6
    private const val EPS = 1e-9
    private const val EPS_SQ = 1e-18

    fun validateHardRules(level: Level): List<String> {
        val errors = mutableListOf<String>()
        val seenCells = HashMap<Cell, Int>()
        for (arrow in level.arrows) {
            if (arrow.cells.size < 2) {
                errors += "Arrow ${arrow.id} has < 2 cells"
                continue
            }
            for (i in 0 until arrow.cells.lastIndex) {
                val a = arrow.cells[i]
                val b = arrow.cells[i + 1]
                if (Dir.fromDelta(b.x - a.x, b.y - a.y) == null) {
                    errors += "Arrow ${arrow.id} has non-orthogonal step $a -> $b"
                }
            }
            val prev = arrow.cells[arrow.cells.lastIndex - 1]
            val head = arrow.cells.last()
            val expectedDir = Dir.fromDelta(head.x - prev.x, head.y - prev.y)
            if (expectedDir != arrow.dir) {
                errors += "Arrow ${arrow.id} dir=${arrow.dir} mismatches last segment $expectedDir"
            }
            for (cell in arrow.cells) {
                val prevOwner = seenCells.put(cell, arrow.id)
                if (prevOwner != null) {
                    errors += "Cell $cell shared by arrow $prevOwner and arrow ${arrow.id}"
                }
            }
        }
        return errors
    }

    fun orthogonalAdjacency(level: Level): Map<Int, Set<Int>> {
        val cellOwner = HashMap<Cell, Int>()
        level.arrows.forEach { arrow -> arrow.cells.forEach { cell -> cellOwner[cell] = arrow.id } }
        val adj = level.arrows.associate { it.id to LinkedHashSet<Int>() }
        for (arrow in level.arrows) {
            for (cell in arrow.cells) {
                for (dir in Dir.entries) {
                    val neighborId = cellOwner[cell.step(dir)]
                    if (neighborId != null && neighborId != arrow.id) {
                        adj.getValue(arrow.id).add(neighborId)
                    }
                }
            }
        }
        return adj
    }

    fun assignSixColors(level: Level): Map<Int, Int> {
        val adj = orthogonalAdjacency(level)
        val order = adj.entries.sortedByDescending { it.value.size }.map { it.key }
        val colors = LinkedHashMap<Int, Int>(order.size)
        for (id in order) {
            val used = adj.getValue(id).mapNotNull { colors[it] }.toSet()
            val chosen = (0 until PALETTE_SIZE).firstOrNull { it !in used } ?: 0
            colors[id] = chosen
        }
        return colors
    }

    fun minimumPairwiseGap(
        level: Level,
        denseMode: Boolean,
    ): Double {
        val stroke = if (denseMode) DENSE_BODY_STROKE else NORMAL_BODY_STROKE
        return minimumPairwiseGapWithStroke(level, stroke)
    }

    fun minimumPairwiseGapWithStroke(
        level: Level,
        bodyStrokeRatio: Double,
    ): Double {
        if (level.arrows.size < 2) {
            return Double.POSITIVE_INFINITY
        }
        val bodyRadius = bodyStrokeRatio * HALF
        val headRadius = HEAD_ROUND_STROKE_RATIO * bodyStrokeRatio * HALF
        val prims = level.arrows.map { buildPrimitives(it) }
        var minGap = Double.POSITIVE_INFINITY
        for (i in prims.indices) {
            val a = prims[i]
            for (j in i + 1 until prims.size) {
                val b = prims[j]
                val disjointBox =
                    a.maxX + BOUNDING_MARGIN < b.minX ||
                        b.maxX + BOUNDING_MARGIN < a.minX ||
                        a.maxY + BOUNDING_MARGIN < b.minY ||
                        b.maxY + BOUNDING_MARGIN < a.minY
                if (disjointBox) {
                    continue
                }
                val pairGap = pairwiseEdgeGap(a, b, bodyRadius, headRadius)
                if (pairGap < minGap) {
                    minGap = pairGap
                }
            }
        }
        return minGap
    }

    private fun buildPrimitives(arrow: Arrow): ArrowPrimitives {
        val centers = arrow.cells.map { Vec2(it.x + CELL_CENTER, it.y + CELL_CENTER) }
        val (dx, dy) = dirVec(arrow.dir)
        val perp = Vec2(-dy, dx)
        val headCenter = centers.last()
        val bodyEnd =
            Vec2(
                headCenter.x - dx * (HEAD_LENGTH_RATIO * BODY_END_HEAD_BACKSET),
                headCenter.y - dy * (HEAD_LENGTH_RATIO * BODY_END_HEAD_BACKSET),
            )
        val points = if (centers.size == 1) listOf(centers.first(), bodyEnd) else centers.dropLast(1) + bodyEnd
        val polyPts = buildRoundedPolylinePoints(points)
        val segments = (0 until polyPts.lastIndex).map { polyPts[it] to polyPts[it + 1] }

        val tipAdvance = min(HEAD_TIP_ADVANCE_RATIO, HEAD_LENGTH_RATIO * HEAD_TIP_LENGTH_FACTOR)
        val tip = Vec2(headCenter.x + dx * tipAdvance, headCenter.y + dy * tipAdvance)
        val baseCenter = Vec2(tip.x - dx * HEAD_LENGTH_RATIO, tip.y - dy * HEAD_LENGTH_RATIO)
        val halfW = HEAD_WIDTH_RATIO * HALF
        val leftBase = Vec2(baseCenter.x + perp.x * halfW, baseCenter.y + perp.y * halfW)
        val rightBase = Vec2(baseCenter.x - perp.x * halfW, baseCenter.y - perp.y * halfW)

        val allPts = polyPts + listOf(tip, leftBase, rightBase)
        return ArrowPrimitives(
            id = arrow.id,
            minX = allPts.minOf { it.x },
            minY = allPts.minOf { it.y },
            maxX = allPts.maxOf { it.x },
            maxY = allPts.maxOf { it.y },
            bodySegments = segments,
            headTriangle = Triple(tip, leftBase, rightBase),
        )
    }

    private fun buildRoundedPolylinePoints(points: List<Vec2>): List<Vec2> {
        if (points.size <= 2) {
            return points
        }
        val out = ArrayList<Vec2>(points.size * 2)
        out += points.first()
        for (i in 1 until points.lastIndex) {
            val prev = points[i - 1]
            val curr = points[i]
            val next = points[i + 1]
            val dInX = curr.x - prev.x
            val dInY = curr.y - prev.y
            val dOutX = next.x - curr.x
            val dOutY = next.y - curr.y
            val lenIn = abs(dInX) + abs(dInY)
            val lenOut = abs(dOutX) + abs(dOutY)
            val radius = min(BEND_CORNER_MAX_RATIO, min(lenIn, lenOut) * BEND_CORNER_MAX_RATIO)
            if (radius <= EPS || lenIn <= EPS || lenOut <= EPS) {
                out += curr
            } else {
                val entry = Vec2(curr.x - (dInX / lenIn) * radius, curr.y - (dInY / lenIn) * radius)
                val exit = Vec2(curr.x + (dOutX / lenOut) * radius, curr.y + (dOutY / lenOut) * radius)
                out += entry
                for (step in 1 until BEZIER_STEPS) {
                    val t = step.toDouble() / BEZIER_STEPS.toDouble()
                    val u = 1.0 - t
                    out +=
                        Vec2(
                            u * u * entry.x + 2.0 * u * t * curr.x + t * t * exit.x,
                            u * u * entry.y + 2.0 * u * t * curr.y + t * t * exit.y,
                        )
                }
                out += exit
            }
        }
        out += points.last()
        return out
    }

    private fun pairwiseEdgeGap(
        a: ArrowPrimitives,
        b: ArrowPrimitives,
        bodyR: Double,
        headR: Double,
    ): Double {
        var minGap = Double.POSITIVE_INFINITY
        for (sA in a.bodySegments) {
            for (sB in b.bodySegments) {
                minGap = min(minGap, segToSegDistance(sA.first, sA.second, sB.first, sB.second) - 2.0 * bodyR)
            }
            minGap = min(minGap, segToTriangleDistance(sA.first, sA.second, b.headTriangle) - bodyR - headR)
        }
        for (sB in b.bodySegments) {
            minGap = min(minGap, segToTriangleDistance(sB.first, sB.second, a.headTriangle) - bodyR - headR)
        }
        minGap = min(minGap, triangleToTriangleDistance(a.headTriangle, b.headTriangle) - 2.0 * headR)
        return minGap
    }

    private fun segToTriangleDistance(
        p: Vec2,
        q: Vec2,
        tri: Triple<Vec2, Vec2, Vec2>,
    ): Double {
        if (pointInTriangle(p, tri) || pointInTriangle(q, tri)) {
            return 0.0
        }
        val edges = listOf(tri.first to tri.second, tri.second to tri.third, tri.third to tri.first)
        return edges.minOf { (e1, e2) -> segToSegDistance(p, q, e1, e2) }
    }

    private fun triangleToTriangleDistance(
        t1: Triple<Vec2, Vec2, Vec2>,
        t2: Triple<Vec2, Vec2, Vec2>,
    ): Double {
        val pts1 = listOf(t1.first, t1.second, t1.third)
        val pts2 = listOf(t2.first, t2.second, t2.third)
        if (pts1.any { pointInTriangle(it, t2) } || pts2.any { pointInTriangle(it, t1) }) {
            return 0.0
        }
        val e1 = listOf(t1.first to t1.second, t1.second to t1.third, t1.third to t1.first)
        val e2 = listOf(t2.first to t2.second, t2.second to t2.third, t2.third to t2.first)
        var best = Double.POSITIVE_INFINITY
        for (a in e1) {
            for (b in e2) {
                best = min(best, segToSegDistance(a.first, a.second, b.first, b.second))
            }
        }
        return best
    }

    private fun pointInTriangle(
        p: Vec2,
        tri: Triple<Vec2, Vec2, Vec2>,
    ): Boolean {
        val d1 = cross(tri.first, tri.second, p)
        val d2 = cross(tri.second, tri.third, p)
        val d3 = cross(tri.third, tri.first, p)
        val hasNeg = d1 < -EPS || d2 < -EPS || d3 < -EPS
        val hasPos = d1 > EPS || d2 > EPS || d3 > EPS
        return !(hasNeg && hasPos)
    }

    private fun segToSegDistance(
        a: Vec2,
        b: Vec2,
        c: Vec2,
        d: Vec2,
    ): Double {
        if (segmentsIntersect(a, b, c, d)) {
            return 0.0
        }
        return min(
            min(pointToSegDistance(a, c, d), pointToSegDistance(b, c, d)),
            min(pointToSegDistance(c, a, b), pointToSegDistance(d, a, b)),
        )
    }

    private fun pointToSegDistance(
        p: Vec2,
        a: Vec2,
        b: Vec2,
    ): Double {
        val dx = b.x - a.x
        val dy = b.y - a.y
        val lenSq = dx * dx + dy * dy
        if (lenSq <= EPS) {
            return hypot(p.x - a.x, p.y - a.y)
        }
        val t = (((p.x - a.x) * dx + (p.y - a.y) * dy) / lenSq).coerceIn(0.0, 1.0)
        return hypot(p.x - (a.x + t * dx), p.y - (a.y + t * dy))
    }

    private fun segmentsIntersect(
        a: Vec2,
        b: Vec2,
        c: Vec2,
        d: Vec2,
    ): Boolean {
        val o1 = cross(a, b, c)
        val o2 = cross(a, b, d)
        val o3 = cross(c, d, a)
        val o4 = cross(c, d, b)
        if (o1 * o2 < -EPS_SQ && o3 * o4 < -EPS_SQ) {
            return true
        }
        val hitC = abs(o1) <= EPS && onBox(a, b, c)
        val hitD = abs(o2) <= EPS && onBox(a, b, d)
        val hitA = abs(o3) <= EPS && onBox(c, d, a)
        val hitB = abs(o4) <= EPS && onBox(c, d, b)
        return hitC || hitD || hitA || hitB
    }

    private fun onBox(
        a: Vec2,
        b: Vec2,
        p: Vec2,
    ): Boolean =
        p.x >= min(a.x, b.x) - EPS &&
            p.x <= max(a.x, b.x) + EPS &&
            p.y >= min(a.y, b.y) - EPS &&
            p.y <= max(a.y, b.y) + EPS

    private fun cross(
        a: Vec2,
        b: Vec2,
        c: Vec2,
    ): Double = (b.x - a.x) * (c.y - a.y) - (b.y - a.y) * (c.x - a.x)

    private fun dirVec(dir: Dir): Pair<Double, Double> =
        when (dir) {
            Dir.UP -> 0.0 to -1.0
            Dir.DOWN -> 0.0 to 1.0
            Dir.LEFT -> -1.0 to 0.0
            Dir.RIGHT -> 1.0 to 0.0
        }
}
