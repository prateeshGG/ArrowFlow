package com.arrowflow.tools.levelbake

import com.arrowflow.core.engine.EngineJson
import com.arrowflow.core.engine.LevelValidator
import com.arrowflow.core.levelgen.AestheticsFilter
import com.arrowflow.core.levelgen.BakedLevelCatalog
import com.arrowflow.core.levelgen.BakedLevelEntry
import com.arrowflow.core.levelgen.BakedLevelPack
import com.arrowflow.core.levelgen.DifficultyBand
import com.arrowflow.core.levelgen.LevelGenerator
import com.arrowflow.core.levelgen.SawtoothCurve
import com.arrowflow.core.levelgen.SeedHasher
import com.arrowflow.core.levelgen.TutorialLevels
import java.io.File

internal data class LevelBakeCliArgs(
    val command: String,
    val outFile: File,
    val inFile: File,
    val reportFile: File,
    val perBand: Int,
    val seeds: Int,
)

/**
 * Executes `bake`, `verify`, `calibrate`, and `fuzz` pipelines for ArrowFlow level generation.
 */
public object LevelBakeRunner {
    public const val DEFAULT_BAKED_PATH: String =
        "core/levelgen/src/main/resources/arrowflow/baked_levels_1_100.json"
    public const val DEFAULT_REPORT_PATH: String = "docs/levelbake_calibration_report.md"
    public const val DEFAULT_PER_BAND: Int = 1_000
    public const val DEFAULT_FUZZ_SEEDS: Int = 100_000
    public const val MEDIUM_LATENCY_SLA_MS: Double = 50.0
    public const val EXPERT_LATENCY_SLA_MS: Double = 300.0

    private const val NANOS_PER_MS: Double = 1_000_000.0
    private const val WARMUP_PER_BAND: Int = 5
    private const val CALIBRATION_SEED_BASE: Long = 0x517CC1B727220A95L
    private const val FUZZ_SEED_BASE: Long = -0x38a5e1b6c52d1a07L
    private const val PCT_SCALE: Int = 100
    private const val TUTORIAL_PCT_CUTOFF: Int = 25
    private const val EASY_PCT_CUTOFF: Int = 65
    private const val MEDIUM_PCT_CUTOFF: Int = 95
    private const val HARD_PCT_CUTOFF: Int = 99
    private const val PROGRESS_LOG_INTERVAL: Int = 20_000
    private const val DETERMINISM_SAMPLE_STRIDE: Int = 500
    private const val MAX_LAYOUT_RETRY: Int = 50
    private const val MAX_D_SCORE: Float = 100f

    /**
     * Generates, validates, and writes baked offline levels `1..100` to [outFile].
     */
    public fun bake(outFile: File): BakedLevelPack {
        val entries = ArrayList<BakedLevelEntry>(BakedLevelCatalog.BAKED_LEVEL_COUNT)
        val seenHashes = HashSet<Long>(BakedLevelCatalog.BAKED_LEVEL_COUNT)
        var prevSilhouette: String? = null

        for (levelIndex in 1..BakedLevelCatalog.BAKED_LEVEL_COUNT) {
            val generated = generateUniqueCampaignEntry(levelIndex, seenHashes, prevSilhouette)
            val level = generated.level
            LevelValidator.requireValid(level, minArrowLength = 2)
            check(GreedySolver.verifyStoredSolution(level, generated.solutionOrder)) {
                "Stored solution failed replay verification for campaign-$levelIndex"
            }
            val greedy = GreedySolver.solve(level)
            check(greedy.solved && greedy.mistakes == 0) {
                "GreedySolver failed for campaign-$levelIndex: $greedy"
            }
            seenHashes.add(AestheticsFilter.layoutHash(level))
            prevSilhouette = AestheticsFilter.silhouetteKey(level)
            entries.add(
                BakedLevelEntry(
                    levelIndex = levelIndex,
                    band = generated.band,
                    level = level,
                    solutionOrder = generated.solutionOrder,
                ),
            )
        }

        val pack = BakedLevelPack(schemaVersion = 1, generatorVersion = 1, entries = entries)
        verifyPackInvariants(pack)
        outFile.parentFile?.mkdirs()
        outFile.writeText(EngineJson.json.encodeToString(pack), Charsets.UTF_8)
        println("Baked ${entries.size} levels to ${outFile.path} (${seenHashes.size} unique layouts)")
        return pack
    }

    /**
     * Validates an existing baked JSON file at [inFile] without modifying it.
     */
    public fun verify(inFile: File): BakedLevelPack {
        require(inFile.exists()) { "Baked pack file does not exist: ${inFile.path}" }
        val pack = EngineJson.json.decodeFromString<BakedLevelPack>(inFile.readText(Charsets.UTF_8))
        verifyPackInvariants(pack)
        println("Verified ${pack.entries.size} baked levels in ${inFile.path}")
        return pack
    }

