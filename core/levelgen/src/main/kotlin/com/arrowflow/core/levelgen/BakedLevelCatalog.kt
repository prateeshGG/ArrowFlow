package com.arrowflow.core.levelgen

import com.arrowflow.core.engine.EngineJson
import com.arrowflow.core.engine.Level
import com.arrowflow.core.engine.LevelValidator

/**
 * Pure-JVM loader for hand-authored tutorial levels (`1..3`) and baked offline campaign
 * levels (`1..100`) bundled as classpath JSON resource [RESOURCE_PATH].
 */
public object BakedLevelCatalog {
    /** Classpath resource path containing baked levels `1..100`. */
    public const val RESOURCE_PATH: String = "/arrowflow/baked_levels_1_100.json"

    /** Expected number of levels in the baked offline pack (`1..100`). */
    public const val BAKED_LEVEL_COUNT: Int = 100

    private val cachedPack: BakedLevelPack by lazy { loadAndValidatePack() }

    /** Returns the 3 hand-authored tutorial levels (`1..3`). */
    public fun loadTutorialLevels(): List<Level> = TutorialLevels.allLevels()

    /** Returns all 100 baked campaign levels (`1..100`) from classpath resources. */
    public fun loadBakedLevels(): List<Level> = cachedPack.entries.map { it.level }

    /** Returns the full parsed [BakedLevelPack] including `solutionOrder` and bands. */
    public fun loadBakedPack(): BakedLevelPack = cachedPack

    private fun loadAndValidatePack(): BakedLevelPack {
        val stream =
            BakedLevelCatalog::class.java.getResourceAsStream(RESOURCE_PATH)
                ?: error("Missing baked level pack resource at $RESOURCE_PATH")
        val raw = stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        return decodeAndValidatePack(raw)
    }

    internal fun decodeAndValidatePack(raw: String): BakedLevelPack {
        val pack = EngineJson.json.decodeFromString<BakedLevelPack>(raw)
        require(pack.entries.size == BAKED_LEVEL_COUNT) {
            "Expected $BAKED_LEVEL_COUNT baked levels, found ${pack.entries.size}"
        }
        pack.entries.forEachIndexed { idx, entry ->
            val expectedIndex = idx + 1
            require(entry.levelIndex == expectedIndex) {
                "Expected baked entry index $expectedIndex, got ${entry.levelIndex}"
            }
            require(entry.level.id == "campaign-$expectedIndex") {
                "Expected baked level id 'campaign-$expectedIndex', got '${entry.level.id}'"
            }
            val expectedBand = SawtoothCurve.bandForLevel(expectedIndex)
            require(entry.band == expectedBand) {
                "Expected baked band $expectedBand at level $expectedIndex, got ${entry.band}"
            }
            LevelValidator.requireValid(entry.level, minArrowLength = 2)
        }
        return pack
    }
}
