plugins {
    id("com.android.test")
    alias(libs.plugins.arrowflow.quality)
}

android {
    namespace = "com.arrowflow.e2e.instrumented"
    compileSdk = 37
    targetProjectPath = ":app"

    defaultConfig {
        minSdk = 24
        targetSdk = 36
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(libs.androidx.test.ext.junit)
    implementation(libs.androidx.espresso.core)
    implementation(libs.truth)
}

tasks.register("assembleDebugAndroidTest") {
    group = "build"
    description = "Alias for assembleDebug on com.android.test module."
    dependsOn("assembleDebug")
}
