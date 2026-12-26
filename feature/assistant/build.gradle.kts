plugins {
    id("lifepilot.android.feature")
}

android {
    namespace = "com.lifepilot.feature.assistant"
}

dependencies {
    implementation(project(":agent"))
    implementation(project(":core:llm"))
}
