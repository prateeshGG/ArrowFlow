package com.arrowflow.core.levelgen

import com.arrowflow.core.engine.LevelValidator
import kotlin.math.abs

/**
 * Deterministic procedural level generator for campaign levels and arbitrary seeds.
 */
public object LevelGenerator {
    /** Maximum candidate generation attempts before falling back to the best candidate seen. */
    public const val MAX_ATTEMPTS: Int = 200

    private const val FALLBACK_TOLERANCE_MULTIPLIER: Float = 2.5f

    /**
     * Generates campaign level [levelIndex] (`>= 1`) using [config].
     *
     * Levels `1..3` return hand-authored [TutorialLevels]; levels `4+` use [SawtoothCurve]
     * and [SeedHasher.campaignSeed] to generate a deterministic, solvable puzzle.
     */
    public fun generateCampaignLevel(
        levelIndex: Int,
        config: GeneratorConfig = GeneratorConfig(),
    ): GeneratedLevel {
        require(levelIndex >= 1) { "levelIndex must be >= 1, was $levelIndex" }
        if (levelIndex <= TutorialLevels.HAND_AUTHORED_COUNT) {
            return TutorialLevels.get(levelIndex)
        }
        val band = SawtoothCurve.bandForLevel(levelIndex)
        val targetD = SawtoothCurve.targetFor(levelIndex)
        val baseSeed = SeedHasher.campaignSeed(levelIndex, config.generatorVersion)
        return generateWithTarget(
            baseSeed = baseSeed,
            band = band,
            id = "campaign-$levelIndex",
            targetD = targetD,
            config = config,
        )
    }

    /**
     * Deterministically generates a puzzle for an explicit [seed], [band], and [id].
     */
    public fun generateFromSeed(
        seed: Long,
        band: DifficultyBand,
        id: String,
        config: GeneratorConfig = GeneratorConfig(),
    ): GeneratedLevel {
        val targetD = SawtoothCurve.defaultTargetForBand(band)
        return generateWithTarget(
            baseSeed = seed,
            band = band,
            id = id,
            targetD = targetD,
            config = config,
        )
    }

    private fun generateWithTarget(
        baseSeed: Long,
        band: DifficultyBand,
        id: String,
        targetD: Float,
        config: GeneratorConfig,
    ): GeneratedLevel {
        val params = SawtoothCurve.parametersFor(band)
        var bestAcceptable: ReverseConstructor.ConstructionResult? = null
        var bestAcceptableError = Float.MAX_VALUE
        var bestAny: ReverseConstructor.ConstructionResult? = null
        var bestAnyError = Float.MAX_VALUE

        for (attempt in 0 until MAX_ATTEMPTS) {
            val attemptSeed = SeedHasher.attemptSeed(baseSeed, attempt, config.generatorVersion)
            val rng = SplitMix64(attemptSeed)
            val boardSize = ReverseConstructor.chooseBoardSize(params, targetD, rng)
            val constructor = ReverseConstructor(boardSize, boardSize, params)
            val candidate =
                constructor.construct(
                    id = id,
                    seed = baseSeed,
                    rng = rng,
                    generatorVersion = config.generatorVersion,
                    weights = config.weights,
                ) ?: continue

            val err = abs(candidate.level.meta.difficulty - targetD)
            val passesAesthetics = AestheticsFilter.passes(candidate.level, params)
            if (passesAesthetics && err <= params.toleranceD) {
                return GeneratedLevel(candidate.level, candidate.solutionOrder, band)
            }
            if (passesAesthetics && err < bestAcceptableError) {
                bestAcceptable = candidate
                bestAcceptableError = err
            }
            if (err < bestAnyError) {
                bestAny = candidate
                bestAnyError = err
            }
            val withinFallback =
                bestAcceptable != null &&
                    bestAcceptableError <= params.toleranceD * FALLBACK_TOLERANCE_MULTIPLIER &&
                    attempt >= MAX_ATTEMPTS / 2
            if (withinFallback) {
                return GeneratedLevel(bestAcceptable.level, bestAcceptable.solutionOrder, band)
            }
        }

        val chosen =
            bestAcceptable ?: bestAny ?: fallbackConstruct(baseSeed, id, params, config)
        LevelValidator.requireValid(chosen.level, minArrowLength = 2)
        return GeneratedLevel(chosen.level, chosen.solutionOrder, band)
    }

    private fun fallbackConstruct(
        baseSeed: Long,
        id: String,
        params: BandParameters,
        config: GeneratorConfig,
    ): ReverseConstructor.ConstructionResult {
        val relaxed =
            params.copy(
                minArrows = params.minArrows.coerceAtMost(params.maxArrows),
                minDensity = (params.minDensity - 0.10f).coerceAtLeast(0.25f),
            )
        for (extra in MAX_ATTEMPTS until MAX_ATTEMPTS * 2) {
            val attemptSeed = SeedHasher.attemptSeed(baseSeed, extra, config.generatorVersion)
            val rng = SplitMix64(attemptSeed)
            val size = params.maxSize
            val result =
                ReverseConstructor(size, size, relaxed).construct(
                    id = id,
                    seed = baseSeed,
                    rng = rng,
                    generatorVersion = config.generatorVersion,
                    weights = config.weights,
                )
            if (result != null) {
                return result
            }
        }
        error("Failed to construct valid level for id=$id band=${params.band} seed=$baseSeed")
    }
}
