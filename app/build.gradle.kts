plugins {
    alias(libs.plugins.arrowflow.android.application)
    alias(libs.plugins.arrowflow.android.compose)
    alias(libs.plugins.arrowflow.hilt)
}

android {
    namespace = "com.arrowflow.app"

    defaultConfig {
        applicationId = "com.arrowflow.app"
        versionCode = 1
        versionName = "0.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildFeatures {
        buildConfig = true
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }
}

dependencies {
    implementation(projects.core.engine)
    implementation(projects.core.levelgen)
    implementation(projects.core.common)
    implementation(projects.core.data)
    implementation(projects.core.ads)
    implementation(projects.core.billing)
    implementation(projects.core.analytics)
    implementation(projects.core.designsystem)

    implementation(projects.feature.home)
    implementation(projects.feature.game)
    implementation(projects.feature.daily)
    implementation(projects.feature.leaderboard)
    implementation(projects.feature.shop)
    implementation(projects.feature.settings)
    implementation(projects.feature.onboarding)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.profileinstaller)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.androidx.hilt.work)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)

    debugImplementation(libs.leakcanary.android)
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    testImplementation(libs.junit4)
    testImplementation(libs.truth)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.compose.ui.test.junit4)
}
