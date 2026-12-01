plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.hilt) apply false
    alias(libs.plugins.detekt) apply false
    alias(libs.plugins.ktlint) apply false
    alias(libs.plugins.roborazzi) apply false
}

abstract class VerifyModuleBoundariesTask : DefaultTask() {
    @get:Input
    abstract val pureKotlinModules: ListProperty<String>

    @get:Input
    abstract val pureJvmLeafModules: ListProperty<String>

    @get:Input
    abstract val projectDependenciesByModule: MapProperty<String, List<String>>

    @get:Input
    abstract val externalDependenciesByModule: MapProperty<String, List<String>>

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val pureKotlinSources: ConfigurableFileCollection

    @get:OutputFile
    abstract val reportFile: RegularFileProperty

    @TaskAction
    fun verify() {
        val violations = mutableListOf<String>()
        val pureSet = pureKotlinModules.get().toSet()
        val jvmLeafSet = pureJvmLeafModules.get().toSet()
        val allPureJvmSet = pureSet + jvmLeafSet
        val allowedE2eJvmDeps = pureSet + setOf(":server", ":tools:levelbake")
        val projDeps = projectDependenciesByModule.get()
        val extDeps = externalDependenciesByModule.get()

        for (mod in allPureJvmSet) {
            extDeps[mod].orEmpty().forEach { ext ->
                if (ext.startsWith("android.") || ext.startsWith("androidx.") || ext.startsWith("com.android.")) {
                    violations += "[$mod] Forbidden Android dependency: $ext"
                }
            }
        }

        for (mod in pureSet) {
            projDeps[mod].orEmpty().forEach { pDep ->
                if (pDep !in pureSet) {
                    violations += "[$mod] Pure-Kotlin module cannot depend on $pDep"
                }
            }
        }

        if (":core:levelgen" in projDeps[":core:engine"].orEmpty()) {
            violations += "[:core:engine] Forbidden dependency on :core:levelgen"
        }

        val forbiddenImport = Regex("""^\s*import\s+(?:android|androidx|com\.android)\.""")
        val forbiddenFqcn =
            Regex(
                """\b(?:android\.(?:os|content|app|view|graphics|widget|util|provider|text|media|""" +
                    """net|database|webkit|hardware|location|bluetooth|animation|transition|service|""" +
                    """telecom|telephony|security|speech|print|system|icu|opengl|permission|Manifest|R)|""" +
                    """androidx|com\.android)\.""",
            )
        val blockCommentRegex = Regex("""/\*.*?\*/""")
        val lineCommentRegex = Regex("""//.*$""")
        pureKotlinSources.files.forEach { file ->
            if (file.extension in setOf("kt", "java")) {
                var inBlockComment = false
                file.useLines { lines ->
                    lines.forEachIndexed { idx, line ->
                        if (forbiddenImport.containsMatchIn(line)) {
                            violations += "[${file.path}:${idx + 1}] Forbidden Android import: ${line.trim()}"
                        }
                        var codeLine = blockCommentRegex.replace(line, " ")
                        if (inBlockComment) {
                            val endIdx = codeLine.indexOf("*/")
                            if (endIdx >= 0) {
                                codeLine = codeLine.substring(endIdx + 2)
                                inBlockComment = false
                            } else {
                                codeLine = ""
                            }
                        }
                        val startIdx = codeLine.indexOf("/*")
                        if (startIdx >= 0) {
                            codeLine = codeLine.substring(0, startIdx)
                            inBlockComment = true
                        }
                        codeLine = lineCommentRegex.replace(codeLine, "")
                        if (forbiddenFqcn.containsMatchIn(codeLine)) {
                            violations += "[${file.path}:${idx + 1}] Forbidden Android reference: ${line.trim()}"
                        }
                    }
                }
            }
        }

        projDeps.keys.filter { it.startsWith(":feature:") }.forEach { feat ->
            projDeps[feat].orEmpty().forEach { dep ->
                if (!dep.startsWith(":core:")) {
                    violations += "[$feat] Feature module may depend only on :core:*, found: $dep"
                }
            }
        }

        listOf(":server", ":tools:levelbake").forEach { jvmApp ->
            projDeps[jvmApp].orEmpty().forEach { dep ->
                if (dep !in pureSet) {
                    violations += "[$jvmApp] JVM module cannot depend on non-pure module: $dep"
                }
            }
        }

        listOf(":e2e-tests:jvm-core", ":e2e-tests:server-api").forEach { e2eJvm ->
            projDeps[e2eJvm].orEmpty().forEach { dep ->
                if (dep !in allowedE2eJvmDeps) {
                    violations += "[$e2eJvm] Pure-JVM E2E module cannot depend on: $dep"
                }
            }
        }

        projDeps.keys.filter { !it.startsWith(":e2e-tests:") }.forEach { nonE2e ->
            projDeps[nonE2e].orEmpty().forEach { dep ->
                if (dep.startsWith(":e2e-tests:")) {
                    violations += "[$nonE2e] Non-E2E module cannot depend on E2E module: $dep"
                }
            }
        }

        if (":app" in projDeps[":e2e-tests:android-app"].orEmpty()) {
            violations += "[:e2e-tests:android-app] E2E library module cannot depend on :app"
        }

        val out = reportFile.get().asFile
        out.parentFile.mkdirs()
        if (violations.isNotEmpty()) {
            out.writeText("FAILED:\n" + violations.joinToString("\n") + "\n")
            throw GradleException("Module boundary violations:\n" + violations.joinToString("\n"))
        }
        out.writeText("OK: Verified ${projDeps.size} modules with 0 boundary violations.\n")
    }
}

