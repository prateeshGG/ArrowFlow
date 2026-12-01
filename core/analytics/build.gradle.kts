plugins {
    alias(libs.plugins.arrowflow.android.library)
    alias(libs.plugins.arrowflow.hilt)
}

android {
    namespace = "com.arrowflow.core.analytics"
}

dependencies {
    implementation(projects.core.common)
    implementation(libs.kotlinx.coroutines.android)
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.analytics)
    implementation(libs.firebase.config)

    testImplementation(libs.junit4)
    testImplementation(libs.truth)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.turbine)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.ext.junit)
    testImplementation(testFixtures(projects.core.common))
}
