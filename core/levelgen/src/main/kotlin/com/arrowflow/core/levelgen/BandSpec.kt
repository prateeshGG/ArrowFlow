package com.arrowflow.core.levelgen

/**
 * Tuned generator and scorer envelope for a [DifficultyBand].
 */
internal data class BandParameters(
    val band: DifficultyBand,
    val minSize: Int,
    val maxSize: Int,
    val minArrows: Int,
    val maxArrows: Int,
    val minArrowLen: Int,
    val maxArrowLen: Int,
    val minDensity: Float,
    val maxDensity: Float,
    val pTurn: Float,
    val chainBias: Int,
    val targetMinD: Float,
    val targetMaxD: Float,
    val toleranceD: Float,
)

/**
 * Sawtooth campaign difficulty pacing across levels `1..N`.
 */
public object SawtoothCurve {
    public const val TUTORIAL_MAX_LEVEL: Int = 5
    public const val EASY_MAX_LEVEL: Int = 40
    public const val MEDIUM_MAX_LEVEL: Int = 150
    public const val HARD_MAX_LEVEL: Int = 400
    public const val BOSS_PERIOD: Int = 10
    public const val BREATHER_REMAINDER: Int = 5

    private const val BOSS_SPIKE_DELTA: Float = 7f
    private const val BREATHER_DIP_DELTA: Float = -6f
    private const val POST_BOSS_DIP_DELTA: Float = -3f
    private const val MIN_DIFFICULTY: Float = 0f
    private const val MAX_DIFFICULTY: Float = 100f

    private const val TUT_MIN_SIZE: Int = 4
    private const val TUT_MAX_SIZE: Int = 5
    private const val TUT_MIN_ARROWS: Int = 4
    private const val TUT_MAX_ARROWS: Int = 6
    private const val TUT_MAX_LEN: Int = 4
    private const val TUT_MIN_DENSITY: Float = 0.32f
    private const val TUT_MAX_DENSITY: Float = 0.65f
    private const val TUT_PTURN: Float = 0.20f
    private const val TUT_TARGET_MIN_D: Float = 5f
    private const val TUT_TARGET_MAX_D: Float = 20f
    private const val TUT_TOL_D: Float = 8f

    private const val EASY_MIN_SIZE: Int = 6
    private const val EASY_MAX_SIZE: Int = 8
    private const val EASY_MIN_ARROWS: Int = 6
    private const val EASY_MAX_ARROWS: Int = 20
    private const val EASY_MAX_LEN: Int = 5
    private const val EASY_MIN_DENSITY: Float = 0.55f
    private const val EASY_MAX_DENSITY: Float = 0.72f
    private const val EASY_PTURN: Float = 0.30f
    private const val EASY_TARGET_MIN_D: Float = 20f
    private const val EASY_TARGET_MAX_D: Float = 38f
    private const val EASY_TOL_D: Float = 6f

    private const val MED_MIN_SIZE: Int = 8
    private const val MED_MAX_SIZE: Int = 12
    private const val MED_MIN_ARROWS: Int = 18
    private const val MED_MAX_ARROWS: Int = 50
    private const val MED_MAX_LEN: Int = 5
    private const val MED_MIN_DENSITY: Float = 0.58f
    private const val MED_MAX_DENSITY: Float = 0.76f
    private const val MED_PTURN: Float = 0.42f
    private const val MED_TARGET_MIN_D: Float = 38f
    private const val MED_TARGET_MAX_D: Float = 58f
    private const val MED_TOL_D: Float = 6f

    private const val HARD_MIN_SIZE: Int = 13
    private const val HARD_MAX_SIZE: Int = 18
    private const val HARD_MIN_ARROWS: Int = 45
    private const val HARD_MAX_ARROWS: Int = 120
    private const val HARD_MAX_LEN: Int = 5
    private const val HARD_MIN_DENSITY: Float = 0.62f
    private const val HARD_MAX_DENSITY: Float = 0.80f
    private const val HARD_PTURN: Float = 0.50f
    private const val HARD_CHAIN_BIAS: Int = 8
    private const val HARD_TARGET_MIN_D: Float = 58f
    private const val HARD_TARGET_MAX_D: Float = 78f
    private const val HARD_TOL_D: Float = 6f

