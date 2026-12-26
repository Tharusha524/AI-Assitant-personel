plugins {
    id("lifepilot.jvm.library")
}

// The assistant's brain without Android: understanding requests, choosing tools, checking
// arguments and asking for confirmation. Pure Kotlin, so it is tested on the computer with a
// fake language model.
dependencies {
    implementation(project(":domain"))
    implementation(project(":core:common"))
    implementation(libs.javax.inject)
    implementation(libs.kotlinx.serialization.json)

    testImplementation(libs.kotlinx.coroutines.test)
}
