package com.arrowflow.core.levelgen

import com.arrowflow.core.engine.Arrow
import com.arrowflow.core.engine.Level
import com.arrowflow.core.engine.LevelValidator
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min

/**
 * Evaluates structural dependency-graph metrics and calibrated difficulty `D in [0, 100]`
 * for a validated puzzle [Level].
 */
public object DifficultyScorer {
    private const val MONTE_CARLO_SAMPLES: Int = 8
    private const val TAIL_CUTOFF_DIVISOR: Int = 4
    private const val TAIL_CUTOFF_MAX: Int = 3
    private const val MIN_COUNT_LOG_BASE: Float = 3f
    private const val MAX_COUNT_LOG_SPAN: Float = 45f
    private const val CHAIN_NORM_SPAN: Float = 10f
    private const val FREE_RATIO_CAP: Float = 0.60f
    private const val TRAP_NORM_SPAN: Float = 1.0f
    private const val DENSITY_MIN_BASE: Float = 0.30f
    private const val DENSITY_SPAN: Float = 0.45f
    private const val BAIT_MIN_GAP: Int = 1
    private const val BAIT_EXTRA_GAP_MAX: Int = 4
    private const val BAIT_BASE_SCORE: Float = 0.45f
    private const val BAIT_GAP_BONUS: Float = 0.25f
    private const val BAIT_MIN_CROSSINGS: Int = 2
    private const val BAIT_CROSSING_WEIGHT: Float = 0.35f
    private const val SCORE_SCALE: Float = 100f
    private const val LOG2_BASE: Double = 2.0

    /**
     * Computes [DifficultyMetrics] for [level] using [weights].
     *
     * Builds the blocking DAG (`A -> B` means `A` is blocked by `B`), computes longest
     * `chainDepth`, tail-excluded `minFreeMoves`, `avgFreeMoves`, `trapScore`,
     * Monte-Carlo `solutionCountLog2`, `density`, and difficulty `D in [0, 100]`.
     */
    public fun score(
        level: Level,
        weights: DifficultyWeights = DifficultyWeights(),
    ): DifficultyMetrics {
        val arrows = level.arrows
        val n = arrows.size
        if (n == 0) {
            return DifficultyMetrics(0f, 0, 0, 0f, 0f, 0f, 0f)
        }
        val width = level.width
        val height = level.height
        val idToIndex = HashMap<Int, Int>(n)
        val grid = IntArray(width * height) { LevelValidator.EMPTY_CELL }
        var occupied = 0
        arrows.forEachIndexed { idx, arrow ->
            idToIndex[arrow.id] = idx
            for (cell in arrow.cells) {
                grid[cell.y * width + cell.x] = idx
                occupied++
            }
        }
        val density = occupied.toFloat() / (width * height).toFloat()
        val dag = buildDag(arrows, width, height, grid)
        val chainDepth = computeChainDepth(dag.blockers, dag.dependents)
        val trapScore = computeTrapScore(arrows, width, height, grid, dag.blockers)
        val simStats = simulateDeterministicSolve(arrows, dag.blockers, dag.dependents)
        val solutionLog2 = estimateSolutionCountLog2(level.seed, arrows, dag.blockers, dag.dependents)
        val difficulty =
            combineScore(
                chainDepth = chainDepth,
                minFreeMoves = simStats.minFreeMoves,
                avgFreeMoves = simStats.avgFreeMoves,
                trapScore = trapScore,
                arrowCount = n,
                density = density,
                weights = weights,
            )
        return DifficultyMetrics(
            difficulty = difficulty,
            chainDepth = chainDepth,
            minFreeMoves = simStats.minFreeMoves,
            avgFreeMoves = simStats.avgFreeMoves,
            trapScore = trapScore,
            solutionCountLog2 = solutionLog2,
            density = density,
        )
    }

    private data class DagData(
        val blockers: Array<IntArray>,
        val dependents: Array<IntArray>,
    )

    private data class SolveSimStats(
        val minFreeMoves: Int,
        val avgFreeMoves: Float,
    )

