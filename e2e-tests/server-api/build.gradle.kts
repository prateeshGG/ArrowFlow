plugins {
    alias(libs.plugins.arrowflow.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

dependencies {
    testImplementation(projects.server)
    testImplementation(projects.core.engine)
    testImplementation(projects.core.levelgen)
    testImplementation(projects.core.common)
    testImplementation(testFixtures(projects.core.common))
    testImplementation(libs.ktor.server.test.host)
    testImplementation(libs.ktor.client.content.negotiation)
    testImplementation(libs.ktor.serialization.kotlinx.json)
    testImplementation(libs.testcontainers.core)
    testImplementation(libs.testcontainers.postgresql)
    testImplementation(libs.testcontainers.junit.jupiter)
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.truth)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.kotlinx.serialization.json)
}

val testSourceSet = sourceSets.test.get()

tasks.register<Test>("contractTest") {
    group = "verification"
    description = "Runs Docker-free Ktor embedded contract tests."
    val isSkipped = providers.gradleProperty("e2eSkip").orNull == "true"
    val repoRootPath = rootProject.projectDir.absolutePath
    val fixturesDirPath =
        rootProject.layout.projectDirectory
            .dir("e2e-tests/fixtures")
            .asFile
            .absolutePath

    onlyIf { !isSkipped }
    testClassesDirs = testSourceSet.output.classesDirs
    classpath = testSourceSet.runtimeClasspath
    useJUnitPlatform {
        includeTags("ktor-embedded")
    }
    systemProperty("arrowflow.repoRoot", repoRootPath)
    systemProperty("arrowflow.fixturesDir", fixturesDirPath)
}

tasks.register<Test>("integrationTest") {
    group = "verification"
    description = "Runs Testcontainers and load integration tests."
    val isSkipped = providers.gradleProperty("e2eSkip").orNull == "true"
    val repoRootPath = rootProject.projectDir.absolutePath
    val fixturesDirPath =
        rootProject.layout.projectDirectory
            .dir("e2e-tests/fixtures")
            .asFile
            .absolutePath

    onlyIf { !isSkipped }
    testClassesDirs = testSourceSet.output.classesDirs
    classpath = testSourceSet.runtimeClasspath
    useJUnitPlatform {
        includeTags("testcontainers", "load")
    }
    // TODO(Wave B3a): Remove once Testcontainers & load tests land in Wave B3a.
    failOnNoDiscoveredTests.set(false)
    systemProperty("arrowflow.repoRoot", repoRootPath)
    systemProperty("arrowflow.fixturesDir", fixturesDirPath)
}

tasks.test {
    val isSkipped = providers.gradleProperty("e2eSkip").orNull == "true"
    val withDocker = providers.gradleProperty("withDocker").orNull == "true"
    val repoRootPath = rootProject.projectDir.absolutePath
    val fixturesDirPath =
        rootProject.layout.projectDirectory
            .dir("e2e-tests/fixtures")
            .asFile
            .absolutePath

    onlyIf { !isSkipped }
    useJUnitPlatform {
        if (!withDocker) {
            excludeTags("testcontainers", "load")
        }
    }
    systemProperty("arrowflow.repoRoot", repoRootPath)
    systemProperty("arrowflow.fixturesDir", fixturesDirPath)
}
