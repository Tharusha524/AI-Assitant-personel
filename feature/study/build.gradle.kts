plugins {
    id("lifepilot.android.feature")
}

android {
    namespace = "com.lifepilot.feature.study"
}

dependencies {
    // Quiz, flashcard and revision-topic writing; plain Kotlin, no other feature.
    implementation(project(":agent"))
}
