# LifePilot — Battery Report

No battery measurements yet. Battery use will be measured on the physical phone in Phase 11 (Optimization) (Android Studio profiler and `dumpsys batterystats`), once the AI assistant exists.

## Design rules

- No background services, WorkManager jobs, wake locks or polling. Screens refresh on resume.
- Data streams stop 5 seconds after their screen leaves view.
- **Reminders (Phase 3):** one `AlarmManager` alarm per upcoming reminder, at most 100, set only when a reminder changes. Nothing runs between alarms. When an alarm fires, the app starts, reads one task, posts one notification and stops; the receivers finish in milliseconds.
- **Habit reminders (Phase 4):** one alarm per habit with a reminder, for the next day it is still to do. Same pattern as task reminders.
- **Focus timer (Phase 4):** no service and no wake lock. One alarm at the planned end; the countdown in the notification is drawn by the system. The timer screen updates once a second only while it is on screen.

## Observations on the Samsung SM-A217F (Android 11), 2026-12-26

- With LifePilot under the default "Optimized" battery setting, the process killed and the phone dozing with the screen off, reminders were posted 1.6–3.7 seconds after their set time (four reminders checked).
- Samsung can still put rarely used apps into "sleeping apps", which may block alarms. Settings > Reminders shows the battery state and links to the system page where the user can turn optimization off. A longer test (overnight, app unused for days) is planned for Phase 11.
- Phase 4: a habit reminder was delivered at its set time to the nearest few milliseconds, and a focus break's end alarm 4 ms after its planned end, both with the app process killed.
