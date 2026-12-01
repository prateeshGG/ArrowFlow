package com.arrowflow.core.levelgen

import com.arrowflow.core.engine.Dir
import com.arrowflow.core.engine.Level
import com.arrowflow.core.engine.LevelValidator
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * Validates visual quality, structural balance, and uniqueness fingerprints of generated levels.
 */
public object AestheticsFilter {
    private const val LARGE_BOARD_MIN_DIM: Int = 6
    private const val GIANT_ARROW_RATIO: Double = 0.25
    private const val REGION_DIVISOR: Int = 3
    private const val MIN_REGION_SIZE: Int = 2
    private const val DIRS_MIN_SMALL: Int = 2
    private const val DIRS_MIN_LARGE: Int = 3
    private const val LARGE_ARROW_COUNT_THRESHOLD: Int = 8
    private const val QUADRANT_HALF: Int = 2

    /**
     * Returns `true` when [level] passes structural validity, band density/count envelopes,
     * corner/center coverage, giant-arrow prevention, and direction diversity rules.
     */
    internal fun passes(
        level: Level,
        params: BandParameters,
    ): Boolean {
        if (level.arrows.isEmpty() || !LevelValidator.isValid(level, minArrowLength = params.minArrowLen)) {
            return false
        }
        val arrowCount = level.arrows.size
        if (arrowCount !in params.minArrows..params.maxArrows) {
            return false
        }
        val totalCells = level.width * level.height
        val occupied = BooleanArray(totalCells)
        var occupiedCount = 0
        var maxArrowCells = 0
        val dirs = HashSet<Dir>(Dir.entries.size)
        for (arrow in level.arrows) {
            dirs.add(arrow.dir)
            if (arrow.cells.size > maxArrowCells) {
                maxArrowCells = arrow.cells.size
            }
            for (cell in arrow.cells) {
                occupied[cell.y * level.width + cell.x] = true
                occupiedCount++
            }
        }
        val density = occupiedCount.toFloat() / totalCells.toFloat()
        if (density < params.minDensity || density > params.maxDensity) {
            return false
        }
        val minDirs = if (arrowCount >= LARGE_ARROW_COUNT_THRESHOLD) DIRS_MIN_LARGE else DIRS_MIN_SMALL
        if (dirs.size < minDirs && arrowCount >= 4) {
            return false
        }
        if (level.width >= LARGE_BOARD_MIN_DIM) {
            val maxAllowed = max(params.maxArrowLen, ceil(GIANT_ARROW_RATIO * occupiedCount).toInt())
            if (maxArrowCells > maxAllowed) {
                return false
            }
        }
        return hasBalancedRegions(level.width, level.height, occupied)
    }

    /**
     * Computes a canonical 64-bit layout hash invariant to arrow ID assignment.
     */
    public fun layoutHash(level: Level): Long {
        val signatures =
            level.arrows
                .map { arrow ->
                    val coords = arrow.cells.joinToString(",") { "${it.x}:${it.y}" }
                    "${arrow.dir.ordinal}:$coords"
                }.sorted()
        var h = SeedHasher.hashString("${level.width}x${level.height}")
        for (sig in signatures) {
            h = SplitMix64.mix64(h xor SeedHasher.hashString(sig))
        }
        return h
    }

    /**
     * Computes a coarse spatial silhouette fingerprint (`WxH:q0-q1-q2-q3`) used to avoid
     * consecutive visually repetitive boards in the campaign pack.
     */
    public fun silhouetteKey(level: Level): String {
        val halfX = level.width / QUADRANT_HALF
        val halfY = level.height / QUADRANT_HALF
        val quads = IntArray(4)
        for (arrow in level.arrows) {
            for (cell in arrow.cells) {
                val qx = if (cell.x < halfX) 0 else 1
                val qy = if (cell.y < halfY) 0 else 2
                quads[qx + qy]++
            }
        }
        val dirMask =
            level.arrows.fold(0) { acc, arrow ->
                acc or (1 shl arrow.dir.ordinal)
            }
        return "${level.width}x${level.height}:${quads[0]}-${quads[1]}-${quads[2]}-${quads[3]}:$dirMask"
    }

    private fun hasBalancedRegions(
        width: Int,
        height: Int,
        occupied: BooleanArray,
    ): Boolean {
        val k = max(MIN_REGION_SIZE, min(width, height) / REGION_DIVISOR)
        val cornersOk =
            hasAnyOccupied(occupied, width, 0, k, 0, k) &&
                hasAnyOccupied(occupied, width, width - k, width, 0, k) &&
                hasAnyOccupied(occupied, width, 0, k, height - k, height) &&
                hasAnyOccupied(occupied, width, width - k, width, height - k, height)
        if (!cornersOk) {
            return false
        }
        if (width >= LARGE_BOARD_MIN_DIM && height >= LARGE_BOARD_MIN_DIM) {
            val cx0 = (width - k) / QUADRANT_HALF
            val cy0 = (height - k) / QUADRANT_HALF
            return hasAnyOccupied(occupied, width, cx0, cx0 + k, cy0, cy0 + k)
        }
        return true
    }

    private fun hasAnyOccupied(
        occupied: BooleanArray,
        width: Int,
        xStart: Int,
        xEnd: Int,
        yStart: Int,
        yEnd: Int,
    ): Boolean {
        for (y in yStart until yEnd) {
            val row = y * width
            for (x in xStart until xEnd) {
                if (occupied[row + x]) {
                    return true
                }
            }
        }
        return false
    }
}
