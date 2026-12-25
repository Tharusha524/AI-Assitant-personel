plugins {
    id("lifepilot.android.library")
    id("lifepilot.android.hilt")
}

android {
    namespace = "com.lifepilot.core.datastore"
}

dependencies {
    implementation(project(":domain"))
    implementation(libs.androidx.datastore.preferences)
}
