import java.util.Properties

plugins {
    id("lifepilot.android.application")
    id("lifepilot.android.compose")
    id("lifepilot.android.hilt")
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.lifepilot.app"

    defaultConfig {
        applicationId = "com.lifepilot.app"
        versionCode = 1
        versionName = "1.0.0"
        vectorDrawables.useSupportLibrary = true
    }

    // keystore.properties is never committed.
    val keystoreFile = rootProject.file("keystore.properties")
    if (keystoreFile.exists()) {
        val key = Properties().apply { keystoreFile.inputStream().use(::load) }
        signingConfigs.create("release") {
            storeFile = file(key.getProperty("storeFile"))
            storePassword = key.getProperty("storePassword")
            keyAlias = key.getProperty("keyAlias")
            keyPassword = key.getProperty("keyPassword")
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            // The key stays outside the project (see BUILD_INSTRUCTIONS.md); without it the APK is unsigned.
            signingConfig = signingConfigs.findByName("release")
        }
    }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
        // llama.cpp picks its CPU code from separate .so files at run time, so they must be
        // unpacked to the app's native library folder.
        jniLibs.useLegacyPackaging = true
    }
}

dependencies {
    implementation(project(":core:common"))
    implementation(project(":core:designsystem"))
    implementation(project(":core:notifications"))
    implementation(project(":core:llm"))
    implementation(project(":core:documents"))
    implementation(project(":core:voice"))
    implementation(project(":core:phone"))
    implementation(project(":core:web"))
    implementation(project(":data"))
    implementation(project(":domain"))
    implementation(project(":agent"))

    implementation(project(":feature:onboarding"))
    implementation(project(":feature:dashboard"))
    implementation(project(":feature:tasks"))
    implementation(project(":feature:calendar"))
    implementation(project(":feature:goals"))
    implementation(project(":feature:habits"))
    implementation(project(":feature:focus"))
    implementation(project(":feature:projects"))
    implementation(project(":feature:notes"))
    implementation(project(":feature:finance"))
    implementation(project(":feature:lifestyle"))
    implementation(project(":feature:analytics"))
    implementation(project(":feature:documents"))
    implementation(project(":feature:study"))
    implementation(project(":feature:widget"))
    // FragmentActivity, for the fingerprint prompt of the app lock.
    implementation(libs.androidx.biometric)
    implementation(project(":feature:assistant"))
    implementation(project(":feature:roboface"))
    implementation(project(":feature:settings"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material3.navigation.suite)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.kotlinx.serialization.json)

    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
