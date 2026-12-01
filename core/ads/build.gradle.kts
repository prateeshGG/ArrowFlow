plugins {
    alias(libs.plugins.arrowflow.android.library)
    alias(libs.plugins.arrowflow.hilt)
}

android {
    namespace = "com.arrowflow.core.ads"
}

dependencies {
    implementation(projects.core.common)
    implementation(projects.core.analytics)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.play.services.ads)
    implementation(libs.google.ump)

    testImplementation(libs.junit4)
    testImplementation(libs.truth)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.turbine)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.ext.junit)
    testImplementation(testFixtures(projects.core.common))
}