    private fun buildDag(
        arrows: List<Arrow>,
        width: Int,
        height: Int,
        grid: IntArray,
    ): DagData {
        val n = arrows.size
        val dependentLists = Array(n) { ArrayList<Int>() }
        val blockers =
            Array(n) { idx ->
                val arrow = arrows[idx]
                val seen = LinkedHashSet<Int>()
                var cx = arrow.head.x + arrow.dir.dx
                var cy = arrow.head.y + arrow.dir.dy
                while (cx in 0 until width && cy in 0 until height) {
                    val occ = grid[cy * width + cx]
                    if (occ != LevelValidator.EMPTY_CELL && seen.add(occ)) {
                        dependentLists[occ].add(idx)
                    }
                    cx += arrow.dir.dx
                    cy += arrow.dir.dy
                }
                seen.toIntArray()
            }
        val dependents = Array(n) { idx -> dependentLists[idx].toIntArray() }
        return DagData(blockers = blockers, dependents = dependents)
    }

    private fun computeChainDepth(
        blockers: Array<IntArray>,
        dependents: Array<IntArray>,
    ): Int {
        val n = blockers.size
        val remaining = IntArray(n) { blockers[it].size }
        val depth = IntArray(n) { 1 }
        val queue = IntArray(n)
        var head = 0
        var tail = 0
        for (i in 0 until n) {
            if (remaining[i] == 0) {
                queue[tail++] = i
            }
        }
        var maxDepth = 1
        while (head < tail) {
            val u = queue[head++]
            val nextDepth = depth[u] + 1
            for (dep in dependents[u]) {
                if (nextDepth > depth[dep]) {
                    depth[dep] = nextDepth
                    if (nextDepth > maxDepth) {
                        maxDepth = nextDepth
                    }
                }
                remaining[dep]--
                if (remaining[dep] == 0) {
                    queue[tail++] = dep
                }
            }
        }
        return maxDepth
    }

    private fun computeTrapScore(
        arrows: List<Arrow>,
        width: Int,
        height: Int,
        grid: IntArray,
        blockers: Array<IntArray>,
    ): Float {
        var sum = 0f
        for (idx in arrows.indices) {
            val blockerCount = blockers[idx].size
            if (blockerCount == 0) {
                continue
            }
            val arrow = arrows[idx]
            var gap = 0
            var cx = arrow.head.x + arrow.dir.dx
            var cy = arrow.head.y + arrow.dir.dy
            while (cx in 0 until width && cy in 0 until height && grid[cy * width + cx] == LevelValidator.EMPTY_CELL) {
                gap++
                cx += arrow.dir.dx
                cy += arrow.dir.dy
            }
            var bait = 0f
            if (gap >= BAIT_MIN_GAP) {
                bait += BAIT_BASE_SCORE + BAIT_GAP_BONUS * min(gap - BAIT_MIN_GAP, BAIT_EXTRA_GAP_MAX).toFloat()
            }
            if (blockerCount >= BAIT_MIN_CROSSINGS) {
                bait += BAIT_CROSSING_WEIGHT * (blockerCount - (BAIT_MIN_CROSSINGS - 1)).toFloat()
            }
            sum += bait
        }
        return sum / arrows.size.toFloat()
    }

    private fun simulateDeterministicSolve(
        arrows: List<Arrow>,
        blockers: Array<IntArray>,
        dependents: Array<IntArray>,
    ): SolveSimStats {
        val n = arrows.size
        val tailCutoff = min(TAIL_CUTOFF_MAX, max(1, n / TAIL_CUTOFF_DIVISOR))
        val remBlockers = IntArray(n) { blockers[it].size }
        val removed = BooleanArray(n)
        var freeCount = 0
        for (i in 0 until n) {
            if (remBlockers[i] == 0) {
                freeCount++
            }
        }
        var minFree = Int.MAX_VALUE
        var sumFree = 0L
        var remaining = n
        while (remaining > 0) {
            if (remaining > tailCutoff && freeCount < minFree) {
                minFree = freeCount
            }
            sumFree += freeCount.toLong()
            val chosen = pickSmallestIdFree(arrows, removed, remBlockers)
            if (chosen < 0) {
                break
            }
            removed[chosen] = true
            remaining--
            freeCount--
            for (dep in dependents[chosen]) {
                remBlockers[dep]--
                if (!removed[dep] && remBlockers[dep] == 0) {
                    freeCount++
                }
            }
        }
        val safeMin = if (minFree == Int.MAX_VALUE) max(1, freeCount) else minFree
        return SolveSimStats(minFreeMoves = safeMin, avgFreeMoves = sumFree.toFloat() / n.toFloat())
    }

