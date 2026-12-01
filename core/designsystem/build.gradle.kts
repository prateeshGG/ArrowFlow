plugins {
    alias(libs.plugins.arrowflow.android.library)
    alias(libs.plugins.arrowflow.android.compose)
}

android {
    namespace = "com.arrowflow.core.designsystem"
}

dependencies {
    implementation(projects.core.engine)

    api(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.core.ktx)

    debugImplementation(libs.androidx.compose.ui.test.manifest)

    testImplementation(libs.junit4)
    testImplementation(libs.truth)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.compose.ui.test.junit4)
}
