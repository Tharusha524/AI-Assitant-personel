plugins {
    id("lifepilot.android.feature")
}

android {
    namespace = "com.lifepilot.feature.roboface"
}

dependencies {
    // The assistant, its shared presence state and voice; plain Kotlin, no other feature.
    implementation(project(":agent"))
    // Says a tapped reminder with the same rules as the reminders themselves.
    implementation(project(":core:notifications"))
    implementation(libs.androidx.core.ktx)
}
