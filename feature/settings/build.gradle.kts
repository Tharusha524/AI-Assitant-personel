plugins {
    id("lifepilot.android.feature")
}

android {
    namespace = "com.lifepilot.feature.settings"
}

dependencies {
    // Reminder permissions, and keeping alarms right after a restore or delete.
    implementation(project(":core:notifications"))
    implementation(libs.androidx.biometric)
}
