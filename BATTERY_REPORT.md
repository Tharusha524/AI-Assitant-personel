# LifePilot — Battery Report

No battery measurements yet. Battery use will be measured on the physical phone in Phase 8 (Android Studio profiler and `dumpsys batterystats`), once the AI assistant exists.

## Design rules

- No background services, WorkManager jobs, wake locks or polling. Screens refresh on resume.
- Data streams stop 5 seconds after their screen leaves view.
- **Reminders (Phase 3):** one `AlarmManager` alarm per upcoming reminder, at most 100, set only when a reminder changes. Nothing runs between alarms. When an alarm fires, the app starts, reads one task, posts one notification and stops; the receivers finish in milliseconds.

## Observations on the Samsung SM-A217F (Android 11), 2026-12-26

- With LifePilot under the default "Optimized" battery setting, the process killed and the phone dozing with the screen off, reminders were posted 1.6–3.7 seconds after their set time (four reminders checked).
- Samsung can still put rarely used apps into "sleeping apps", which may block alarms. Settings > Reminders shows the battery state and links to the system page where the user can turn optimization off. A longer test (overnight, app unused for days) is planned for Phase 8.
