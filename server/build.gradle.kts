plugins {
    alias(libs.plugins.arrowflow.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
    application
}

application {
    mainClass.set("com.arrowflow.server.ServerMainKt")
}

dependencies {
    implementation(projects.core.engine)
    implementation(projects.core.levelgen)
    implementation(projects.core.common)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.core)

    implementation(libs.ktor.server.netty)
    implementation(libs.ktor.server.content.negotiation)
    implementation(libs.ktor.server.status.pages)
    implementation(libs.ktor.server.call.logging)
    implementation(libs.ktor.server.openapi)
    implementation(libs.ktor.serialization.kotlinx.json)
    implementation(libs.ktor.client.cio)
    implementation(libs.ktor.client.content.negotiation)

    implementation(libs.logback.classic)
    implementation(libs.hikari)
    implementation(libs.postgresql)
    implementation(libs.flyway.core)
    implementation(libs.flyway.database.postgresql)
    implementation(libs.jedis)
    implementation(libs.firebase.admin)

    testImplementation(testFixtures(projects.core.common))
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.truth)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.ktor.server.test.host)
    testImplementation(libs.ktor.client.mock)
    testImplementation(libs.testcontainers.core)
    testImplementation(libs.testcontainers.postgresql)
    testImplementation(libs.testcontainers.junit.jupiter)
}

val withDocker = providers.gradleProperty("withDocker").orNull == "true"

tasks.test {
    useJUnitPlatform {
        if (!withDocker) {
            excludeTags("testcontainers")
        }
    }
}

tasks.register<Test>("integrationTest") {
    group = "verification"
    description = "Runs Testcontainers Postgres and Redis integration tests for :server."
    val testSourceSet = sourceSets.test.get()
    testClassesDirs = testSourceSet.output.classesDirs
    classpath = testSourceSet.runtimeClasspath
    useJUnitPlatform {
        includeTags("testcontainers")
    }
    shouldRunAfter(tasks.test)
}
