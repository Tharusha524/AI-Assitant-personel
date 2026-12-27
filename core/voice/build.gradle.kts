plugins {
    id("lifepilot.android.library")
    id("lifepilot.android.hilt")
}

android {
    namespace = "com.lifepilot.core.voice"
}

// Voice on the phone: spoken replies through Android text-to-speech (voices already on the
// phone, nothing downloaded) and the microphone for offline speech recognition. The speech
// model itself runs in :core:llm (whisper.cpp shares llama.cpp's native libraries); this module
// only sees the domain Transcriber.
dependencies {
    implementation(project(":domain"))
    implementation(libs.kotlinx.coroutines.android)

    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.kotlinx.coroutines.test)
}