    private const val EXP_MIN_SIZE: Int = 20
    private const val EXP_MAX_SIZE: Int = 24
    private const val EXP_MIN_ARROWS: Int = 100
    private const val EXP_MAX_ARROWS: Int = 250
    private const val EXP_MAX_LEN: Int = 4
    private const val EXP_MIN_DENSITY: Float = 0.60f
    private const val EXP_MAX_DENSITY: Float = 0.80f
    private const val EXP_PTURN: Float = 0.55f
    private const val EXP_CHAIN_BIAS: Int = 6
    private const val EXP_TARGET_MIN_D: Float = 78f
    private const val EXP_TARGET_MAX_D: Float = 98f
    private const val EXP_TOL_D: Float = 8f
    private const val EXPERT_PROGRESS_SPAN: Int = 400
    private const val HALF: Float = 0.5f

    /** Maps a 1-based campaign [levelIndex] to its [DifficultyBand]. */
    public fun bandForLevel(levelIndex: Int): DifficultyBand {
        require(levelIndex >= 1) { "levelIndex must be >= 1, was $levelIndex" }
        return when {
            levelIndex <= TUTORIAL_MAX_LEVEL -> DifficultyBand.TUTORIAL
            levelIndex <= EASY_MAX_LEVEL -> DifficultyBand.EASY
            levelIndex <= MEDIUM_MAX_LEVEL -> DifficultyBand.MEDIUM
            levelIndex <= HARD_MAX_LEVEL -> DifficultyBand.HARD
            else -> DifficultyBand.EXPERT
        }
    }

    /** Returns `true` when [levelIndex] is a boss spike level (every 10th level up to [HARD_MAX_LEVEL]). */
    public fun isBossLevel(levelIndex: Int): Boolean =
        levelIndex in BOSS_PERIOD..HARD_MAX_LEVEL && levelIndex % BOSS_PERIOD == 0

    /** Returns `true` when [levelIndex] is a breather level (every 5th non-boss level, or every 10th in Expert). */
    public fun isBreatherLevel(levelIndex: Int): Boolean =
        (levelIndex >= BREATHER_REMAINDER && levelIndex % BOSS_PERIOD == BREATHER_REMAINDER) ||
            (levelIndex > HARD_MAX_LEVEL && levelIndex % BOSS_PERIOD == 0)

    /**
     * Computes the target difficulty score `D in [0, 100]` for campaign [levelIndex]
     * using band-baseline progression plus sawtooth modulation.
     */
    public fun targetFor(levelIndex: Int): Float {
        require(levelIndex >= 1) { "levelIndex must be >= 1, was $levelIndex" }
        val band = bandForLevel(levelIndex)
        val params = parametersFor(band)
        val progress = bandProgress(levelIndex, band)
        val base = params.targetMinD + (params.targetMaxD - params.targetMinD) * progress
        val modulation =
            when {
                levelIndex <= TUTORIAL_MAX_LEVEL -> 0f
                levelIndex > HARD_MAX_LEVEL && levelIndex % BOSS_PERIOD == 0 -> BREATHER_DIP_DELTA
                levelIndex % BOSS_PERIOD == 0 -> BOSS_SPIKE_DELTA
                levelIndex % BOSS_PERIOD == BREATHER_REMAINDER -> BREATHER_DIP_DELTA
                levelIndex <= HARD_MAX_LEVEL && levelIndex % BOSS_PERIOD == 1 && levelIndex > 1 -> POST_BOSS_DIP_DELTA
                else -> 0f
            }
        return (base + modulation).coerceIn(params.targetMinD, params.targetMaxD).coerceIn(
            MIN_DIFFICULTY,
            MAX_DIFFICULTY,
        )
    }

    /** Returns the midpoint target difficulty score for standalone seeded [band] generation. */
    public fun defaultTargetForBand(band: DifficultyBand): Float {
        val params = parametersFor(band)
        return (params.targetMinD + params.targetMaxD) * HALF
    }

    /** Computes normalized `[0, 1]` progression inside [band] for [levelIndex]. */
    public fun bandProgress(
        levelIndex: Int,
        band: DifficultyBand = bandForLevel(levelIndex),
    ): Float =
        when (band) {
            DifficultyBand.TUTORIAL -> spanProgress(levelIndex, 1, TUTORIAL_MAX_LEVEL)
            DifficultyBand.EASY -> spanProgress(levelIndex, TUTORIAL_MAX_LEVEL + 1, EASY_MAX_LEVEL)
            DifficultyBand.MEDIUM -> spanProgress(levelIndex, EASY_MAX_LEVEL + 1, MEDIUM_MAX_LEVEL)
            DifficultyBand.HARD -> spanProgress(levelIndex, MEDIUM_MAX_LEVEL + 1, HARD_MAX_LEVEL)
            DifficultyBand.EXPERT ->
                ((levelIndex - (HARD_MAX_LEVEL + 1)).toFloat() / EXPERT_PROGRESS_SPAN.toFloat()).coerceIn(0f, 1f)
        }

