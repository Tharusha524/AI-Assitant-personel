# LifePilot — Build Instructions

## Requirements

| Tool | Version | Location on the dev machine |
|---|---|---|
| JDK | 17 | `E:\jdk17\jdk-17.0.20+8` |
| Android SDK | platform 36, build-tools 36 | `E:\android` |
| Gradle | 9.3.1 (downloaded by the wrapper) | `E:\gradle-home` |

Android Studio is optional.

## Why `build.ps1`

The C: drive on the dev machine is full. `build.ps1` points Java, Gradle's cache, the Android user folder and temp files at D: and E:. If your paths differ, edit the four lines at the top of `build.ps1`.

## Commands (PowerShell, from the project folder)

```powershell
.\build.ps1                                  # debug APK
.\build.ps1 testDebugUnitTest :domain:test   # all unit tests
.\build.ps1 installDebug                     # install on the connected phone
.\build.ps1 :core:database:connectedDebugAndroidTest :feature:onboarding:connectedDebugAndroidTest
                                             # on-device tests (phone connected, USB debugging on)
```

Debug APK: `app/build/outputs/apk/debug/app-debug.apk` (package `com.lifepilot.app.debug`, so it can sit next to a release build).

## Release build

Signing is set up in Phase 12. Until then `assembleRelease` gives an unsigned APK.
