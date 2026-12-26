plugins {
    id("lifepilot.android.library")
    id("lifepilot.android.compose")
    id("lifepilot.android.hilt")
}

android {
    namespace = "com.lifepilot.feature.widget"
}

dependencies {
    implementation(project(":core:common"))
    implementation(project(":core:notifications"))
    implementation(project(":domain"))

    // Jetpack Glance (Apache 2.0): home screen widgets written like Compose.
    implementation(libs.androidx.glance.appwidget)
    implementation(libs.androidx.glance.material3)
    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.coroutines.android)
}
