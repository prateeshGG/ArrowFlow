plugins {
    alias(libs.plugins.arrowflow.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
    application
}

application {
    mainClass.set("com.arrowflow.tools.levelbake.LevelBakeMainKt")
}

dependencies {
    implementation(projects.core.engine)
    implementation(projects.core.levelgen)
    implementation(projects.core.common)
    implementation(libs.kotlinx.serialization.json)
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.truth)
}
