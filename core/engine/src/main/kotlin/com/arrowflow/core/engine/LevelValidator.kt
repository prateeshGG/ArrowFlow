package com.arrowflow.core.engine

/**
 * Result of validating a [Level] definition via [LevelValidator.validate].
 *
 * @property isValid `true` when [errors] is empty and the level satisfies all invariants.
 * @property errors Human-readable descriptions of any violated invariants.
 */
public data class LevelValidationResult(
    public val isValid: Boolean,
    public val errors: List<String>,
)

/**
 * Validates structural and geometric invariants of a [Level].
 *
 * Enforces positive grid bounds without integer overflow, non-negative unique arrow IDs,
 * minimum arrow lengths, contiguous orthogonal cell paths, head direction alignment,
 * and zero self- or cross-arrow cell overlaps.
 */
public object LevelValidator {
    /** Sentinel value representing an unoccupied grid cell in the occupancy array. */
    public const val EMPTY_CELL: Int = -1

    /**
     * Validates [level] against all structural and geometric rules.
     *
     * @param level The level to validate.
     * @param minArrowLength Minimum required number of cells per arrow (`>= 1`).
     * @return A [LevelValidationResult] containing any discovered violations.
     */
    public fun validate(
        level: Level,
        minArrowLength: Int = 1,
    ): LevelValidationResult {
        require(minArrowLength >= 1) { "minArrowLength must be >= 1, was $minArrowLength" }

        val errors = mutableListOf<String>()
        if (level.width <= 0) {
            errors += "Level width must be > 0, was ${level.width}"
        }
        if (level.height <= 0) {
            errors += "Level height must be > 0, was ${level.height}"
        }
        val cellCount = level.width.toLong() * level.height.toLong()
        if (level.width > 0 && level.height > 0 && cellCount > Int.MAX_VALUE) {
            errors += "Level dimensions ${level.width}x${level.height} exceed Int.MAX_VALUE cells"
        }
        if (level.arrows.isEmpty()) {
            errors += "Level must contain at least one arrow"
        }
        if (errors.isNotEmpty()) {
            return LevelValidationResult(isValid = false, errors = errors)
        }

        val grid = IntArray(cellCount.toInt()) { EMPTY_CELL }
        val seenIds = HashSet<Int>(level.arrows.size)
        level.arrows.forEachIndexed { arrowIndex, arrow ->
            validateArrow(
                arrow = arrow,
                arrowIndex = arrowIndex,
                level = level,
                minArrowLength = minArrowLength,
                grid = grid,
                seenIds = seenIds,
                errors = errors,
            )
        }
        return LevelValidationResult(isValid = errors.isEmpty(), errors = errors)
    }

    /** Returns `true` if [level] satisfies [validate] with [minArrowLength]. */
    public fun isValid(
        level: Level,
        minArrowLength: Int = 1,
    ): Boolean = validate(level, minArrowLength).isValid

    /**
     * Asserts that [level] is valid, throwing [IllegalArgumentException] with details otherwise.
     */
    public fun requireValid(
        level: Level,
        minArrowLength: Int = 1,
    ) {
        val result = validate(level, minArrowLength)
        require(result.isValid) {
            "Invalid level '${level.id}': ${result.errors.joinToString(separator = "; ")}"
        }
    }

    private fun validateArrow(
        arrow: Arrow,
        arrowIndex: Int,
        level: Level,
        minArrowLength: Int,
        grid: IntArray,
        seenIds: MutableSet<Int>,
        errors: MutableList<String>,
    ) {
        if (arrow.id < 0) {
            errors += "Arrow id ${arrow.id} must be >= 0"
        }
        if (!seenIds.add(arrow.id)) {
            errors += "Duplicate arrow id ${arrow.id}"
        }
        if (arrow.cells.size < minArrowLength) {
            errors += "Arrow ${arrow.id} has ${arrow.cells.size} cells; minimum is $minArrowLength"
        }
        validateArrowCells(arrow, arrowIndex, level, grid, errors)
        if (arrow.cells.size >= 2) {
            val prev = arrow.cells[arrow.cells.size - 2]
            val last = arrow.cells.last()
            val headDir = Dir.fromDelta(last.x - prev.x, last.y - prev.y)
            if (headDir != null && headDir != arrow.dir) {
                errors += "Arrow ${arrow.id} dir ${arrow.dir} does not match head segment $headDir"
            }
        }
    }

    private fun validateArrowCells(
        arrow: Arrow,
        arrowIndex: Int,
        level: Level,
        grid: IntArray,
        errors: MutableList<String>,
    ) {
        arrow.cells.forEachIndexed { cellIndex, cell ->
            val inBounds = cell.x in 0 until level.width && cell.y in 0 until level.height
            if (!inBounds) {
                errors += "Arrow ${arrow.id} cell (${cell.x}, ${cell.y}) out of bounds ${level.width}x${level.height}"
            } else {
                val flatIdx = cell.y * level.width + cell.x
                val existing = grid[flatIdx]
                if (existing == EMPTY_CELL) {
                    grid[flatIdx] = arrowIndex
                } else if (existing == arrowIndex) {
                    errors += "Arrow ${arrow.id} overlaps itself at (${cell.x}, ${cell.y})"
                } else {
                    val otherId = level.arrows[existing].id
                    errors += "Arrow ${arrow.id} overlaps arrow $otherId at (${cell.x}, ${cell.y})"
                }
            }
            if (cellIndex > 0) {
                val prev = arrow.cells[cellIndex - 1]
                if (Dir.fromDelta(cell.x - prev.x, cell.y - prev.y) == null) {
                    errors += "Arrow ${arrow.id} step (${prev.x}, ${prev.y}) -> (${cell.x}, ${cell.y}) " +
                        "is not a unit orthogonal step"
                }
            }
        }
    }
}
