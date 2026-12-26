# LifePilot — Development Log

## 2026-12-25 — Phase 0: Environment audit

- Inspected OS, JDK, Android SDK, NDK, CMake, emulator, Gradle cache, disk and devices. Results in ENVIRONMENT_REPORT.md.
- Found C: drive full (467 MB free). Decided to run all builds with `GRADLE_USER_HOME=E:\gradle-home` and JDK 17 from `E:\jdk17`.
- No physical phone connected; emulator `Medium_Phone` (API 35) is available.
- Added 4 features to the plan: snooze reminders, focus timer, home screen widgets, app lock.
- Set up a Git repository.

## 2026-12-25 — Phase 1: Project foundation

- Recorded the connected test phone (Samsung Galaxy A21s, Android 11, 3.6 GB RAM, storage 96% full).
- Created the multi-module project: app, 6 feature modules, domain, data, 4 core modules, and Gradle convention plugins in `build-logic`.
- Toolchain: Gradle 9.3.1, AGP 8.13.1, Kotlin 2.2.21, KSP, Hilt 2.57.2, Compose BOM 2025.09.01, Room 2.7.2, DataStore 1.1.7. minSdk 26, target 36.
- Added `build.ps1` so builds never write to the full C: drive.
- Built: theme system (light/dark/system, 5 accents, wallpaper colours), adaptive navigation (bottom bar / side rail), onboarding (saved on finish or skip), Home with day-rhythm card, Settings that save instantly, Room database with tasks and categories, Preferences DataStore with safe fallbacks.
- First build passed. Installed and walked through on the phone; fixed the landscape layout (bottom bar took a quarter of the height, now a side rail).
- Tests: 15 unit tests and 6 on-device tests passed. Details in TESTING_REPORT.md.

## 2026-12-26 — Phase 2: Core productivity

- Domain: Task, TaskDraft (normalize + validate), Recurrence (deterministic next date), TaskQuery (views, filters, sort, daily summary). Due dates stored as a date plus minute of day, so they do not shift when the time zone changes.
- Database v2: due date/minute, reminder, recurrence, postponed count; subtasks, tags and task-tag tables with foreign keys and indexes. `MIGRATION_1_2` keeps existing tasks; multi-step writes are Room transactions.
- Repository: create, update, delete, duplicate, complete (creates the next occurrence of a repeating task), undo, reopen, categories.
- UI: Tasks list (search, view chips, filter sheet, sort, undo), full-screen task editor (draft saved through rotation and process death, discard and delete confirmations), real Home dashboard (progress ring, quick add, today, next 7 days, customizable sections).
- The phone stopped being detected over USB (charges, no data). Created emulator `lifepilot_test` on E: and continued there at the user's request.
- Testing found 7 bugs (see TESTING_REPORT.md), all fixed. Final run: 67 tests passed.

## 2026-12-26 — Phase 3: Scheduling and reminders

- Domain: `reminderTrigger` and `ReminderPlanner` (soonest 100 alarms, missed reminders from the last 12 hours), `SnoozeOption` (10 min, 1 hour, next wake-up at least 4 hours away), `DayPlanner` (free time from the day rhythm, three strategies, breaks after 90 minutes of planned work), `calendarEntries` (future repeats for display). 32 new unit tests.
- Database v3: `snoozed_until` and `last_reminder_at` on tasks, `MIGRATION_2_3`, migration tests for 2→3 and 1→3. Repository: snooze, mark reminder shown, `applyDueChanges` (one transaction, returns old values for Undo).
- New module `:core:notifications`: alarms, notification channel and snooze buttons, `ReminderSync`, receivers for alarm, snooze, reboot, app update, clock and zone change, exact-alarm permission change. Tapping a reminder opens the task.
- UI: Calendar tab (day timeline with sleep and work shading, week, month, agenda), Plan my day screen, reminder choices in the editor with an in-place permission banner, Home quick actions (Plan my day, Reminder), Settings > Reminders status rows.
- The phone was detected again over USB; Phase 3 was tested on it (Samsung SM-A217F, Android 11). Found and fixed on the phone: 30-minute calendar blocks hid their time; the week strip had no weekday letters; battery hint was too long.
- Final run: 78 JVM tests and 34 instrumented tests on the phone, all passed.

