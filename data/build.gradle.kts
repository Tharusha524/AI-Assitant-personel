plugins {
    id("lifepilot.android.library")
    id("lifepilot.android.hilt")
}

android {
    namespace = "com.lifepilot.data"
}

dependencies {
    api(project(":domain"))
    implementation(project(":core:common"))
    implementation(project(":core:database"))
    implementation(project(":core:datastore"))
    implementation(libs.kotlinx.serialization.json)

    androidTestImplementation(libs.androidx.room.runtime)
    androidTestImplementation(libs.androidx.datastore.preferences)
    androidTestImplementation(libs.kotlinx.coroutines.test)
}
