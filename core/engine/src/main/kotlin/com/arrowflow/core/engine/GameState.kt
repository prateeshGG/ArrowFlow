package com.arrowflow.core.engine

/**
 * Mutable single-session state machine for playing an ArrowFlow [Level].
 *
 * Maintains an `IntArray` occupancy grid for O(max(W, H)) escape-ray checks and a
 * precomputed dependency graph so [removable] queries stay O(1) snapshot copies and
 * removal/undo updates touch only dependent arrows.
 *
 * @property level Validated puzzle level being played.
 * @property initialLives Starting number of lives (must be `> 0`, defaults to [DEFAULT_LIVES]).
 */
public class GameState(
    public val level: Level,
    public val initialLives: Int = DEFAULT_LIVES,
) {
    /** Remaining lives (`0` when lost). */
    public var lives: Int = initialLives
        private set

    /** Total number of blocked-tap mistakes made in this session. */
    public var mistakes: Int = 0
        private set

    /** Number of arrows currently removed from the board. */
    public var moves: Int = 0
        private set

    private val width: Int = level.width
    private val height: Int = level.height
    private val arrows: List<Arrow> = level.arrows
    private val grid: IntArray
    private val idToIndex: HashMap<Int, Int>
    private val removed: BooleanArray
    private var removedCount: Int = 0
    private val undoStack: ArrayDeque<Int> = ArrayDeque()
    private val dependents: Array<IntArray>
    private val activeBlockersCount: IntArray
    private val removableIds: LinkedHashSet<Int> = LinkedHashSet()

    /** Number of arrows still remaining on the board. */
    public val remainingArrowCount: Int
        get() = arrows.size - removedCount

    init {
        require(initialLives > 0) { "initialLives must be > 0, was $initialLives" }
        LevelValidator.requireValid(level)

        val arrowCount = arrows.size
        grid = IntArray(width * height) { LevelValidator.EMPTY_CELL }
        idToIndex = HashMap(arrowCount)
        removed = BooleanArray(arrowCount)
        activeBlockersCount = IntArray(arrowCount)

        arrows.forEachIndexed { idx, arrow ->
            idToIndex[arrow.id] = idx
            for (cell in arrow.cells) {
                grid[cell.y * width + cell.x] = arrow.id
            }
        }

        val dependentLists = Array(arrowCount) { mutableListOf<Int>() }
        arrows.forEachIndexed { idx, arrow ->
            val blockers = collectDistinctBlockers(arrow)
            activeBlockersCount[idx] = blockers.size
            for (blockerIdx in blockers) {
                dependentLists[blockerIdx].add(idx)
            }
            if (blockers.isEmpty()) {
                removableIds.add(arrow.id)
            }
        }
        dependents = Array(arrowCount) { idx -> dependentLists[idx].toIntArray() }
    }

    /**
     * Taps the arrow with [arrowId] and advances game state according to escape-ray rules.
     *
     * - If the game is already won or lost, or [arrowId] is unknown or already removed,
     *   returns [MoveResult.Invalid] with no state changes.
     * - If the ray from `head + dir` to the board edge is clear, removes all cells of the
     *   arrow, increments [moves], updates [removable], and returns [MoveResult.Escaped].
     * - If the ray hits an occupied cell, decrements [lives] (clamped at `0`), increments
     *   [mistakes], leaves [moves] unchanged, and returns [MoveResult.Blocked] with the
     *   first obstructing arrow's ID.
     */
    public fun tap(arrowId: Int): MoveResult {
        if (isWon() || isLost()) {
            return MoveResult.Invalid
        }
        val idx = idToIndex[arrowId] ?: return MoveResult.Invalid
        if (removed[idx]) {
            return MoveResult.Invalid
        }

        val blockerId = scanFirstBlocker(arrows[idx])
        if (blockerId != LevelValidator.EMPTY_CELL) {
            lives = (lives - 1).coerceAtLeast(0)
            mistakes++
            return MoveResult.Blocked(by = blockerId)
        }

        removeArrow(idx)
        moves++
        return MoveResult.Escaped
    }

    /**
     * Returns an immutable set of IDs of all arrows currently on the board whose escape
     * ray is unobstructed.
     */
    public fun removable(): Set<Int> = removableIds.toSet()

    /** Returns `true` when every arrow in [level] has been removed. */
    public fun isWon(): Boolean = removedCount == arrows.size

    /** Returns `true` when [lives] has reached `0` before the board was cleared. */
    public fun isLost(): Boolean = lives <= 0 && !isWon()

    /**
     * Reverts the most recent successful arrow removal.
     *
     * Restores all cells of the last removed arrow to the board, updates dependency counts
     * and [removable], and decrements [moves]. Does **NOT** refund lost [lives] or
     * decrement [mistakes].
     *
     * @return `true` if a move was undone, or `false` if the game is won, lost, or has no
     *   moves to undo.
     */
    public fun undo(): Boolean {
        if (isWon() || isLost() || undoStack.isEmpty()) {
            return false
        }

        val arrowId = undoStack.removeLast()
        val idx = idToIndex.getValue(arrowId)
        val arrow = arrows[idx]

        for (cell in arrow.cells) {
            grid[cell.y * width + cell.x] = arrowId
        }
        removed[idx] = false
        removedCount--

        for (depIdx in dependents[idx]) {
            if (activeBlockersCount[depIdx] == 0) {
                removableIds.remove(arrows[depIdx].id)
            }
            activeBlockersCount[depIdx]++
        }
        if (activeBlockersCount[idx] == 0) {
            removableIds.add(arrowId)
        }
        moves--
        return true
    }

    /**
     * Grants one extra life when the player has lost (`lives == 0` and `!isWon()`).
     *
     * @return `true` if life was restored to `1`, or `false` if not eligible.
     */
    public fun grantExtraLife(hearts: Int = 1): Boolean {
        if (isWon() || lives != 0) {
            return false
        }
        lives = hearts.coerceAtLeast(1)
        return true
    }

    /**
     * Computes the earned star rating (`0` if not won, `3` for `0` mistakes,
     * `2` for `1` mistake, `1` for `2+` mistakes).
     */
    public fun stars(): Int {
        if (!isWon()) {
            return 0
        }
        return when (mistakes) {
            0 -> STARS_PERFECT
            1 -> STARS_ONE_MISTAKE
            else -> STARS_MIN
        }
    }

    /** Captures a serializable [GameSnapshot] representing the current state. */
    public fun snapshot(): GameSnapshot =
        GameSnapshot(
            levelId = level.id,
            initialLives = initialLives,
            lives = lives,
            mistakes = mistakes,
            moves = moves,
            removedArrowIds = undoStack.toList(),
        )

    private fun collectDistinctBlockers(arrow: Arrow): LinkedHashSet<Int> {
        val blockers = LinkedHashSet<Int>()
        var cx = arrow.head.x + arrow.dir.dx
        var cy = arrow.head.y + arrow.dir.dy
        while (cx in 0 until width && cy in 0 until height) {
            val occupantId = grid[cy * width + cx]
            if (occupantId != LevelValidator.EMPTY_CELL) {
                blockers.add(idToIndex.getValue(occupantId))
            }
            cx += arrow.dir.dx
            cy += arrow.dir.dy
        }
        return blockers
    }

    private fun scanFirstBlocker(arrow: Arrow): Int {
        var cx = arrow.head.x + arrow.dir.dx
        var cy = arrow.head.y + arrow.dir.dy
        while (cx in 0 until width && cy in 0 until height) {
            val occupantId = grid[cy * width + cx]
            if (occupantId != LevelValidator.EMPTY_CELL) {
                return occupantId
            }
            cx += arrow.dir.dx
            cy += arrow.dir.dy
        }
        return LevelValidator.EMPTY_CELL
    }

    private fun removeArrow(idx: Int) {
        val arrow = arrows[idx]
        for (cell in arrow.cells) {
            grid[cell.y * width + cell.x] = LevelValidator.EMPTY_CELL
        }
        removed[idx] = true
        removedCount++
        undoStack.addLast(arrow.id)
        removableIds.remove(arrow.id)

        for (depIdx in dependents[idx]) {
            activeBlockersCount[depIdx]--
            if (!removed[depIdx] && activeBlockersCount[depIdx] == 0) {
                removableIds.add(arrows[depIdx].id)
            }
        }
    }

    public companion object {
        /** Default starting lives for a puzzle session. */
        public const val DEFAULT_LIVES: Int = 3

        /** Star rating awarded for winning with zero mistakes. */
        public const val STARS_PERFECT: Int = 3

        /** Star rating awarded for winning with exactly one mistake. */
        public const val STARS_ONE_MISTAKE: Int = 2

        /** Minimum star rating awarded for winning with two or more mistakes. */
        public const val STARS_MIN: Int = 1

        /**
         * Restores a [GameState] from a previously captured [GameSnapshot].
         *
         * Validates that [snapshot] matches [level], has non-negative and consistent life/mistake
         * counters (`lives <= initialLives`, `mistakes >= initialLives - lives`, and not won with
         * zero lives), satisfies `snapshot.moves == snapshot.removedArrowIds.size`, and replays
         * unique valid arrow IDs that are each removable at the time of removal.
         */
        public fun fromSnapshot(
            level: Level,
            snapshot: GameSnapshot,
        ): GameState {
            require(snapshot.levelId == level.id) {
                "Snapshot levelId '${snapshot.levelId}' does not match level '${level.id}'"
            }
            require(snapshot.initialLives > 0) {
                "Snapshot initialLives must be > 0, was ${snapshot.initialLives}"
            }
            require(snapshot.lives >= 0 && snapshot.mistakes >= 0 && snapshot.moves >= 0) {
                "Snapshot counters must be non-negative: " +
                    "lives=${snapshot.lives}, mistakes=${snapshot.mistakes}, moves=${snapshot.moves}"
            }
            require(snapshot.lives <= snapshot.initialLives) {
                "Snapshot lives (${snapshot.lives}) must not exceed initialLives (${snapshot.initialLives})"
            }
            require(snapshot.mistakes >= snapshot.initialLives - snapshot.lives) {
                "Snapshot mistakes (${snapshot.mistakes}) cannot be less than lost lives " +
                    "(${snapshot.initialLives - snapshot.lives})"
            }
            require(snapshot.moves == snapshot.removedArrowIds.size) {
                "Snapshot moves (${snapshot.moves}) must equal removedArrowIds.size (${snapshot.removedArrowIds.size})"
            }
            require(!(snapshot.removedArrowIds.size == level.arrows.size && snapshot.lives == 0)) {
                "Snapshot cannot represent a won board with 0 lives"
            }

            val state = GameState(level = level, initialLives = snapshot.initialLives)
            val seen = HashSet<Int>(snapshot.removedArrowIds.size)
            for (arrowId in snapshot.removedArrowIds) {
                val idx = state.idToIndex[arrowId]
                require(idx != null) { "Snapshot contains unknown arrowId $arrowId" }
                require(seen.add(arrowId)) { "Snapshot contains duplicate arrowId $arrowId" }
                require(state.activeBlockersCount[idx] == 0 && arrowId in state.removableIds) {
                    "Snapshot arrowId $arrowId is blocked and cannot be removed at this step"
                }
                state.removeArrow(idx)
            }
            state.lives = snapshot.lives
            state.mistakes = snapshot.mistakes
            state.moves = snapshot.moves
            return state
        }
    }
}
