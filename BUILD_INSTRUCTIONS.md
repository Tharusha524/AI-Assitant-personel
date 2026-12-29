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

The native AI code comes from two git submodules. After cloning, run `git submodule update --init` (llama.cpp and whisper.cpp in `third_party/`).

The speech recognition test (`:core:llm:connectedDebugAndroidTest`) needs a Whisper model, which is never part of the project. Pass the folder that holds one, quoted in PowerShell:

```powershell
.\build.ps1 :core:llm:connectedDebugAndroidTest '-PwhisperTestModelDir=D:/models/whisper'
```

The search-by-meaning test works the same way with '-PmeaningTestModelDir=D:/models/meaning' (see AI_MODEL_LICENSES.md for the file).

Without it the test is skipped.

Run on-device tests per library module only. Never run `connectedDebugAndroidTest` for `:app` or for all modules on a phone with real data: it uninstalls the app and deletes its data.

Debug APK: `app/build/outputs/apk/debug/app-debug.apk` (package `com.lifepilot.app.debug`, so it can sit next to a release build).

## Release build

```powershell
.\build.ps1 :app:assembleRelease     # app/build/outputs/apk/release/app-release.apk
```

It is signed when `keystore.properties` is in the project folder (never committed):

```
storeFile=D:/LifePilot-keys/lifepilot-release.jks
storePassword=...
keyAlias=lifepilot
keyPassword=...
```

Without that file the APK is unsigned. Keep a copy of the key and its password somewhere safe: updates of an installed release only work with the same key.

The release app (`com.lifepilot.app`) is a separate app from the debug one and does not see its data. Move data with More, Your data: back up in the old app, restore in the new one. AI models are not in the backup and must be added again.
