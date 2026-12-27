plugins {
    id("lifepilot.android.library")
    id("lifepilot.android.hilt")
}

android {
    namespace = "com.lifepilot.core.voice"
}

// Voice on the phone: spoken replies through Android text-to-speech (voices already on the
// phone, nothing downloaded). Offline speech recognition (whisper.cpp) is added here later.
dependencies {
    implementation(project(":domain"))
    implementation(libs.kotlinx.coroutines.android)

    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.kotlinx.coroutines.test)
}
