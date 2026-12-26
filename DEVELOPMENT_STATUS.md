# LifePilot — Development Status

Statuses: Not started · In progress · Implemented · Tested · Verified on physical device

Last updated: 2026-12-26

## Phases

| Phase | Status |
|---|---|
| 0 — Environment audit | Implemented (see ENVIRONMENT_REPORT.md) |
| 1 — Project foundation | Verified on physical device |
| 2 — Core productivity | Tested on emulator; partly re-checked on the physical phone (see below) |
| 3 — Scheduling and reminders | Verified on physical device (Samsung SM-A217F, Android 11) |
| 4 — Goals and habits | Verified on physical device (Samsung SM-A217F, Android 11) |
| 5 — Projects and notes | Not started |
| 6 — AI Brain | Not started |
| 7 — Analytics | Not started |
| 8 — Optimization | Not started |
| 9 — Final testing and release | Not started |

## Features

| Feature | Phase | Status |
|---|---|---|
| Onboarding (time format, week start, day rhythm, planning, reminders; skip) | 1 | Verified on physical device |
| Navigation + theme (light/dark/system, 5 accents, wallpaper colours on Android 12+, landscape rail) | 1 | Verified on physical device |
| Room database foundation (tasks, categories, foreign keys, exported schema) | 1 | Verified on physical device |
| Home dashboard (greeting, date, daily progress ring, quick add, Today list, next 7 days, day rhythm, customizable sections) | 2 | Tested |
| Home quick actions: Plan my day, Reminder | 3 | Verified on physical device |
| Home quick actions: Focus, Habit, Goal; Home sections Habits and Goals (can be hidden) | 4 | Verified on physical device |
| Home quick action: Ask AI | 6 | Not started |
| Tasks: create, edit, delete, duplicate, complete, reopen, undo | 2 | Tested |
| Task fields: priority, status, due date/time, estimate, category, tags, subtasks | 2 | Tested |
| Recurring tasks (daily, weekly, monthly, yearly, custom interval and days) | 2 | Tested |
| Task search, filters (priority, category, tag), sort, views (open/today/upcoming/completed) | 2 | Tested |
| Categories (create, colour, delete keeps tasks) | 2 | Tested |
| Database v2 with migration from v1 | 2 | Tested |
| Database v3 (snooze, last reminder) with migration from v2 and v1 | 3 | Verified on physical device (migration tests on the phone; phone app upgraded from v1) |
| Task reminder in the editor (none, at due time, 5 min – 1 day before; default from settings) | 3 | Verified on physical device |
| Pagination of long task history | 8 | Not started |
| Scheduling engine: Plan my day (strategy, work hours, breaks, skip, apply, undo) | 3 | Verified on physical device |
| Calendar (day timeline, week, month, agenda; future repeats shown) | 3 | Verified on physical device |
| Reminders and notifications (exact alarms, tap opens task, rescheduled after reboot/update/clock/zone change) | 3 | Verified on physical device (Android 11; see gaps) |
| **Snooze reminders from notification** (added) | 3 | Verified on physical device |
| Goals and milestones (target date, milestones with dates, linked tasks, progress, complete/archive/delete) | 4 | Verified on physical device |
| Link a task to a goal (task editor; "Add task" from a goal) | 4 | Verified on physical device |
| Habit tracking (every day / some days / times per week, check-in, fix the last 7 days, streaks, 30-day rate, archive) | 4 | Verified on physical device |
| Habit reminders (daily time, only when still to do, "Done" button, rescheduled after reboot/update/clock/zone change) | 4 | Verified on physical device (Android 11; see gaps) |
| **Focus timer (Pomodoro)** (added): focus/break, lengths, optional task, countdown notification, end alarm, "start break/focus" from the notification, stats | 4 | Verified on physical device |
| Database v4 (goals, milestones, habits, habit check-ins, focus sessions, task goal link) with migration from v3 and v1 | 4 | Verified on physical device (migration tests on the phone; phone app upgraded from v3) |
| Projects | 5 | Not started |
| Notes and quick capture | 5 | Not started |
| **Home screen widgets** (added) | 5 | Not started |
| AI Brain (llama.cpp, tools, memory) | 6 | Not started |
| Personalization | 6 | Not started |
| Analytics | 7 | Not started |
| Settings / More (tools list, appearance, date/time, day rhythm, planning, focus lengths, reminders status, about done; AI, data, licences not yet) | 1–9 | In progress |
| Backup / restore / export / delete all data | 5 | Not started |
| **App lock (PIN / fingerprint)** (added) | 5 | Not started |
| Localization (all text in string resources; Sinhala/Tamil files not yet) | 1–9 | In progress |

## Added features — scope

1. **Snooze reminders:** notification buttons for 10 min, 1 hour and tomorrow. Uses the same exact-alarm path as reminders.
2. **Focus timer:** Pomodoro-style timer tied to a task, with configurable lengths. It shows an ongoing notification only while a timer runs, and logs focus time for analytics. No permanent service.
3. **Home screen widgets:** "Today" widget listing tasks, with tap to complete. Built with Jetpack Glance (Apache 2.0). Updates on data change, no polling.
4. **App lock:** optional PIN or fingerprint via AndroidX Biometric (Apache 2.0). Locks on app open and after a configurable time in background.

## Known gaps after Phase 4

- **Phase 4 on the phone, not tried:** the Stop button on the running focus notification (the in-app Stop and the "Focus 25 min" button on the finished notification were tried; both go through the same receiver), habit "times per week" and "some days" reminders on the device (unit-tested), archive/unarchive of a habit, goal archive and reopen.
- **Habit reminder after a restart:** if the phone is off at reminder time, the reminder is shown when the phone starts again only if that was in the last 2 hours. Not tried on the device (no reboot was done).
- **Focus timer without the exact-alarm permission** (Android 12+): the end alert may come a few minutes late, while the countdown in the notification is exact. Opening the app ends a session whose time is up at once.
- **Focus notification on Android 14+** can be swiped away by the user (Android rule for apps without a foreground service). The timer keeps running and ends on time.
- The habit reminder banner in the habit editor is a smaller copy of the task editor's banner (notifications only), to keep feature modules independent.

## Known gaps after Phase 3

- **Phase 2 on the phone:** re-checked on the phone so far: quick add, creating and editing a task with a time, marking done from the editor, Home progress, and all instrumented UI tests (Home, onboarding, editor). Not yet repeated on the phone: search, filters, sort, repeating-task completion, categories, tags, subtasks, delete, duplicate, rotation and process death. These stay "Tested" until then.
- **Android 12+ and 13+ permission flows** (exact-alarm permission page, notification permission dialog) are written and compile, but the phone runs Android 11, which needs neither. To be tried on the Android 15 emulator or a newer phone.
- **Reboot and time-zone change** rescheduling is implemented (receiver tested by code review only). The phone was not rebooted and its time zone not changed during testing. App-update rescheduling was tested on the phone.
- **Samsung "sleeping apps"**: reminders arrived on time with the default battery setting during a short test; a multi-day test is planned for Phase 8.
- The notification has the three snooze buttons from the scope (Android shows at most three actions); to complete the task, tap the notification and mark it done.
- The task list loads all tasks at once. Fine for hundreds of tasks; paging comes in Phase 8.
- Language choice in onboarding shows English only; Sinhala and Tamil are not translated yet.
- The Assistant tab shows an honest "being built" message.
- Startup times so far are from debug builds only (see PERFORMANCE_REPORT.md).
