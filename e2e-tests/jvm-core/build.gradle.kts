plugins {
    alias(libs.plugins.arrowflow.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

dependencies {
    testImplementation(projects.core.engine)
    testImplementation(projects.core.levelgen)
    testImplementation(projects.core.common)
    testImplementation(testFixtures(projects.core.common))
    testImplementation(projects.tools.levelbake)
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.kotest.property)
    testImplementation(libs.jqwik)
    testImplementation(libs.truth)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.kotlinx.serialization.json)
}

tasks.test {
    val isSkipped = providers.gradleProperty("e2eSkip").orNull == "true"
    val isWindowsHost = System.getProperty("os.name").lowercase().contains("win")
    val levelbakeBinRelPath =
        if (isWindowsHost) {
            "install/levelbake/bin/levelbake.bat"
        } else {
            "install/levelbake/bin/levelbake"
        }
    val binFileProvider = project(":tools:levelbake").layout.buildDirectory.file(levelbakeBinRelPath)
    val repoRootPath = rootProject.projectDir.absolutePath
    val fixturesDirPath =
        rootProject.layout.projectDirectory
            .dir("e2e-tests/fixtures")
            .asFile
            .absolutePath

    onlyIf { !isSkipped }
    dependsOn(":tools:levelbake:installDist")
    systemProperty("arrowflow.repoRoot", repoRootPath)
    systemProperty("arrowflow.fixturesDir", fixturesDirPath)
    doFirst {
        systemProperty("arrowflow.levelbake.bin", binFileProvider.get().asFile.absolutePath)
    }
}
