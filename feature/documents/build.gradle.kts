plugins {
    id("lifepilot.android.feature")
}

android {
    namespace = "com.lifepilot.feature.documents"
}

dependencies {
    // The AI helpers (summaries, questions with sources); plain Kotlin, no other feature.
    implementation(project(":agent"))
}
