plugins {
    id("lifepilot.android.library")
    id("lifepilot.android.compose")
}

android {
    namespace = "com.lifepilot.core.designsystem"
}

dependencies {
    // Only the plain preference models (enums, DayRhythm), so components can show them.
    api(project(":domain"))
    api(libs.androidx.compose.material3)
    api(libs.androidx.compose.ui)
    api(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.core.ktx)
}
