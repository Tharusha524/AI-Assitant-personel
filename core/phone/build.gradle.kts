plugins {
    id("lifepilot.android.library")
    id("lifepilot.android.hilt")
}

android {
    namespace = "com.lifepilot.core.phone"
}

// The assistant's phone actions (open an app, alarm, timer, flashlight, volume, settings pages).
dependencies {
    implementation(project(":domain"))
    implementation(libs.kotlinx.coroutines.android)
}
