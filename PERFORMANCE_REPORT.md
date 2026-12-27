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
