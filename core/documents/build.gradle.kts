plugins {
    id("lifepilot.android.library")
    id("lifepilot.android.hilt")
}

android {
    namespace = "com.lifepilot.core.documents"
}

// Reads text out of files the user imports (TXT, Markdown, DOCX, PDF). Everything runs on the
// phone; nothing is uploaded.
dependencies {
    implementation(project(":domain"))
    implementation(libs.kotlinx.coroutines.android)
    // PDF text (Apache 2.0).
    implementation(libs.pdfbox.android)

    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.kotlinx.coroutines.test)
}
