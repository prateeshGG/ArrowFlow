package com.arrowflow.e2e.jvm

import com.arrowflow.core.engine.EngineJson
import com.arrowflow.core.engine.Level
import com.arrowflow.core.engine.TapEvent
import kotlinx.serialization.Serializable
import java.io.File

@Serializable
data class ReplayExpected(
    val won: Boolean,
    val lost: Boolean,
    val mistakes: Int,
    val stars: Int,
    val httpStatusRange: List<Int>? = null,
)

@Serializable
data class ReplayFixture(
    val id: String,
    val targetLevelId: String,
    val taps: List<TapEvent>,
    val expected: ReplayExpected,
)

object E2ePaths {
    fun repoRoot(): File {
        val prop = System.getProperty("arrowflow.repoRoot")
        if (!prop.isNullOrBlank()) {
            return File(prop)
        }
        var dir: File? = File(".").absoluteFile
        while (dir != null) {
            if (File(dir, "settings.gradle.kts").exists()) {
                return dir
            }
            dir = dir.parentFile
        }
        error("Unable to locate repository root containing settings.gradle.kts")
    }

    fun fixturesDir(): File {
        val prop = System.getProperty("arrowflow.fixturesDir")
        if (!prop.isNullOrBlank()) {
            return File(prop)
        }
        return File(repoRoot(), "e2e-tests/fixtures")
    }

    fun loadLevelFixture(relativePath: String): Level {
        val file = File(fixturesDir(), "levels/$relativePath")
        require(file.exists()) { "Missing level fixture: ${file.absolutePath}" }
        return EngineJson.decodeLevel(file.readText(Charsets.UTF_8))
    }

    fun loadReplayFixture(fileName: String): ReplayFixture {
        val file = File(fixturesDir(), "replays/$fileName")
        require(file.exists()) { "Missing replay fixture: ${file.absolutePath}" }
        return EngineJson.json.decodeFromString(file.readText(Charsets.UTF_8))
    }

    fun levelbakeBin(): File {
        val prop = System.getProperty("arrowflow.levelbake.bin")
        require(!prop.isNullOrBlank()) { "System property arrowflow.levelbake.bin is not set" }
        val file = File(prop)
        require(file.exists()) { "levelbake binary not found at ${file.absolutePath}" }
        return file
    }
}
