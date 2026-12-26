plugins {
    id("lifepilot.android.feature")
}

android {
    namespace = "com.lifepilot.feature.habits"
}

dependencies {
    // Only to check and request the notification permission for habit reminders.
    implementation(project(":core:notifications"))
}
