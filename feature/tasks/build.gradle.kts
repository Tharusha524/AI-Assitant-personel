plugins {
    id("lifepilot.android.feature")
}

android {
    namespace = "com.lifepilot.feature.tasks"
}

dependencies {
    // Only to check and request the reminder permissions.
    implementation(project(":core:notifications"))
}
