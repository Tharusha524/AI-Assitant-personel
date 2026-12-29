# LifePilot — Performance Report

Numbers here are measured, never estimated.

## Phase 1 — 2026-12-25 (debug build, indicative only)

Device: Samsung Galaxy A21s (SM-A217F), Android 11. Measured with `adb shell am start -W` (TotalTime).

| Measurement | Result | Note |
|---|---|---|
| Launch straight after install | 6.7 s, 7.4 s | Debug build, first run after install (code not yet optimised by Android) |
| Launch after force-stop | 1.25 s | Debug build |
| Debug APK size | 20.3 MB | Unshrunk; includes the full Material icon set |

Debug builds are much slower than release builds, so these numbers are not the app's real startup time. Release-build startup, memory, frame timing and database timing will be measured in Phase 11 (Optimization) with release builds and baseline profiles.

## Phase 11 — 2026-12-28

Samsung Galaxy A21s unless said otherwise. Another app (Gmail) was using about two of the eight cores during these measurements, so the numbers are on the slow side.

| Measurement | Result |
|---|---|
| Opening the debug app after a force-stop | 7.8, 7.8, 7.9, 8.0 s (Android had not compiled it at all) |
| Reading 3,000 tasks from the database | 0.50 s the first time, then 0.28 to 0.29 s |
| RoboFace | about 50 frames a second (was 17) |
| Writing down a spoken command | 1.8 s, plus 1 s of quiet to notice the end |
| First words of the voice | 8.8 s cold; "OK." within 1.8 s once warm |
| Release app size | 18.6 MB (debug 43.8 MB) |
| Opening the release app, **emulator only** | 1.5 to 2.2 s |

Not measured: the release build on the phone.

## 2026-12-29 — Release build and search by meaning, Samsung Galaxy A21s

| Measurement | Result |
|---|---|
| Opening the release app after a force-stop | 1.0, 0.9, 0.7 s |
| AI answer in the release app ("What is the capital of Japan?") | 5.6 s, model already loaded |
| Meaning model: loading | 0.9 s |
| Meaning model: one part of a document (1,000 characters) | 0.88 s with 2 threads, 0.46 s with 4, 0.32 s with 6; the app uses 4 |
| Meaning model: one search | 0.03 s, plus loading the first time |
