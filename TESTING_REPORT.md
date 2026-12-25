# LifePilot — Testing Report

Only tests that were actually run are listed.

## Phase 1 — 2026-12-25

### Unit tests (JVM) — 15 passed, 0 failed

| Suite | Tests | Result |
|---|---|---|
| `domain` DayRhythmTest (midnight wrap, night shifts, validation, conversions) | 9 | Passed |
| `core:datastore` PreferencesMapperTest (defaults, full round trip, broken stored values) | 5 | Passed |
| `feature:dashboard` GreetingTest | 1 | Passed |

Command: `.\build.ps1 testDebugUnitTest :domain:test`

### Instrumented tests on the physical phone — 6 passed, 0 failed

Device: Samsung Galaxy A21s (SM-A217F), Android 11.

| Suite | Tests | Result |
|---|---|---|
| `core:database` TaskDaoTest (insert/read, delete category keeps task, open count, delete one) | 4 | Passed |
| `feature:onboarding` OnboardingContentTest (skip, full walk-through saves answers) | 2 | Passed |

Command: `.\build.ps1 :core:database:connectedDebugAndroidTest :feature:onboarding:connectedDebugAndroidTest`

### Manual checks on the physical phone

| Check | Result |
|---|---|
| Install debug APK | Passed |
| First launch shows onboarding, no crash | Passed |
| Time picker opens; chosen time (06:00) is saved | Passed |
| Finishing onboarding opens Home with the saved values | Passed |
| All 5 tabs open | Passed |
| Change theme to Light and accent to Teal; applies at once | Passed |
| Force-stop and reopen: settings kept, onboarding not shown again | Passed |
| Rotate to landscape: no crash, data kept, side rail replaces bottom bar | Passed |
| Wallpaper-colour option hidden on Android 11 (needs Android 12) | Passed |
| Crash log (`adb logcat -b crash`) after all checks | Empty |

### Not tested yet

- Compose UI tests for the Home and Settings screens.
- Emulator runs (not needed while the phone is available).
- Offline mode, reboot recovery, notifications: no feature uses them yet.
