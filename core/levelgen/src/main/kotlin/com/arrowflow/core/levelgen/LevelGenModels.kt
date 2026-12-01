package com.arrowflow.core.levelgen

import com.arrowflow.core.engine.Level
import kotlinx.serialization.Serializable

/**
 * Campaign progression difficulty bands.
 */
@Serializable
public enum class DifficultyBand {
    TUTORIAL,
    EASY,
    MEDIUM,
    HARD,
    EXPERT,
}

/**
 * Relative feature weights used by [DifficultyScorer] to compute difficulty `D in [0, 100]`.
 *
 * Defaults match Master Build Spec §5.3 (`0.30, 0.20, 0.10, 0.15, 0.15, 0.10`).
 */
public data class DifficultyWeights(
    public val chainDepth: Float = DEFAULT_CHAIN_DEPTH,
    public val minFreeMoves: Float = DEFAULT_MIN_FREE_MOVES,
    public val avgFreeMoves: Float = DEFAULT_AVG_FREE_MOVES,
    public val trapScore: Float = DEFAULT_TRAP_SCORE,
    public val arrowCount: Float = DEFAULT_ARROW_COUNT,
    public val density: Float = DEFAULT_DENSITY,
) {
    public companion object {
        private const val DEFAULT_CHAIN_DEPTH: Float = 0.30f
        private const val DEFAULT_MIN_FREE_MOVES: Float = 0.20f
        private const val DEFAULT_AVG_FREE_MOVES: Float = 0.10f
        private const val DEFAULT_TRAP_SCORE: Float = 0.15f
        private const val DEFAULT_ARROW_COUNT: Float = 0.15f
        private const val DEFAULT_DENSITY: Float = 0.10f
    }
}

/**
 * Configuration for deterministic level generation.
 *
 * @property weights Feature weights used to score candidate boards.
 * @property generatorVersion Version number stamped into generated [Level.meta].
 */
public data class GeneratorConfig(
    public val weights: DifficultyWeights = DifficultyWeights(),
    public val generatorVersion: Int = 1,
)

/**
 * Output of [LevelGenerator] pairing a validated [Level] with its verified 0-mistake [solutionOrder].
 *
 * @property level Generated and validated puzzle level.
 * @property solutionOrder Arrow IDs in a verified 0-mistake escape order.
 * @property band Difficulty band targeted by the generator.
 */
public data class GeneratedLevel(
    public val level: Level,
    public val solutionOrder: List<Int>,
    public val band: DifficultyBand,
)

/**
 * Structural and difficulty metrics computed by [DifficultyScorer].
 */
public data class DifficultyMetrics(
    public val difficulty: Float,
    public val chainDepth: Int,
    public val minFreeMoves: Int,
    public val avgFreeMoves: Float,
    public val trapScore: Float,
    public val solutionCountLog2: Float,
    public val density: Float,
)

/**
 * Single baked campaign level stored in the offline level pack resource.
 */
@Serializable
public data class BakedLevelEntry(
    public val levelIndex: Int,
    public val band: DifficultyBand,
    public val level: Level,
    public val solutionOrder: List<Int>,
)

/**
 * Root serializable container for offline baked campaign levels (`1..100`).
 */
@Serializable
public data class BakedLevelPack(
    public val schemaVersion: Int = 1,
    public val generatorVersion: Int = 1,
    public val entries: List<BakedLevelEntry>,
)