    /**
     * Generates [perBand] levels per band, measures generation latencies and score distributions,
     * and writes a markdown calibration report to [reportFile].
     */
    public fun calibrate(
        perBand: Int,
        reportFile: File,
    ) {
        require(perBand > 0) { "perBand must be > 0, was $perBand" }
        warmupGenerator()

        val bandStats = ArrayList<BandCalibrationStats>(DifficultyBand.entries.size)
        for (band in DifficultyBand.entries) {
            bandStats.add(calibrateBand(band, perBand))
        }

        val campaignRows = buildCampaignRows()
        val markdown =
            CalibrationReportWriter.render(
                perBandStats = bandStats,
                campaignRows = campaignRows,
                mediumSlaMs = MEDIUM_LATENCY_SLA_MS,
                expertSlaMs = EXPERT_LATENCY_SLA_MS,
            )
        reportFile.parentFile?.mkdirs()
        reportFile.writeText(markdown, Charsets.UTF_8)
        println("Wrote calibration report to ${reportFile.path}")

        val medStats = bandStats.first { it.band == DifficultyBand.MEDIUM }
        val expStats = bandStats.first { it.band == DifficultyBand.EXPERT }
        val medP95 = CalibrationReportWriter.percentile(medStats.latenciesMs.sortedArray(), 0.95)
        val expP95 = CalibrationReportWriter.percentile(expStats.latenciesMs.sortedArray(), 0.95)
        check(medP95 < MEDIUM_LATENCY_SLA_MS) {
            "MEDIUM p95 latency ${medP95}ms breached <${MEDIUM_LATENCY_SLA_MS}ms SLA"
        }
        check(expP95 < EXPERT_LATENCY_SLA_MS) {
            "EXPERT p95 latency ${expP95}ms breached <${EXPERT_LATENCY_SLA_MS}ms SLA"
        }
    }

    /**
     * Fuzzes [seedCount] seeded levels across all 5 difficulty bands, verifying geometry,
     * determinism, 0-mistake stored-solution replay, and independent greedy solvability.
     */
    public fun fuzz(seedCount: Int) {
        require(seedCount > 0) { "seedCount must be > 0, was $seedCount" }
        val bandCounts = IntArray(DifficultyBand.entries.size)
        for (i in 0 until seedCount) {
            val band = fuzzBandFor(i)
            bandCounts[band.ordinal]++
            val seed = SeedHasher.attemptSeed(FUZZ_SEED_BASE, i)
            val generated = LevelGenerator.generateFromSeed(seed, band, "fuzz-$i")
            val level = generated.level
            LevelValidator.requireValid(level, minArrowLength = 2)
            check(level.meta.difficulty in 0f..MAX_D_SCORE) {
                "Difficulty out of range for fuzz-$i: ${level.meta.difficulty}"
            }
            check(GreedySolver.verifyStoredSolution(level, generated.solutionOrder)) {
                "Stored solution failed for fuzz-$i ($band)"
            }
            val greedy = GreedySolver.solve(level)
            check(greedy.solved && greedy.mistakes == 0) {
                "GreedySolver failed for fuzz-$i ($band): $greedy"
            }
            if (i % DETERMINISM_SAMPLE_STRIDE == 0) {
                val repeat = LevelGenerator.generateFromSeed(seed, band, "fuzz-$i")
                check(repeat == generated) { "Non-deterministic generation detected at seed $i ($band)" }
            }
            if ((i + 1) % PROGRESS_LOG_INTERVAL == 0) {
                println("Fuzz progress: ${i + 1}/$seedCount verified")
            }
        }
        println("Fuzz verified $seedCount seeds: ${DifficultyBand.entries.zip(bandCounts.toList())}")
    }

    private fun generateUniqueCampaignEntry(
        levelIndex: Int,
        seenHashes: Set<Long>,
        prevSilhouette: String?,
    ) = if (levelIndex <= TutorialLevels.HAND_AUTHORED_COUNT) {
        TutorialLevels.get(levelIndex)
    } else {
        val base = LevelGenerator.generateCampaignLevel(levelIndex)
        var candidate = base
        var retry = 0
        while (retry < MAX_LAYOUT_RETRY && isCollidingLayout(candidate.level, seenHashes, prevSilhouette)) {
            val altSeed = SeedHasher.attemptSeed(candidate.level.seed, retry + 1)
            candidate = LevelGenerator.generateFromSeed(altSeed, candidate.band, "campaign-$levelIndex")
            retry++
        }
        candidate
    }

    private fun isCollidingLayout(
        level: com.arrowflow.core.engine.Level,
        seenHashes: Set<Long>,
        prevSilhouette: String?,
    ): Boolean =
        seenHashes.contains(AestheticsFilter.layoutHash(level)) ||
            AestheticsFilter.silhouetteKey(level) == prevSilhouette

