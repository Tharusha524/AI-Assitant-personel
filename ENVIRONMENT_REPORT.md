# LifePilot — Environment Report (Phase 0)

Date: 2026-12-25
Project folder: `D:\personal AI assitant` (was empty before this phase)

## Machine

| Item | Found |
|---|---|
| OS | Windows 10 Pro 10.0.19045, 64-bit |
| CPU | Intel Core i5-1135G7 (4 cores / 8 threads) |
| RAM | 16 GB |
| Internet | Working (Google Maven and Maven Central reachable) |

## Disk space

| Drive | Free | Note |
|---|---|---|
| C: | **467 MB (100% full)** | **Risk.** Builds must not write caches to C:. |
| D: | 184 GB | Project source lives here. |
| E: | 276 GB | Android SDK, JDK 17 and Gradle home live here. |

**Decision:** every build runs with `GRADLE_USER_HOME=E:\gradle-home`. The default `C:\Users\Tharusha\.gradle` (980 MB) is not used.

## Java / JDK

| Item | Found |
|---|---|
| `java` on PATH | Oracle JDK 24.0.1 (too new for safe Android builds) |
| `JAVA_HOME` | Not set |
| JDK 17 | `E:\jdk17\jdk-17.0.20+8` (Eclipse Temurin) |

**Decision:** builds use JDK 17 from `E:\jdk17\jdk-17.0.20+8`, set through `JAVA_HOME` in each build command and `org.gradle.java.home`.

## Android SDK (`ANDROID_HOME=E:\android`)

| Component | Versions |
|---|---|
| Platforms | android-30, 33, 35, 36 |
| Build tools | 30.0.3, 35.0.0, 36.0.0 |
| Platform tools (adb) | Installed, on PATH |
| Command-line tools | latest |
| NDK | 27.0.12077973, 27.1.12297006 (needed for llama.cpp) |
| CMake | 3.22.1 (needed for llama.cpp) |
| Emulator | 37.3, WHPX acceleration usable |
| System image | android-35 google_apis x86_64 |
| AVD | `Medium_Phone` |

## Android Studio

Config folders for Android Studio 2025.1.4 and 2025.2.2 exist, but no install was found in the usual places. **This is not a blocker:** the project builds from the command line with the Gradle wrapper. Android Studio is only needed for the profiler in Phase 11 (Optimization).

## Gradle and Kotlin (cached in `E:\gradle-home`)

| Item | Cached versions |
|---|---|
| Gradle wrapper | 9.3.1 |
| Android Gradle Plugin | up to 8.13.1 |
| Kotlin Gradle plugin | 2.1.20, 2.2.21 |
| KSP | 2.2.21-2.0.5 |
| Compose BOM | 2025.09.01 |
| Material 3 | 1.4.0 |
| Navigation Compose | 2.9.5 |
| Room | 2.5.0 (will download a newer one) |
| Hilt | Not cached (will download) |

## Devices

| Item | Status |
|---|---|
| Physical Android phone | **Connected** (rechecked 2026-12-25): Samsung Galaxy A21s (SM-A217F) |
| Emulator | Available (`Medium_Phone`, API 35) |

### Physical phone details

| Item | Value |
|---|---|
| Model | Samsung Galaxy A21s (SM-A217F) |
| Android | 11 (API 30) |
| CPU ABI | arm64-v8a |
| RAM | 3.6 GB |
| Free storage | **2.1 GB of 52 GB (96% full)** |

**Effects:**
- This is a low-end, 4 GB RAM phone. It is a good test for the low-resource profile.
- For the AI, only a very small model (about 0.5–1.5B parameters, roughly 0.4–1 GB file) is realistic here. Speed must be measured, not assumed.
- Storage is tight. The app is fine, but an AI model download needs free space first.
- Samsung's battery management can delay background work. Reminder reliability must be tested on this phone.

## Git

Git 2.52.0 is available. The project folder was not a repository; it was set up as one in this phase.

## Planned build setup for Phase 1

| Setting | Choice | Why |
|---|---|---|
| Language | Kotlin 2.2.21 | Cached, current |
| Build | Gradle wrapper + Kotlin DSL + version catalog | Spec requirement |
| AGP | 8.13.x (newer if needed for Gradle 9) | Cached |
| compileSdk / targetSdk | 36 | Installed |
| minSdk | 26 (Android 8.0) | Covers nearly all phones; needed for notification channels and java.time |
| JDK | 17 | Supported by AGP |
| DI | Hilt | Spec requirement |
| Annotation processing | KSP | Faster than kapt |

## Risks

1. **C: is full.** If any tool writes there, builds can fail. Caches are moved to E:.
2. **Phone storage is 96% full and RAM is 3.6 GB.** Limits the AI model size; free space before installing a model.
3. **llama.cpp native build** (Phase 6) is the hardest part. NDK and CMake are installed, which lowers the risk.