    private fun pickSmallestIdFree(
        arrows: List<Arrow>,
        removed: BooleanArray,
        remBlockers: IntArray,
    ): Int {
        var bestIdx = -1
        var bestId = Int.MAX_VALUE
        for (i in arrows.indices) {
            if (!removed[i] && remBlockers[i] == 0 && arrows[i].id < bestId) {
                bestId = arrows[i].id
                bestIdx = i
            }
        }
        return bestIdx
    }

    private fun estimateSolutionCountLog2(
        seed: Long,
        arrows: List<Arrow>,
        blockers: Array<IntArray>,
        dependents: Array<IntArray>,
    ): Float {
        val n = arrows.size
        val rng = SplitMix64(seed)
        val freeBuf = IntArray(n)
        val remBlockers = IntArray(n)
        var totalLog2 = 0.0
        repeat(MONTE_CARLO_SAMPLES) {
            for (i in 0 until n) {
                remBlockers[i] = blockers[i].size
            }
            var freeSize = 0
            for (i in 0 until n) {
                if (remBlockers[i] == 0) {
                    freeBuf[freeSize++] = i
                }
            }
            var sampleLog2 = 0.0
            var remaining = n
            while (remaining > 0 && freeSize > 0) {
                sampleLog2 += ln(freeSize.toDouble()) / ln(LOG2_BASE)
                val pickPos = rng.nextInt(freeSize)
                val chosen = freeBuf[pickPos]
                freeBuf[pickPos] = freeBuf[--freeSize]
                remaining--
                for (dep in dependents[chosen]) {
                    remBlockers[dep]--
                    if (remBlockers[dep] == 0) {
                        freeBuf[freeSize++] = dep
                    }
                }
            }
            totalLog2 += sampleLog2
        }
        return (totalLog2 / MONTE_CARLO_SAMPLES.toDouble()).toFloat()
    }

    private fun combineScore(
        chainDepth: Int,
        minFreeMoves: Int,
        avgFreeMoves: Float,
        trapScore: Float,
        arrowCount: Int,
        density: Float,
        weights: DifficultyWeights,
    ): Float {
        val countF = arrowCount.coerceAtLeast(1).toFloat()
        val nChain = ((chainDepth - 1f) / CHAIN_NORM_SPAN).coerceIn(0f, 1f)
        val minRatio = (minFreeMoves.toFloat() / countF).coerceIn(0f, 1f)
        val tightMin = (1f - minRatio / FREE_RATIO_CAP).coerceIn(0f, 1f)
        val avgRatio = (avgFreeMoves / countF).coerceIn(0f, 1f)
        val tightAvg = (1f - avgRatio / FREE_RATIO_CAP).coerceIn(0f, 1f)
        val nTrap = (trapScore / TRAP_NORM_SPAN).coerceIn(0f, 1f)
        val safeCount = arrowCount.coerceAtLeast(MIN_COUNT_LOG_BASE.toInt()).toFloat()
        val nCount = (ln(safeCount / MIN_COUNT_LOG_BASE) / ln(MAX_COUNT_LOG_SPAN)).coerceIn(0f, 1f)
        val nDensity = ((density - DENSITY_MIN_BASE) / DENSITY_SPAN).coerceIn(0f, 1f)
        val raw =
            weights.chainDepth * nChain +
                weights.minFreeMoves * tightMin +
                weights.avgFreeMoves * tightAvg +
                weights.trapScore * nTrap +
                weights.arrowCount * nCount +
                weights.density * nDensity
        return (SCORE_SCALE * raw).coerceIn(0f, SCORE_SCALE)
    }
}
