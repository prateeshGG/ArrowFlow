package com.arrowflow.core.engine

import kotlinx.serialization.Serializable

/**
 * Cardinal movement and arrow-head directions on the puzzle grid.
 *
 * The grid origin `(0, 0)` is the top-left cell, with [dx] increasing rightward
 * and [dy] increasing downward.
 *
 * @property dx Horizontal step per grid cell (`-1`, `0`, or `1`).
 * @property dy Vertical step per grid cell (`-1`, `0`, or `1`).
 */
@Serializable
public enum class Dir(
    public val dx: Int,
    public val dy: Int,
) {
    /** Points upward toward decreasing `y`. */
    UP(0, -1),

    /** Points downward toward increasing `y`. */
    DOWN(0, 1),

    /** Points leftward toward decreasing `x`. */
    LEFT(-1, 0),

    /** Points rightward toward increasing `x`. */
    RIGHT(1, 0),
    ;

    /** Returns the opposite cardinal direction. */
    public fun opposite(): Dir =
        when (this) {
            UP -> DOWN
            DOWN -> UP
            LEFT -> RIGHT
            RIGHT -> LEFT
        }

    public companion object {
        /**
         * Returns the unit cardinal [Dir] corresponding to `(dx, dy)`,
         * or `null` if `(dx, dy)` is not a single-cell orthogonal step.
         */
        public fun fromDelta(
            dx: Int,
            dy: Int,
        ): Dir? =
            when {
                dx == 0 && dy == -1 -> UP
                dx == 0 && dy == 1 -> DOWN
                dx == -1 && dy == 0 -> LEFT
                dx == 1 && dy == 0 -> RIGHT
                else -> null
            }
    }
}

/**
 * Zero-based coordinate on the puzzle board.
 *
 * @property x Column index in `0 until width` (left to right).
 * @property y Row index in `0 until height` (top to bottom).
 */
@Serializable
public data class Cell(
    public val x: Int,
    public val y: Int,
) {
    /** Returns the adjacent [Cell] one unit step in [dir]. */
    public fun step(dir: Dir): Cell = Cell(x + dir.dx, y + dir.dy)
}

/**
 * A single bent or straight arrow placed on the board.
 *
 * [cells] is ordered from [tail] (`cells.first()`) to [head] (`cells.last()`),
 * and [dir] is the escape direction from [head].
 *
 * @property id Unique non-negative arrow identifier.
 * @property cells Ordered orthogonal cell path from tail to head.
 * @property dir Escape direction of the arrow head.
 */
@Serializable
public data class Arrow(
    public val id: Int,
    public val cells: List<Cell>,
    public val dir: Dir,
) {
    /** Returns the tail cell (`cells.first()`). */
    public val tail: Cell
        get() = cells.first()

    /** Returns the head cell (`cells.last()`). */
    public val head: Cell
        get() = cells.last()
}

/**
 * Difficulty and generator metadata attached to a [Level].
 *
 * @property difficulty Calibrated difficulty score in `[0, 100]`.
 * @property chainDepth Longest blocking dependency chain depth.
 * @property minFreeMoves Minimum number of removable arrows observed along a solve.
 * @property avgFreeMoves Average number of removable arrows across solve steps.
 * @property generatorVersion Version identifier of the level generator or schema.
 */
@Serializable
public data class LevelMeta(
    public val difficulty: Float,
    public val chainDepth: Int,
    public val minFreeMoves: Int,
    public val avgFreeMoves: Float,
    public val generatorVersion: Int,
)

/**
 * Immutable definition of an ArrowFlow puzzle level.
 *
 * @property id Unique level identifier.
 * @property seed Deterministic seed used to generate the level.
 * @property width Number of columns on the grid (`> 0`).
 * @property height Number of rows on the grid (`> 0`).
 * @property arrows All arrows present in the initial board state.
 * @property meta Difficulty and provenance metadata.
 */
@Serializable
public data class Level(
    public val id: String,
    public val seed: Long,
    public val width: Int,
    public val height: Int,
    public val arrows: List<Arrow>,
    public val meta: LevelMeta,
)

/**
 * Outcome of tapping an arrow via [GameState.tap].
 */
@Serializable
public sealed interface MoveResult {
    /** The arrow's escape ray was clear and the arrow exited the board. */
    @Serializable
    public data object Escaped : MoveResult

    /**
     * The arrow's escape ray was obstructed by another arrow (or itself),
     * costing one life.
     *
     * @property by ID of the first arrow encountered along the escape ray.
     */
    @Serializable
    public data class Blocked(
        public val by: Int,
    ) : MoveResult

    /** The tap had no effect (unknown/removed arrow or terminal game state). */
    @Serializable
    public data object Invalid : MoveResult
}

/**
 * Recorded player tap used for deterministic replay verification.
 *
 * @property tMs Non-negative elapsed milliseconds since level start.
 * @property arrowId Identifier of the tapped arrow.
 */
@Serializable
public data class TapEvent(
    public val tMs: Long,
    public val arrowId: Int,
)

/**
 * Deterministic outcome produced by [ReplayValidator.replay].
 *
 * @property won Whether all arrows were removed.
 * @property lost Whether lives reached zero before winning.
 * @property moves Number of arrows currently removed from the board.
 * @property mistakes Number of blocked taps recorded.
 * @property stars Earned star rating (`0` if not won, otherwise `1..3`).
 * @property elapsedMs Elapsed milliseconds frozen at the terminal tap (`0` if empty).
 * @property replayHash Lowercase 64-character hex SHA-256 digest of the replay.
 */
@Serializable
public data class ReplayResult(
    public val won: Boolean,
    public val lost: Boolean,
    public val moves: Int,
    public val mistakes: Int,
    public val stars: Int,
    public val elapsedMs: Long,
    public val replayHash: String,
)

/**
 * Lightweight serializable snapshot of an in-progress or completed [GameState]
 * for process-death persistence and restoration.
 *
 * @property levelId Identifier of the [Level] this snapshot belongs to.
 * @property initialLives Starting life budget for the session.
 * @property lives Remaining lives.
 * @property mistakes Accumulated mistake count.
 * @property moves Number of currently removed arrows (equals `removedArrowIds.size`).
 * @property removedArrowIds Arrow IDs removed in chronological escape order.
 */
@Serializable
public data class GameSnapshot(
    public val levelId: String,
    public val initialLives: Int,
    public val lives: Int,
    public val mistakes: Int,
    public val moves: Int,
    public val removedArrowIds: List<Int>,
)
