# LifePilot

A private, offline-first personal manager for Android: tasks, planning, calendar, reminders, goals, habits, projects, notes and an on-device AI assistant.

- All data stays on the phone. No account, no ads, no tracking, no paid APIs.
- Uses the internet only for one optional thing, off by default: looking up knowledge questions in Wikipedia.
- Built with Kotlin, Jetpack Compose and Material 3.
- Works fully without the AI component.

## Current state

All planned features are built. The app has tasks, calendar and "Plan my day", reminders, goals, habits, a focus timer, projects, notes, money, lifestyle, insights, documents and study tools, an on-device assistant with memory, offline voice, a talking robot face (RoboFace) and simple phone actions (open an app, alarm, timer, flashlight, volume). See [DEVELOPMENT_STATUS.md](DEVELOPMENT_STATUS.md).

## Build

```powershell
.\build.ps1                    # debug APK -> app/build/outputs/apk/debug/app-debug.apk
.\build.ps1 testDebugUnitTest  # unit tests
```

Full steps: [BUILD_INSTRUCTIONS.md](BUILD_INSTRUCTIONS.md).

## Documents

| File | What it covers |
|---|---|
| [ARCHITECTURE.md](ARCHITECTURE.md) | Modules and how they depend on each other |
| [DEVELOPMENT_STATUS.md](DEVELOPMENT_STATUS.md) | Status of every phase and feature |
| [DEVELOPMENT_LOG.md](DEVELOPMENT_LOG.md) | What was done, when |
| [TESTING_REPORT.md](TESTING_REPORT.md) | Tests that were actually run, and results |
| [PERFORMANCE_REPORT.md](PERFORMANCE_REPORT.md) | Measured performance |
| [BATTERY_REPORT.md](BATTERY_REPORT.md) | Measured battery use |
| [THIRD_PARTY_LICENSES.md](THIRD_PARTY_LICENSES.md) | Libraries and their licences |
| [AI_MODEL_LICENSES.md](AI_MODEL_LICENSES.md) | AI model licences |
| [PRIVACY_POLICY.md](PRIVACY_POLICY.md) | What data is stored and where |
| [ENVIRONMENT_REPORT.md](ENVIRONMENT_REPORT.md) | Development machine and test phone |
