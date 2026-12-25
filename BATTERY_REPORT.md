# LifePilot — Battery Report

No battery measurements yet. Battery use will be measured on the physical phone in Phase 8 (Android Studio profiler and `dumpsys batterystats`), once reminders and the AI assistant exist.

## Design rules already in place (Phase 1)

- No background services, alarms, WorkManager jobs, wake locks or permissions.
- No polling or timers: screens refresh on resume.
- Data streams stop 5 seconds after their screen leaves view.