    private fun spanProgress(
        levelIndex: Int,
        start: Int,
        end: Int,
    ): Float = ((levelIndex - start).toFloat() / (end - start).toFloat()).coerceIn(0f, 1f)

    internal fun parametersFor(band: DifficultyBand): BandParameters =
        when (band) {
            DifficultyBand.TUTORIAL -> tutorialParams()
            DifficultyBand.EASY -> easyParams()
            DifficultyBand.MEDIUM -> mediumParams()
            DifficultyBand.HARD -> hardParams()
            DifficultyBand.EXPERT -> expertParams()
        }

    private fun tutorialParams(): BandParameters =
        BandParameters(
            band = DifficultyBand.TUTORIAL,
            minSize = TUT_MIN_SIZE,
            maxSize = TUT_MAX_SIZE,
            minArrows = TUT_MIN_ARROWS,
            maxArrows = TUT_MAX_ARROWS,
            minArrowLen = 2,
            maxArrowLen = TUT_MAX_LEN,
            minDensity = TUT_MIN_DENSITY,
            maxDensity = TUT_MAX_DENSITY,
            pTurn = TUT_PTURN,
            chainBias = 1,
            targetMinD = TUT_TARGET_MIN_D,
            targetMaxD = TUT_TARGET_MAX_D,
            toleranceD = TUT_TOL_D,
        )

    private fun easyParams(): BandParameters =
        BandParameters(
            band = DifficultyBand.EASY,
            minSize = EASY_MIN_SIZE,
            maxSize = EASY_MAX_SIZE,
            minArrows = EASY_MIN_ARROWS,
            maxArrows = EASY_MAX_ARROWS,
            minArrowLen = 2,
            maxArrowLen = EASY_MAX_LEN,
            minDensity = EASY_MIN_DENSITY,
            maxDensity = EASY_MAX_DENSITY,
            pTurn = EASY_PTURN,
            chainBias = 2,
            targetMinD = EASY_TARGET_MIN_D,
            targetMaxD = EASY_TARGET_MAX_D,
            toleranceD = EASY_TOL_D,
        )

    private fun mediumParams(): BandParameters =
        BandParameters(
            band = DifficultyBand.MEDIUM,
            minSize = MED_MIN_SIZE,
            maxSize = MED_MAX_SIZE,
            minArrows = MED_MIN_ARROWS,
            maxArrows = MED_MAX_ARROWS,
            minArrowLen = 2,
            maxArrowLen = MED_MAX_LEN,
            minDensity = MED_MIN_DENSITY,
            maxDensity = MED_MAX_DENSITY,
            pTurn = MED_PTURN,
            chainBias = 4,
            targetMinD = MED_TARGET_MIN_D,
            targetMaxD = MED_TARGET_MAX_D,
            toleranceD = MED_TOL_D,
        )

    private fun hardParams(): BandParameters =
        BandParameters(
            band = DifficultyBand.HARD,
            minSize = HARD_MIN_SIZE,
            maxSize = HARD_MAX_SIZE,
            minArrows = HARD_MIN_ARROWS,
            maxArrows = HARD_MAX_ARROWS,
            minArrowLen = 2,
            maxArrowLen = HARD_MAX_LEN,
            minDensity = HARD_MIN_DENSITY,
            maxDensity = HARD_MAX_DENSITY,
            pTurn = HARD_PTURN,
            chainBias = HARD_CHAIN_BIAS,
            targetMinD = HARD_TARGET_MIN_D,
            targetMaxD = HARD_TARGET_MAX_D,
            toleranceD = HARD_TOL_D,
        )

    private fun expertParams(): BandParameters =
        BandParameters(
            band = DifficultyBand.EXPERT,
            minSize = EXP_MIN_SIZE,
            maxSize = EXP_MAX_SIZE,
            minArrows = EXP_MIN_ARROWS,
            maxArrows = EXP_MAX_ARROWS,
            minArrowLen = 2,
            maxArrowLen = EXP_MAX_LEN,
            minDensity = EXP_MIN_DENSITY,
            maxDensity = EXP_MAX_DENSITY,
            pTurn = EXP_PTURN,
            chainBias = EXP_CHAIN_BIAS,
            targetMinD = EXP_TARGET_MIN_D,
            targetMaxD = EXP_TARGET_MAX_D,
            toleranceD = EXP_TOL_D,
        )
}
