package com.arrowflow.core.levelgen

import com.arrowflow.core.engine.Arrow
import com.arrowflow.core.engine.Cell
import com.arrowflow.core.engine.Dir
import com.arrowflow.core.engine.Level
import com.arrowflow.core.engine.LevelMeta
import com.arrowflow.core.engine.LevelValidator
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * Generates guaranteed-solvable puzzle boards using reverse construction:
 * arrows are placed from last-to-exit to first-to-exit so every newly placed arrow
 * has an unobstructed escape ray against all previously placed arrows and itself.
 */
internal class ReverseConstructor(
    private val width: Int,
    private val height: Int,
    private val params: BandParameters,
) {
    private val cellCount: Int = width * height
    private val grid: IntArray = IntArray(cellCount) { LevelValidator.EMPTY_CELL }
    private val emptyCells: IntArray = IntArray(cellCount) { it }
    private val emptyPos: IntArray = IntArray(cellCount) { it }
    private var emptyCount: Int = cellCount
    private val inRayCount: IntArray = IntArray(cellCount)
    private val candStamp: IntArray = IntArray(cellCount)
    private val walkFlat: IntArray = IntArray(params.maxArrowLen + 2)
    private val placedArrows: ArrayList<RawArrow> = ArrayList(params.maxArrows)
    private var stampCounter: Int = 1
    private var occupiedCells: Int = 0

    data class RawArrow(
        val cells: IntArray,
        val dir: Dir,
    )

    data class ConstructionResult(
        val level: Level,
        val solutionOrder: List<Int>,
    )

    fun construct(
        id: String,
        seed: Long,
        rng: DeterministicRng,
        generatorVersion: Int,
        weights: DifficultyWeights,
    ): ConstructionResult? {
        val densityRange = params.maxDensity - params.minDensity
        val floorDensity = params.minDensity + densityRange * TARGET_DENSITY_FLOOR_OFFSET
        val lowDensity = floorDensity.coerceAtMost(params.maxDensity)
        val targetDensity = lowDensity + (params.maxDensity - lowDensity) * rng.nextDouble().toFloat()
        val targetOccupied = ceil((cellCount.toFloat() * targetDensity).toDouble()).toInt()
        val maxConsecutiveFails = MAX_CONSECUTIVE_FAILS
        var consecutiveFails = 0

        while (shouldContinuePlacing(targetOccupied, consecutiveFails, maxConsecutiveFails)) {
            val remainingArrowsNeeded = (params.minArrows - placedArrows.size).coerceAtLeast(1)
            val remainingCellBudget = (targetOccupied - occupiedCells).coerceAtLeast(params.minArrowLen)
            val targetL = pickArrowLength(rng, remainingArrowsNeeded, remainingCellBudget)
            val arrow = tryPlaceOneArrow(rng, targetL)
            if (arrow != null) {
                commitArrow(arrow)
                consecutiveFails = 0
            } else {
                consecutiveFails++
            }
        }

        if (placedArrows.size < params.minArrows) {
            return null
        }

        val count = placedArrows.size
        val idMapping = IntArray(count) { it }
        for (i in count - 1 downTo 1) {
            val j = rng.nextInt(i + 1)
            val tmp = idMapping[i]
            idMapping[i] = idMapping[j]
            idMapping[j] = tmp
        }

        val arrowsById = arrayOfNulls<Arrow>(count)
        for (placeIdx in 0 until count) {
            val assignedId = idMapping[placeIdx]
            val raw = placedArrows[placeIdx]
            val cells = List(raw.cells.size) { k -> Cell(raw.cells[k] % width, raw.cells[k] / width) }
            arrowsById[assignedId] = Arrow(id = assignedId, cells = cells, dir = raw.dir)
        }
        val finalArrows = List(count) { arrowsById[it]!! }
        val solutionOrder = List(count) { step -> idMapping[count - 1 - step] }

        val draftLevel =
            Level(
                id = id,
                seed = seed,
                width = width,
                height = height,
                arrows = finalArrows,
                meta = LevelMeta(0f, 0, 0, 0f, generatorVersion),
            )
        val metrics = DifficultyScorer.score(draftLevel, weights)
        val scoredLevel =
            draftLevel.copy(
                meta =
                    LevelMeta(
                        difficulty = metrics.difficulty,
                        chainDepth = metrics.chainDepth,
                        minFreeMoves = metrics.minFreeMoves,
                        avgFreeMoves = metrics.avgFreeMoves,
                        generatorVersion = generatorVersion,
                    ),
            )
        return ConstructionResult(level = scoredLevel, solutionOrder = solutionOrder)
    }

    private fun shouldContinuePlacing(
        targetOccupied: Int,
        consecutiveFails: Int,
        maxConsecutiveFails: Int,
    ): Boolean {
        if (placedArrows.size >= params.maxArrows || consecutiveFails >= maxConsecutiveFails) {
            return false
        }
        return occupiedCells < targetOccupied || placedArrows.size < params.minArrows
    }

    private fun pickArrowLength(
        rng: DeterministicRng,
        remainingArrowsNeeded: Int,
        remainingCellBudget: Int,
    ): Int {
        if (params.band == DifficultyBand.EXPERT) {
            val avgAllowance = remainingCellBudget / remainingArrowsNeeded
            if (avgAllowance <= params.minArrowLen) {
                return params.minArrowLen
            }
            val roll = rng.nextDouble()
            return when {
                roll < EXPERT_LEN2_PROB -> 2
                roll < EXPERT_LEN2_PROB + EXPERT_LEN3_PROB -> 3.coerceAtMost(params.maxArrowLen)
                else -> params.maxArrowLen
            }
        }
        val cap = (remainingCellBudget / remainingArrowsNeeded).coerceIn(params.minArrowLen, params.maxArrowLen)
        return rng.nextIntRange(params.minArrowLen, cap)
    }

    private fun tryPlaceOneArrow(
        rng: DeterministicRng,
        targetL: Int,
    ): RawArrow? {
        val start = sampleStartCell(rng)
        if (start < 0) {
            return null
        }
        val stamp = ++stampCounter
        walkFlat[0] = start
        candStamp[start] = stamp
        var len = 1
        var prevDir: Dir? = null
        var bestValidLen = 0
        var bestValidDir: Dir? = null

        while (len < targetL) {
            val cur = walkFlat[len - 1]
            val isFinalStep = len == targetL - 1
            val nextChoice = pickNextNeighbor(cur, prevDir, stamp, rng, preferClearRay = isFinalStep)
            if (nextChoice == null) {
                break
            }
            val (nextFlat, stepDir) = nextChoice
            walkFlat[len++] = nextFlat
            candStamp[nextFlat] = stamp
            prevDir = stepDir

            if (len >= params.minArrowLen && isRayClear(nextFlat, stepDir, stamp)) {
                bestValidLen = len
                bestValidDir = stepDir
            }
        }

        if (bestValidLen == len && bestValidDir != null) {
            return RawArrow(walkFlat.copyOf(len), bestValidDir)
        }
        // Final-cell head rescue: try 1 extra step if allowed and ray becomes clear
        if (len < params.maxArrowLen && len >= params.minArrowLen - 1) {
            val cur = walkFlat[len - 1]
            val rescue = pickClearRayNeighbor(cur, stamp, rng)
            if (rescue != null) {
                walkFlat[len++] = rescue.first
                return RawArrow(walkFlat.copyOf(len), rescue.second)
            }
        }
        if (bestValidLen >= params.minArrowLen && bestValidDir != null) {
            return RawArrow(walkFlat.copyOf(bestValidLen), bestValidDir)
        }
        return null
    }

    private fun sampleStartCell(rng: DeterministicRng): Int {
        if (emptyCount <= 0) {
            return -1
        }
        val probes = minOf(START_PROBES, emptyCount)
        var bestCell = -1
        var bestWeight = -1L
        var totalWeight = 0L
        val sampled = IntArray(probes)
        val weights = LongArray(probes)
        for (k in 0 until probes) {
            val cell = emptyCells[rng.nextInt(emptyCount)]
            val w = (1 + params.chainBias * inRayCount[cell]).toLong()
            sampled[k] = cell
            weights[k] = w
            totalWeight += w
            if (w > bestWeight) {
                bestWeight = w
                bestCell = cell
            }
        }
        var pick = (rng.nextDouble() * totalWeight.toDouble()).toLong().coerceIn(0L, totalWeight - 1L)
        for (k in 0 until probes) {
            if (pick < weights[k]) {
                return sampled[k]
            }
            pick -= weights[k]
        }
        return bestCell
    }

    private fun pickNextNeighbor(
        curFlat: Int,
        prevDir: Dir?,
        stamp: Int,
        rng: DeterministicRng,
        preferClearRay: Boolean,
    ): Pair<Int, Dir>? {
        val cx = curFlat % width
        val cy = curFlat / width
        var candidateCount = 0
        var clearCount = 0
        val candFlats = IntArray(DIR_COUNT)
        val candDirs = arrayOfNulls<Dir>(DIR_COUNT)
        val candWeights = DoubleArray(DIR_COUNT)
        val clearFlags = BooleanArray(DIR_COUNT)

        for (dir in Dir.entries) {
            val nx = cx + dir.dx
            val ny = cy + dir.dy
            val nFlat = ny * width + nx
            val validCell =
                nx in 0 until width &&
                    ny in 0 until height &&
                    grid[nFlat] == LevelValidator.EMPTY_CELL &&
                    candStamp[nFlat] != stamp
            if (validCell) {
                val turnWeight = computeTurnWeight(prevDir, dir)
                val chainWeight = 1.0 + STEP_CHAIN_WEIGHT * inRayCount[nFlat].toDouble()
                val clear = preferClearRay && isRayClear(nFlat, dir, stamp)
                candFlats[candidateCount] = nFlat
                candDirs[candidateCount] = dir
                candWeights[candidateCount] = turnWeight * chainWeight
                clearFlags[candidateCount] = clear
                if (clear) {
                    clearCount++
                }
                candidateCount++
            }
        }

        return if (candidateCount == 0) {
            null
        } else {
            sampleWeightedCandidate(
                candidateCount = candidateCount,
                useOnlyClear = preferClearRay && clearCount > 0,
                candFlats = candFlats,
                candDirs = candDirs,
                candWeights = candWeights,
                clearFlags = clearFlags,
                rng = rng,
            )
        }
    }

    private fun sampleWeightedCandidate(
        candidateCount: Int,
        useOnlyClear: Boolean,
        candFlats: IntArray,
        candDirs: Array<Dir?>,
        candWeights: DoubleArray,
        clearFlags: BooleanArray,
        rng: DeterministicRng,
    ): Pair<Int, Dir>? {
        var sumW = 0.0
        var lastIdx = -1
        for (i in 0 until candidateCount) {
            if (!useOnlyClear || clearFlags[i]) {
                sumW += candWeights[i]
                lastIdx = i
            }
        }
        var pick = rng.nextDouble() * sumW
        for (i in 0 until candidateCount) {
            if (!useOnlyClear || clearFlags[i]) {
                pick -= candWeights[i]
                if (pick <= 0.0) {
                    return candFlats[i] to candDirs[i]!!
                }
            }
        }
        return if (lastIdx >= 0) candFlats[lastIdx] to candDirs[lastIdx]!! else null
    }

    private fun pickClearRayNeighbor(
        curFlat: Int,
        stamp: Int,
        rng: DeterministicRng,
    ): Pair<Int, Dir>? {
        val cx = curFlat % width
        val cy = curFlat / width
        val validFlats = IntArray(DIR_COUNT)
        val validDirs = arrayOfNulls<Dir>(DIR_COUNT)
        var count = 0
        for (dir in Dir.entries) {
            val nx = cx + dir.dx
            val ny = cy + dir.dy
            if (nx !in 0 until width || ny !in 0 until height) {
                continue
            }
            val nFlat = ny * width + nx
            if (grid[nFlat] == LevelValidator.EMPTY_CELL &&
                candStamp[nFlat] != stamp &&
                isRayClear(nFlat, dir, stamp)
            ) {
                validFlats[count] = nFlat
                validDirs[count] = dir
                count++
            }
        }
        if (count == 0) {
            return null
        }
        val idx = rng.nextInt(count)
        return validFlats[idx] to validDirs[idx]!!
    }

    private fun computeTurnWeight(
        prevDir: Dir?,
        dir: Dir,
    ): Double =
        when {
            prevDir == null -> 1.0
            dir == prevDir -> (1f - params.pTurn).toDouble().coerceAtLeast(MIN_WEIGHT)
            dir == prevDir.opposite() -> MIN_WEIGHT
            else -> (params.pTurn * HALF_TURN_SPLIT).toDouble().coerceAtLeast(MIN_WEIGHT)
        }

    /**
     * Checks that the escape ray from `head + dir` to the board border contains NEITHER
     * any already-placed arrow (`grid[flat] != EMPTY`) NOR any cell of the candidate arrow
     * itself (`candStamp[flat] == stamp`), preventing self-blocking curled arrows.
     */
    private fun isRayClear(
        headFlat: Int,
        dir: Dir,
        stamp: Int,
    ): Boolean {
        var cx = (headFlat % width) + dir.dx
        var cy = (headFlat / width) + dir.dy
        while (cx in 0 until width && cy in 0 until height) {
            val flat = cy * width + cx
            if (grid[flat] != LevelValidator.EMPTY_CELL || candStamp[flat] == stamp) {
                return false
            }
            cx += dir.dx
            cy += dir.dy
        }
        return true
    }

    private fun commitArrow(raw: RawArrow) {
        val placeIdx = placedArrows.size
        placedArrows.add(raw)
        for (flat in raw.cells) {
            grid[flat] = placeIdx
            occupiedCells++
            val pos = emptyPos[flat]
            val lastIdx = --emptyCount
            val swapCell = emptyCells[lastIdx]
            emptyCells[pos] = swapCell
            emptyPos[swapCell] = pos
        }
        val headFlat = raw.cells.last()
        var cx = (headFlat % width) + raw.dir.dx
        var cy = (headFlat / width) + raw.dir.dy
        while (cx in 0 until width && cy in 0 until height) {
            inRayCount[cy * width + cx]++
            cx += raw.dir.dx
            cy += raw.dir.dy
        }
    }

    companion object {
        private const val DIR_COUNT: Int = 4
        private const val MAX_CONSECUTIVE_FAILS: Int = 80
        private const val START_PROBES: Int = 12
        private const val TARGET_DENSITY_FLOOR_OFFSET: Float = 0.25f
        private const val STEP_CHAIN_WEIGHT: Double = 0.75
        private const val HALF_TURN_SPLIT: Float = 0.5f
        private const val MIN_WEIGHT: Double = 0.05
        private const val EXPERT_LEN2_PROB: Double = 0.55
        private const val EXPERT_LEN3_PROB: Double = 0.35

        fun chooseBoardSize(
            params: BandParameters,
            targetD: Float,
            rng: DeterministicRng,
        ): Int {
            if (params.minSize == params.maxSize) {
                return params.minSize
            }
            val dSpan = (params.targetMaxD - params.targetMinD).coerceAtLeast(1f)
            val norm = ((targetD - params.targetMinD) / dSpan).coerceIn(0f, 1f)
            val sizeSpan = params.maxSize - params.minSize
            val base = params.minSize + (sizeSpan.toFloat() * norm).roundToInt()
            val jitter = rng.nextIntRange(-1, 1)
            return (base + jitter).coerceIn(params.minSize, params.maxSize)
        }
    }
}
