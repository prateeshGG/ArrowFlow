package com.arrowflow.tools.levelbake

import com.arrowflow.core.engine.GameState
import com.arrowflow.core.engine.Level
import com.arrowflow.core.engine.LevelValidator
import com.arrowflow.core.engine.MoveResult
import com.arrowflow.core.engine.ReplayValidator
import com.arrowflow.core.engine.TapEvent

/**
 * Result of running an independent solver on a [Level].
 */
public data class SolveResult(
    public val solved: Boolean,
    public val steps: Int,
    public val mistakes: Int,
)

/**
 * Independent puzzle solver and solution verifier used by `tools/levelbake`.
 */
public object GreedySolver {
    private const val STEP_TIME_MS: Long = 200L

    /**
     * Solves [level] without consulting `solutionOrder` by greedily tapping the smallest-ID
     * currently removable arrow until the board is cleared or no removable arrows remain.
     */
    public fun solve(level: Level): SolveResult {
        LevelValidator.requireValid(level, minArrowLength = 2)
        val state = GameState(level)
        var steps = 0
        while (!state.isWon()) {
            val nextId = state.removable().minOrNull() ?: break
            val outcome = state.tap(nextId)
            if (outcome != MoveResult.Escaped) {
                return SolveResult(solved = false, steps = steps, mistakes = state.mistakes)
            }
            steps++
        }
        return SolveResult(solved = state.isWon(), steps = steps, mistakes = state.mistakes)
    }

    /**
     * Verifies via [ReplayValidator.replay] that [solutionOrder] clears [level] with
     * zero mistakes and exact move count.
     */
    public fun verifyStoredSolution(
        level: Level,
        solutionOrder: List<Int>,
    ): Boolean {
        if (solutionOrder.size != level.arrows.size) {
            return false
        }
        val events =
            solutionOrder.mapIndexed { idx, arrowId ->
                TapEvent(tMs = (idx + 1).toLong() * STEP_TIME_MS, arrowId = arrowId)
            }
        val replay = ReplayValidator.replay(level, events)
        return replay.won && !replay.lost && replay.mistakes == 0 && replay.moves == level.arrows.size
    }
}
