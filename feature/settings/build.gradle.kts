plugins {
    id("lifepilot.android.feature")
}

android {
    namespace = "com.lifepilot.feature.settings"
}

dependencies {
    // Only to show and fix the reminder permissions.
    implementation(project(":core:notifications"))
}
