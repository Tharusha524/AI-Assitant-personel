plugins {
    id("lifepilot.android.library")
    id("lifepilot.android.hilt")
}

android {
    namespace = "com.lifepilot.core.llm"
    defaultConfig.consumerProguardFiles("consumer-rules.pro")
    // NDK and CMake installed on E: (see ENVIRONMENT_REPORT.md).
    ndkVersion = "27.1.12297006"

    defaultConfig {
        ndk {
            // Phones only. The emulator (x86_64) is left out to halve the native build time;
            // the AI screens there say the engine is not available.
            abiFilters += listOf("arm64-v8a")
        }
        externalNativeBuild {
            cmake {
                arguments += listOf(
                    "-DCMAKE_BUILD_TYPE=Release",
                    "-DBUILD_SHARED_LIBS=ON",
                    "-DLLAMA_BUILD_COMMON=ON",
                    "-DLLAMA_BUILD_TESTS=OFF",
                    "-DLLAMA_BUILD_TOOLS=OFF",
                    "-DLLAMA_BUILD_EXAMPLES=OFF",
                    "-DLLAMA_BUILD_SERVER=OFF",
                    "-DLLAMA_BUILD_APP=OFF",
                    "-DLLAMA_OPENSSL=OFF",
                    "-DLLAMA_SUBPROCESS=OFF",
                    // Several CPU variants, the best one picked on the phone at run time.
                    "-DGGML_NATIVE=OFF",
                    "-DGGML_BACKEND_DL=ON",
                    "-DGGML_CPU_ALL_VARIANTS=ON",
                    "-DGGML_LLAMAFILE=OFF",
                    "-DGGML_OPENMP=OFF",
                )
                cppFlags += "-O3"
            }
        }
    }

    // The CPU variants are found as files in the native folder, so the test app unpacks its
    // native libraries like the app does.
    packaging.jniLibs.useLegacyPackaging = true

    // The speech test needs a Whisper model. Models are never in the project: pass the folder
    // that holds one, for example -PwhisperTestModelDir=D:/models/whisper (see BUILD_INSTRUCTIONS.md).
    providers.gradleProperty("whisperTestModelDir").orNull?.let { dir ->
        sourceSets.getByName("androidTest").assets.srcDir(dir)
    }

    // The same for the meaning-search test: -PmeaningTestModelDir=D:/models/meaning
    providers.gradleProperty("meaningTestModelDir").orNull?.let { dir ->
        sourceSets.getByName("androidTest").assets.srcDir(dir)
    }

    externalNativeBuild {
        cmake {
            path("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }
}

dependencies {
    implementation(project(":domain"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.coroutines.android)

    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.kotlinx.coroutines.test)
}
