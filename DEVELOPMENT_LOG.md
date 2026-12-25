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
