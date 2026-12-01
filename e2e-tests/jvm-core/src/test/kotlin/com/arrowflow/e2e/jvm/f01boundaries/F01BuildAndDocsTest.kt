package com.arrowflow.e2e.jvm.f01boundaries

import com.arrowflow.e2e.jvm.E2ePaths
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class F01BuildAndDocsTest {
    private val expectedSubprojects =
        listOf(
            ":app",
            ":core:engine",
            ":core:levelgen",
            ":core:common",
            ":core:data",
            ":core:ads",
            ":core:billing",
            ":core:analytics",
            ":core:designsystem",
            ":feature:home",
            ":feature:game",
            ":feature:daily",
            ":feature:leaderboard",
            ":feature:shop",
            ":feature:settings",
            ":feature:onboarding",
            ":server",
            ":tools:levelbake",
            ":e2e-tests:jvm-core",
            ":e2e-tests:server-api",
            ":e2e-tests:android-app",
        )

    private val pureKotlinModules = listOf("core/engine", "core/levelgen", "core/common")
    private val pureJvmLeafModules = listOf("server", "tools/levelbake", "e2e-tests/jvm-core", "e2e-tests/server-api")

    @Test
    fun `T1-F01-01 settings includes all 18 app modules plus build-logic and e2e layers`() {
        val root = E2ePaths.repoRoot()
        val settingsText = File(root, "settings.gradle.kts").readText(Charsets.UTF_8)
        assertThat(settingsText).contains("includeBuild(\"build-logic\")")
        expectedSubprojects.forEach { modulePath ->
            assertThat(settingsText).contains("\"$modulePath\"")
            val relDir = modulePath.removePrefix(":").replace(':', '/')
            assertThat(File(root, "$relDir/build.gradle.kts").exists()).isTrue()
        }
    }

    @Test
    fun `T1-F01-02 pure modules and features obey dependency and import boundaries`() {
        val root = E2ePaths.repoRoot()
        val rootBuild = File(root, "build.gradle.kts").readText(Charsets.UTF_8)
        assertThat(rootBuild).contains("VerifyModuleBoundariesTask")
        assertThat(rootBuild).contains("pureJvmLeafModules")
        assertThat(File(root, ".github/workflows/ci.yml").readText(Charsets.UTF_8)).contains("verifyModuleBoundaries")

        val engineBuild = File(root, "core/engine/build.gradle.kts").readText(Charsets.UTF_8)
        assertThat(engineBuild).doesNotContain("projects.core.levelgen")

        val designBuild = File(root, "core/designsystem/build.gradle.kts").readText(Charsets.UTF_8)
        assertThat(designBuild).contains("projects.core.engine")

        (pureKotlinModules + pureJvmLeafModules).forEach { modDir ->
            val srcDir = File(root, "$modDir/src")
            if (srcDir.exists()) {
                val hits = scanAndroidViolations(srcDir)
                assertThat(hits).isEmpty()
            }
        }

        val featureDir = File(root, "feature")
        featureDir.listFiles()?.filter { it.isDirectory }?.forEach { mod ->
            val buildText = File(mod, "build.gradle.kts").readText(Charsets.UTF_8)
            assertThat(buildText).doesNotContain("projects.feature.")
            assertThat(buildText).doesNotContain("projects.app")
        }
    }

    @Test
    fun `T1-F01-03 and T2-F01-05 quality convention enforces strict ktlint and detekt`() {
        val root = E2ePaths.repoRoot()
        val qualityPlugin =
            File(root, "build-logic/convention/src/main/kotlin/QualityConventionPlugin.kt")
                .readText(Charsets.UTF_8)
        assertThat(qualityPlugin).contains("dev.detekt")
        assertThat(qualityPlugin).contains("org.jlleitschuh.gradle.ktlint")
        assertThat(qualityPlugin).contains("ignoreFailures.set(false)")

        val detektConfig = File(root, "config/detekt/detekt.yml").readText(Charsets.UTF_8)
        assertThat(detektConfig).contains("warningsAsErrors: true")
        assertThat(detektConfig).contains("maxLineLength: 120")

        val conventionDir = File(root, "build-logic/convention/src/main/kotlin")
        val plugins =
            listOf(
                "KotlinJvmConventionPlugin.kt",
                "AndroidLibraryConventionPlugin.kt",
                "AndroidApplicationConventionPlugin.kt",
            )
        plugins.forEach { name ->
            val text = File(conventionDir, name).readText(Charsets.UTF_8)
            assertThat(text).contains("arrowflow.quality")
        }
    }

    @Test
    fun `T1-F01-05 architecture decisions VERIFY items and SIL OFL licenses exist`() {
        val root = E2ePaths.repoRoot()
        val arch = File(root, "docs/architecture.md").readText(Charsets.UTF_8)
        assertThat(arch).contains("verifyModuleBoundaries")
        assertThat(arch).contains("ArrowBoard")

        val decisions = File(root, "docs/decisions.md").readText(Charsets.UTF_8)
        (1..6).forEach { idx ->
            assertThat(decisions).contains("VERIFY-$idx")
        }
        assertThat(decisions).contains("Fredoka")
        assertThat(decisions).contains("Inter")
        assertThat(decisions).contains("SIL OFL")
        assertThat(decisions).contains("Apache 2.0")

        val fredokaLicense = File(root, "docs/licenses/Fredoka-OFL.txt")
        val interLicense = File(root, "docs/licenses/Inter-OFL.txt")
        assertThat(fredokaLicense.readText(Charsets.UTF_8)).contains("SIL OPEN FONT LICENSE")
        assertThat(interLicense.readText(Charsets.UTF_8)).contains("SIL OPEN FONT LICENSE")

        val fredokaTtf = File(root, "core/designsystem/src/main/res/font/fredoka.ttf")
        val interTtf = File(root, "core/designsystem/src/main/res/font/inter.ttf")
        assertThat(fredokaTtf.length()).isGreaterThan(MIN_FONT_BYTES)
        assertThat(interTtf.length()).isGreaterThan(MIN_FONT_BYTES)
    }

    @Test
    fun `T2-F01-01 to T2-F01-03 boundary scanner rejects synthetic Android and feature violations`(
        @TempDir tempDir: File,
    ) {
        val badImportFile = File(tempDir, "BadEngineImport.kt")
        val androidPkg = "android" + ".util.Log"
        badImportFile.writeText(
            """
            package test
            import $androidPkg
            class BadEngineImport
            """.trimIndent(),
        )
        assertThat(scanAndroidViolations(tempDir)).isNotEmpty()

        val badFqcnFile = File(tempDir, "BadFqcn.kt")
        val androidNet = "android" + ".net.Uri"
        badFqcnFile.writeText(
            """
            package test
            fun x() = "$androidNet"
            """.trimIndent(),
        )
        badImportFile.delete()
        assertThat(scanAndroidViolations(tempDir)).isNotEmpty()

        val fakeFeatureBuild = "implementation(projects.feature.shop)"
        assertThat(hasInterFeatureDependency(fakeFeatureBuild)).isTrue()
        assertThat(hasInterFeatureDependency("implementation(projects.core.engine)")).isFalse()
    }

    @Test
    fun `T2-F01-04 all build scripts use version catalog without hardcoded external coordinates`() {
        val root = E2ePaths.repoRoot()
        val hardcodedDepRegex =
            Regex("""(?:implementation|api|testImplementation)\(\s*"[a-zA-Z0-9._-]+:[a-zA-Z0-9._-]+:""")
        val moduleBuilds =
            root
                .walkTopDown()
                .filter {
                    it.name == "build.gradle.kts" &&
                        !it.path.contains("${File.separator}build${File.separator}")
                }.toList()
        assertThat(moduleBuilds.size).isAtLeast(EXPECTED_BUILD_FILES_MIN)
        moduleBuilds.forEach { buildFile ->
            val content = buildFile.readText(Charsets.UTF_8)
            assertThat(hardcodedDepRegex.containsMatchIn(content)).isFalse()
        }
    }

    private fun scanAndroidViolations(dir: File): List<String> {
        val importPrefix = Regex("""^\s*import\s+(?:android|androidx|com\.android)\.""")
        val fqcnPattern =
            Regex(
                """\b(?:android\.(?:os|content|app|view|graphics|widget|util|provider|text|media|""" +
                    """net|database|webkit|hardware|location|bluetooth|animation|transition|service|""" +
                    """telecom|telephony|security|speech|print|system|icu|opengl|permission|Manifest|R)|""" +
                    """androidx|com\.android)\.""",
            )
        val hits = mutableListOf<String>()
        dir
            .walkTopDown()
            .filter { it.isFile && (it.extension == "kt" || it.extension == "java") }
            .forEach { file ->
                file.readLines(Charsets.UTF_8).forEachIndexed { idx, line ->
                    val trimmed = line.trim()
                    val isComment = trimmed.startsWith("//") || trimmed.startsWith("/*") || trimmed.startsWith("*")
                    if (!isComment && (importPrefix.containsMatchIn(line) || fqcnPattern.containsMatchIn(line))) {
                        hits += "${file.name}:${idx + 1}"
                    }
                }
            }
        return hits
    }

    private fun hasInterFeatureDependency(buildText: String): Boolean =
        Regex("""projects\.feature\.[a-zA-Z0-9_]+""").containsMatchIn(buildText)

    private companion object {
        private const val MIN_FONT_BYTES = 10_000L
        private const val EXPECTED_BUILD_FILES_MIN = 20
    }
}
