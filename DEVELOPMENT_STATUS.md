# LifePilot — Development Status

Statuses: Not started · In progress · Implemented · Tested · Verified on physical device

Last updated: 2026-12-25

## Phases

| Phase | Status |
|---|---|
| 0 — Environment audit | Implemented (see ENVIRONMENT_REPORT.md) |
| 1 — Project foundation | Verified on physical device |
| 2 — Core productivity | Not started |
| 3 — Scheduling and reminders | Not started |
| 4 — Goals and habits | Not started |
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
| Home dashboard (greeting, date and day-rhythm card done; tasks, progress, quick actions not yet) | 2 | In progress |
| Tasks (CRUD, subtasks, recurrence, search, filter, sort) | 2 | Not started |
| Scheduling engine | 3 | Not started |
| Calendar (day/week/month/agenda) | 3 | Not started |
| Reminders and notifications | 3 | Not started |
| **Snooze reminders from notification** (added) | 3 | Not started |
| Goals and milestones | 4 | Not started |
| Habit tracking | 4 | Not started |
| **Focus timer (Pomodoro)** (added) | 4 | Not started |
| Projects | 5 | Not started |
| Notes and quick capture | 5 | Not started |
| **Home screen widgets** (added) | 5 | Not started |
| AI Brain (llama.cpp, tools, memory) | 6 | Not started |
| Personalization | 6 | Not started |
| Analytics | 7 | Not started |
| Settings (appearance, date/time, day rhythm, planning, about done; notifications, AI, data, licences not yet) | 1–9 | In progress |
| Backup / restore / export / delete all data | 5 | Not started |
| **App lock (PIN / fingerprint)** (added) | 5 | Not started |
| Localization (all text in string resources; Sinhala/Tamil files not yet) | 1–9 | In progress |

## Added features — scope

1. **Snooze reminders:** notification buttons for 10 min, 1 hour and tomorrow. Uses the same exact-alarm path as reminders.
2. **Focus timer:** Pomodoro-style timer tied to a task, with configurable lengths. It shows an ongoing notification only while a timer runs, and logs focus time for analytics. No permanent service.
3. **Home screen widgets:** "Today" widget listing tasks, with tap to complete. Built with Jetpack Glance (Apache 2.0). Updates on data change, no polling.
4. **App lock:** optional PIN or fingerprint via AndroidX Biometric (Apache 2.0). Locks on app open and after a configurable time in background.

## Known gaps after Phase 1

- Language choice in onboarding shows English only; Sinhala and Tamil are not translated yet.
- Tasks, Calendar and Assistant tabs show an honest "being built" message.
- Startup times so far are from debug builds only (see PERFORMANCE_REPORT.md).
