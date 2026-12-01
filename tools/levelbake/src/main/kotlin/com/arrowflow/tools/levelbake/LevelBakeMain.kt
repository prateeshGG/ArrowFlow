package com.arrowflow.tools.levelbake

import java.io.File
import kotlin.system.exitProcess

/**
 * CLI entry point for baking, verifying, calibrating, and fuzzing ArrowFlow levels.
 */
public fun main(args: Array<String>) {
    val parsed = parseCliArgs(args)
    if (parsed == null) {
        printUsage()
        exitProcess(1)
    }

    val exitCode = executeCli(parsed)
    if (exitCode != 0) {
        exitProcess(exitCode)
    }
}

internal fun executeCli(args: LevelBakeCliArgs): Int {
    return try {
        when (args.command) {
            "bake" -> LevelBakeRunner.bake(args.outFile)
            "verify" -> LevelBakeRunner.verify(args.inFile)
            "calibrate" -> LevelBakeRunner.calibrate(args.perBand, args.reportFile)
            "fuzz" -> LevelBakeRunner.fuzz(args.seeds)
            "all" -> {
                LevelBakeRunner.bake(args.outFile)
                LevelBakeRunner.calibrate(args.perBand, args.reportFile)
                LevelBakeRunner.fuzz(args.seeds)
            }
            else -> {
                System.err.println("Unknown command: ${args.command}")
                printUsage()
                return 1
            }
        }
        0
    } catch (err: IllegalArgumentException) {
        System.err.println("levelbake argument error: ${err.message}")
        1
    } catch (err: IllegalStateException) {
        System.err.println("levelbake failure: ${err.message}")
        1
    }
}

private class MutableCliOptions(
    val command: String,
    var outPath: String = LevelBakeRunner.DEFAULT_BAKED_PATH,
    var inPath: String = LevelBakeRunner.DEFAULT_BAKED_PATH,
    var reportPath: String = LevelBakeRunner.DEFAULT_REPORT_PATH,
    var perBand: Int = LevelBakeRunner.DEFAULT_PER_BAND,
    var seeds: Int = LevelBakeRunner.DEFAULT_FUZZ_SEEDS,
)

internal fun parseCliArgs(args: Array<String>): LevelBakeCliArgs? {
    val command = args.firstOrNull()?.takeIf { !it.startsWith("--") } ?: "all"
    val startIdx = if (args.isNotEmpty() && !args[0].startsWith("--")) 1 else 0
    val opts = MutableCliOptions(command = command)

    var idx = startIdx
    while (idx < args.size) {
        if (idx + 1 >= args.size) {
            System.err.println("Missing value for flag ${args[idx]}")
            return null
        }
        val err = applyCliFlag(opts, args[idx], args[idx + 1])
        if (err != null) {
            System.err.println(err)
            return null
        }
        idx += 2
    }

    return LevelBakeCliArgs(
        command = opts.command,
        outFile = resolveProjectPath(opts.outPath),
        inFile = resolveProjectPath(opts.inPath),
        reportFile = resolveProjectPath(opts.reportPath),
        perBand = opts.perBand,
        seeds = opts.seeds,
    )
}

private fun applyCliFlag(
    opts: MutableCliOptions,
    flag: String,
    value: String,
): String? {
    var error: String? = null
    when (flag) {
        "--out" -> opts.outPath = value
        "--in" -> opts.inPath = value
        "--report" -> opts.reportPath = value
        "--per-band" -> {
            val parsed = value.toIntOrNull()
            if (parsed == null) error = "Invalid integer for --per-band: $value" else opts.perBand = parsed
        }
        "--seeds" -> {
            val parsed = value.toIntOrNull()
            if (parsed == null) error = "Invalid integer for --seeds: $value" else opts.seeds = parsed
        }
        else -> error = "Unknown flag: $flag"
    }
    return error
}

private fun resolveProjectPath(path: String): File {
    val direct = File(path)
    if (direct.isAbsolute) {
        return direct
    }
    var dir: File? = File(".").absoluteFile
    while (dir != null) {
        if (File(dir, "settings.gradle.kts").exists()) {
            return File(dir, path)
        }
        dir = dir.parentFile
    }
    return direct
}

private fun printUsage() {
    println(
        """
        Usage: levelbake <bake|verify|calibrate|fuzz|all> [options]
          --out <path>       Output baked JSON path (default: ${LevelBakeRunner.DEFAULT_BAKED_PATH})
          --in <path>        Input baked JSON path for verify (default: ${LevelBakeRunner.DEFAULT_BAKED_PATH})
          --report <path>    Calibration markdown output (default: ${LevelBakeRunner.DEFAULT_REPORT_PATH})
          --per-band <n>     Levels per band in calibrate (default: ${LevelBakeRunner.DEFAULT_PER_BAND})
          --seeds <n>        Seeds in fuzz (default: ${LevelBakeRunner.DEFAULT_FUZZ_SEEDS})
        """.trimIndent(),
    )
}
