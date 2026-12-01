plugins {
    alias(libs.plugins.arrowflow.android.library)
    alias(libs.plugins.arrowflow.android.compose)
    alias(libs.plugins.roborazzi)
}

android {
    namespace = "com.arrowflow.e2e.android"

    sourceSets {
        getByName("test").assets.directories.add("${rootProject.projectDir}/core/data/schemas")
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            isReturnDefaultValues = false
        }
    }
}

tasks.withType<Test>().configureEach {
    val isSkipped = providers.gradleProperty("e2eSkip").orNull == "true"
    val repoRootPath = rootProject.projectDir.absolutePath
    val fixturesDirPath =
        rootProject.layout.projectDirectory
            .dir("e2e-tests/fixtures")
            .asFile
            .absolutePath

    onlyIf { !isSkipped }
    systemProperty("arrowflow.repoRoot", repoRootPath)
    systemProperty("arrowflow.fixturesDir", fixturesDirPath)
}

dependencies {
    testImplementation(projects.core.common)
    testImplementation(testFixtures(projects.core.common))
    testImplementation(projects.core.designsystem)
    testImplementation(projects.core.engine)
    testImplementation(projects.core.levelgen)
    testImplementation(projects.core.data)
    testImplementation(projects.core.ads)
    testImplementation(projects.core.billing)
    testImplementation(projects.core.analytics)
    testImplementation(projects.feature.home)
    testImplementation(projects.feature.game)
    testImplementation(projects.feature.daily)
    testImplementation(projects.feature.leaderboard)
    testImplementation(projects.feature.shop)
    testImplementation(projects.feature.settings)
    testImplementation(projects.feature.onboarding)
    testImplementation(libs.junit4)
    testImplementation(libs.truth)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.roborazzi.junit.rule)
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.androidx.compose.material.icons.extended)
    testImplementation(libs.androidx.work.runtime.ktx)
    testImplementation(libs.androidx.work.testing)
    testImplementation(libs.androidx.room.runtime)
    testImplementation(libs.androidx.room.ktx)
    testImplementation(libs.androidx.room.testing)
    testImplementation(libs.androidx.datastore.preferences)
    testImplementation(libs.androidx.test.ext.junit)
    testImplementation(libs.ktor.client.mock)
    testImplementation(libs.ktor.client.content.negotiation)
    testImplementation(libs.ktor.serialization.kotlinx.json)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.kotlinx.serialization.json)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