    private fun verifyPackInvariants(pack: BakedLevelPack) {
        require(pack.entries.size == BakedLevelCatalog.BAKED_LEVEL_COUNT) {
            "Expected ${BakedLevelCatalog.BAKED_LEVEL_COUNT} entries, found ${pack.entries.size}"
        }
        val hashes = HashSet<Long>(pack.entries.size)
        var prevSilhouette: String? = null
        pack.entries.forEachIndexed { idx, entry ->
            val expectedIndex = idx + 1
            require(entry.levelIndex == expectedIndex) {
                "Entry $idx has unexpected levelIndex ${entry.levelIndex}"
            }
            require(entry.level.id == "campaign-$expectedIndex") {
                "Entry $expectedIndex has unexpected level.id '${entry.level.id}'"
            }
            val expectedBand = SawtoothCurve.bandForLevel(expectedIndex)
            require(entry.band == expectedBand) {
                "Entry $expectedIndex has unexpected band ${entry.band} (expected $expectedBand)"
            }
            if (expectedIndex <= TutorialLevels.HAND_AUTHORED_COUNT) {
                val tutorial = TutorialLevels.get(expectedIndex)
                require(entry.level == tutorial.level) {
                    "Tutorial level $expectedIndex in baked pack does not match TutorialLevels"
                }
            }
            LevelValidator.requireValid(entry.level, minArrowLength = 2)
            require(GreedySolver.verifyStoredSolution(entry.level, entry.solutionOrder)) {
                "Stored solution invalid at level $expectedIndex"
            }
            val greedy = GreedySolver.solve(entry.level)
            require(greedy.solved && greedy.mistakes == 0) {
                "GreedySolver failed at level $expectedIndex"
            }
            val h = AestheticsFilter.layoutHash(entry.level)
            require(hashes.add(h)) { "Duplicate layoutHash at level $expectedIndex" }
            val sil = AestheticsFilter.silhouetteKey(entry.level)
            require(sil != prevSilhouette) { "Consecutive identical silhouetteKey at level $expectedIndex ($sil)" }
            prevSilhouette = sil
        }
    }

    private fun warmupGenerator() {
        for (band in DifficultyBand.entries) {
            for (i in 0 until WARMUP_PER_BAND) {
                val seed = SeedHasher.attemptSeed(CALIBRATION_SEED_BASE, i)
                LevelGenerator.generateFromSeed(seed, band, "warmup-$band-$i")
            }
        }
    }

    private fun calibrateBand(
        band: DifficultyBand,
        perBand: Int,
    ): BandCalibrationStats {
        val latencies = DoubleArray(perBand)
        val difficulties = DoubleArray(perBand)
        val chains = DoubleArray(perBand)
        val minFrees = DoubleArray(perBand)
        val avgFrees = DoubleArray(perBand)

        for (i in 0 until perBand) {
            val seed = SeedHasher.attemptSeed(CALIBRATION_SEED_BASE, band.ordinal * perBand + i)
            val t0 = System.nanoTime()
            val generated = LevelGenerator.generateFromSeed(seed, band, "cal-$band-$i")
            val elapsedMs = (System.nanoTime() - t0).toDouble() / NANOS_PER_MS

            val level = generated.level
            LevelValidator.requireValid(level, minArrowLength = 2)
            check(GreedySolver.verifyStoredSolution(level, generated.solutionOrder)) {
                "Calibration stored solution failed at $band-$i"
            }
            val greedy = GreedySolver.solve(level)
            check(greedy.solved && greedy.mistakes == 0) {
                "Calibration greedy failed at $band-$i"
            }

            latencies[i] = elapsedMs
            difficulties[i] = level.meta.difficulty.toDouble()
            chains[i] = level.meta.chainDepth.toDouble()
            minFrees[i] = level.meta.minFreeMoves.toDouble()
            avgFrees[i] = level.meta.avgFreeMoves.toDouble()
        }
        return BandCalibrationStats(
            band = band,
            count = perBand,
            latenciesMs = latencies,
            difficulties = difficulties,
            chainDepths = chains,
            minFreeMoves = minFrees,
            avgFreeMoves = avgFrees,
        )
    }

    private fun buildCampaignRows(): List<CampaignRow> =
        (1..BakedLevelCatalog.BAKED_LEVEL_COUNT).map { levelIndex ->
            val generated = LevelGenerator.generateCampaignLevel(levelIndex)
            val level = generated.level
            CampaignRow(
                levelIndex = levelIndex,
                band = generated.band,
                boardSize = level.width,
                arrowCount = level.arrows.size,
                targetD = SawtoothCurve.targetFor(levelIndex),
                actualD = level.meta.difficulty,
                chainDepth = level.meta.chainDepth,
                minFreeMoves = level.meta.minFreeMoves,
                pacingTag = CalibrationReportWriter.pacingTagFor(levelIndex),
            )
        }

    private fun fuzzBandFor(index: Int): DifficultyBand {
        val bucket = index % PCT_SCALE
        return when {
            bucket < TUTORIAL_PCT_CUTOFF -> DifficultyBand.TUTORIAL
            bucket < EASY_PCT_CUTOFF -> DifficultyBand.EASY
            bucket < MEDIUM_PCT_CUTOFF -> DifficultyBand.MEDIUM
            bucket < HARD_PCT_CUTOFF -> DifficultyBand.HARD
            else -> DifficultyBand.EXPERT
        }
    }
}