evaluationDependsOnChildren()

tasks.register<VerifyModuleBoundariesTask>("verifyModuleBoundaries") {
    group = "verification"
    description = "Enforces pure-Kotlin engine/levelgen/common, pure-JVM leaves, and module boundaries."
    val pure = listOf(":core:engine", ":core:levelgen", ":core:common")
    val jvmLeaves = listOf(":server", ":tools:levelbake", ":e2e-tests:jvm-core", ":e2e-tests:server-api")
    pureKotlinModules.set(pure)
    pureJvmLeafModules.set(jvmLeaves)
    val projMap = mutableMapOf<String, List<String>>()
    val extMap = mutableMapOf<String, List<String>>()
    subprojects.forEach { sp ->
        projMap[sp.path] = sp.configurations
            .flatMap { it.dependencies.withType(ProjectDependency::class.java) }
            .map { it.path }
            .filter { it != sp.path }
            .distinct()
            .sorted()
        extMap[sp.path] = sp.configurations
            .flatMap { it.dependencies.withType(ExternalModuleDependency::class.java) }
            .map { "${it.group}:${it.name}" }
            .distinct()
            .sorted()
    }
    projectDependenciesByModule.set(projMap)
    externalDependenciesByModule.set(extMap)
    pureKotlinSources.from((pure + jvmLeaves).map { project(it).fileTree("src") { include("**/*.kt", "**/*.java") } })
    reportFile.set(layout.buildDirectory.file("reports/module-boundaries.txt"))
}

tasks.register("e2eJvmTest") {
    group = "verification"
    description = "Runs pure-JVM E2E tests (:e2e-tests:jvm-core:test)."
    dependsOn(":e2e-tests:jvm-core:test")
}

tasks.register("e2eServerContractTest") {
    group = "verification"
    description = "Runs Docker-free Ktor embedded contract E2E tests."
    dependsOn(":e2e-tests:server-api:contractTest")
}

tasks.register("e2eServerIntegrationTest") {
    group = "verification"
    description = "Runs Testcontainers and load E2E tests."
    dependsOn(":e2e-tests:server-api:integrationTest")
}

tasks.register("e2eAndroidTest") {
    group = "verification"
    description = "Runs Robolectric + Compose UI + Roborazzi E2E tests."
    dependsOn(":e2e-tests:android-app:testDebugUnitTest")
}

tasks.register("e2eTestAll") {
    group = "verification"
    description = "Runs all non-device E2E suites (plus Docker integration tests if -PwithDocker=true)."
    dependsOn("e2eJvmTest", "e2eServerContractTest", "e2eAndroidTest")
    if (providers.gradleProperty("withDocker").orNull == "true") {
        dependsOn("e2eServerIntegrationTest")
    }
}
