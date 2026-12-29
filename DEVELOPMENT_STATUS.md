# LifePilot — Development Status

Statuses: Not started · In progress · Implemented · Tested · Verified on physical device

Last updated: 2026-12-29

## Phases

| Phase | Status |
|---|---|
| 0 — Environment audit | Implemented (see ENVIRONMENT_REPORT.md) |
| 1 — Project foundation | Verified on physical device |
| 2 — Core productivity | Tested on emulator; partly re-checked on the physical phone (see below) |
| 3 — Scheduling and reminders | Verified on physical device (Samsung SM-A217F, Android 11) |
| 4 — Goals and habits | Verified on physical device (Samsung SM-A217F, Android 11) |
| 5 — Projects, notes, widgets, app lock, backup | Verified on physical device (Samsung SM-A217F); fingerprint not tried |
| 6 — AI Brain (English first, tool calls, memory, model manager, Sinhala text) | Verified on physical device (Samsung SM-A217F); Sinhala/Singlish free answers weak |
| 7 — Finance and lifestyle | Done (verified on physical device) |
| 8 — Analytics | Done (verified on physical device) |
| 9 — Documents, knowledge search, study and developer helpers | Parts 1 and 2 verified on physical device; part 3 (search by meaning, optional model) verified on physical device with short notes; part 4 (online answers from Wikipedia, off by default) verified on physical device by chat in English |
| 10 — Voice (English first; Sinhala experimental) | Spoken replies and offline speech recognition (whisper.cpp) on physical device; talking used by the user with real commands; male voice; voice history; Sinhala speech not yet tried |
| 10.5 — RoboFace companion (animated face, speaks reminders) | Part 1 (face screen, talk by voice) on physical device; parts 2 to 4 (spoken reminders, settings, check-ins, floating bubble) checked on an emulator, not yet on the phone |
| 10.6 — Phone actions (open apps, alarms, timers, flashlight, volume, settings pages) | Flashlight and opening apps used on the phone by voice; the rest checked on an emulator |
| 11 — Optimization | Tested: long lists, startup, battery at rest measured; battery while talking and several days of use not measured |
| 12 — Final testing and release | Signed release build in daily use on the phone since 2026-12-29 |

## Features

| Feature | Phase | Status |
|---|---|---|
| Onboarding (time format, week start, day rhythm, planning, reminders; skip) | 1 | Verified on physical device |
| Navigation + theme (light/dark/system, 5 accents, wallpaper colours on Android 12+, landscape rail) | 1 | Verified on physical device |
| Room database foundation (tasks, categories, foreign keys, exported schema) | 1 | Verified on physical device |
| Home dashboard (greeting, date, daily progress ring, quick add, Today list, next 7 days, day rhythm, customizable sections) | 2 | Tested |
| Home quick actions: Plan my day, Reminder | 3 | Verified on physical device |
| Home quick actions: Focus, Habit, Goal; Home sections Habits and Goals (can be hidden) | 4 | Verified on physical device |
| Home quick action: Ask AI | 6 | Tested on physical device |
| Tasks: create, edit, delete, duplicate, complete, reopen, undo | 2 | Tested |
| Task fields: priority, status, due date/time, estimate, category, tags, subtasks | 2 | Tested |
| Recurring tasks (daily, weekly, monthly, yearly, custom interval and days) | 2 | Tested |
| Task search, filters (priority, category, tag), sort, views (open/today/upcoming/completed) | 2 | Tested |
| Categories (create, colour, delete keeps tasks) | 2 | Tested |
| Database v2 with migration from v1 | 2 | Tested |
| Database v3 (snooze, last reminder) with migration from v2 and v1 | 3 | Verified on physical device (migration tests on the phone; phone app upgraded from v1) |
| Task reminder in the editor (none, at due time, 5 min – 1 day before; default from settings) | 3 | Verified on physical device |
| Pagination of long task history | 11 | Not needed: 3,000 tasks are read in about 0.3 s on the test phone |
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
| Projects (milestones, linked tasks and notes) | 5 | Verified on physical device |
| Notes and quick capture (Home quick note, link to task or project) | 5 | Verified on physical device |
| **Home screen widget** (added): today's tasks, tick to complete, + to add, "Add widget to Home screen" in More; hides titles when app lock is on | 5 | Verified on physical device (lock hiding unit-tested only) |
| AI Brain (llama.cpp, tools, memory) | 6 | Tested on physical device (Qwen3.5 0.8B and Qwen3 0.6B, Q4_0) |
| **AI actions through tools** (added): create/find tasks, reminders, habits, notes from chat, confirmation before delete or other sensitive actions | 6 | Tested on physical device (add task with date, delete with confirmation, note, habit, focus, remember) |
| **Personal memory** (added): save, view, edit and delete what the AI remembers | 6 | Tested on physical device |
| **Conversation history** (added): list, search, delete chats | 6 | Tested on physical device |
| **AI model manager** (added): import GGUF, size/RAM/CPU check, activate, delete, storage use; download only with approval | 6 | Tested on physical device (add from file picker, header info, activate, delete) |
| **Sinhala and Singlish text input** (added): best effort with small models; tested and reported honestly | 6 | Tested: weak (see below) |
| Personalization (reply language, memory, context size, unload time, battery saver) | 6 | Tested on physical device (reply language, memory) |
| **Finance manager** (added): income, expenses, categories, budgets, savings, monthly report, charts, unusual spending | 7 | Verified on physical device |
| **Lifestyle tracker** (added): water, exercise, sleep schedule, medication reminders (not medical advice) | 7 | Verified on physical device |
| Analytics / Insights (week and month: tasks, habits, focus, spending, health; compared with the same days before) | 8 | Verified on physical device |
| **Weekly summary notification** (last evening of the week, 19:00; can be turned off; lock screen shows no numbers) | 8 | Verified on physical device (notification test on the phone; alarm set for 19:00 Sunday) |
| **"How was my week?"** in the assistant (English, Singlish, Sinhala; no model needed) | 8 | Verified on physical device (English); Singlish/Sinhala unit-tested |
| **Documents** (added): import PDF, Word (.docx), TXT and Markdown; read with page labels; rename, delete | 9 | Verified on physical device |
| Documents: summary, study notes, ask questions with page sources, save as note (needs the AI model) | 9 | Verified on physical device (summary 43 s, answer 27 s on the test phone) |
| **Answers checked against your files** (added): the model must say if the sources have the answer; invented names or numbers are reported as "not found" | 9 | Verified on physical device |
| **Knowledge search** (added): keyword search (BM25) over notes, AI memory and documents, opens the found page | 9 | Verified on physical device |
| **Knowledge search by meaning** (added): with an optional small model the user adds, search also finds related texts with no word in common, also between Sinhala and English; at most 3 extra results, marked "Similar meaning" | 9 | Verified on physical device (release app: adding the model, two test notes found by meaning, an unrelated word finds nothing); long documents not tried |
| Database v9 (documents, document chunks) with migration from v8 and v1 | 9 | Verified on physical device (migration tests on the phone; phone app upgraded from v8) |
| **Study helper** (added): quizzes (multiple choice, score), flashcards, revision plans that become tasks; from a topic or a document; explain topics in the assistant's Study mode | 9 | Verified on physical device (quiz, flashcards); revision plan unit- and screen-tested |
| **Developer helper** (added): assistant Code mode for code, errors, SQL and Git, with code blocks, a checked Git/SQL cheat sheet and a warning on commands that delete work | 9 | Verified on physical device |
| Assistant modes: Chat, My files (answers from notes, memory and documents with sources), Study, Code | 9 | Verified on physical device |
| **Voice** (added): microphone button, offline speech recognition (whisper.cpp), spoken replies (Android TTS), voice history; English first, Sinhala/Singlish experimental | 10 | Spoken replies done; microphone button with offline Whisper recognition (words go into the message box; the answer is spoken when you asked by voice); male voice; voice history (spoken messages marked, "By voice" filter) |
| **RoboFace** (added): animated robot face with expressions driven by the assistant's real state, own screen (opened from Home and from reminders), speaks reminders, optional morning/evening check-ins, optional floating bubble, settings (name, voice, speed, quiet hours) | 10.5 | Part 1 on physical device: full-screen 3D mesh head drawn in code (blue skin under a net of lines, floating lights behind, no picture; new look not yet checked on the phone) that blinks, glows, shows listening rings, a thinking scan line and a happy/sorry moment, and moves its mouth while it speaks; talk by voice with spoken answers (saved in chat history); opened from More and the Assistant. Part 2 checked on an emulator, not yet on the phone: spoken reminders with quiet hours, reminders that open RoboFace, settings (name, quiet hours), morning and evening check-ins, optional floating bubble |
| **Phone actions** (added): "open YouTube", "set an alarm for 6 AM", "torch on", "volume up", "open Wi-Fi settings" by chat or voice, in English, Singlish and Sinhala; no model needed | 10.6 | Checked on an emulator (English); Singlish and Sinhala unit-tested; not yet on the phone |
| Settings / More (tools list, appearance, date/time, day rhythm, planning, focus lengths, reminders status, about done; AI, data, licences not yet) | 1–12 | In progress |
| Backup / restore / export / delete all data (optional AES-256 password) | 5 | Verified on physical device (encrypted backup and restore, wrong password) |
| **App lock (PIN / fingerprint)** (added) | 5 | Verified on physical device (PIN; fingerprint not tried) |
| Localization (all text in string resources; Sinhala/Tamil files not yet) | 1–12 | In progress |

## Added features — scope

1. **Snooze reminders:** notification buttons for 10 min, 1 hour and tomorrow. Uses the same exact-alarm path as reminders.
2. **Focus timer:** Pomodoro-style timer tied to a task, with configurable lengths. It shows an ongoing notification only while a timer runs, and logs focus time for analytics. No permanent service.
3. **Home screen widgets:** "Today" widget listing tasks, with tap to complete. Built with Jetpack Glance (Apache 2.0). Updates on data change, no polling.
4. **App lock:** optional PIN or fingerprint via AndroidX Biometric (Apache 2.0). Locks on app open and after a configurable time in background.

### Added on 2026-12-26 from the extended feature list

5. **AI actions, memory, conversation history, model manager** (Phase 6). Every action the AI offers calls real app code; no faked results. Simple things (lists, counts, dates) use normal code, not the model.
6. **Finance and lifestyle** (Phase 7). Normal app code; all data stays on the phone. Lifestyle reuses the habit and reminder system.
7. **Documents, knowledge search, study and developer helpers** (Phase 9). Same model, different prompts and tools. Quality is limited by the small models a 3.6 GB phone can run.
8. **Voice** (Phase 10). English first. Sinhala speech recognition and Singlish are experimental: offline Sinhala recognition is weak, and Sinhala spoken replies need an offline Sinhala voice on the phone. Each is tested separately on the device and reported as found.
9. **RoboFace** (Phase 10.5, added 2026-12-26). Comes after Voice because it speaks and listens through it. It adds no AI, voice or reminder code of its own: the assistant publishes one shared state (idle, listening, thinking, speaking, success, error) and RoboFace only draws it; voice comes from the Phase 10 module; reminders open its screen through the existing notification path. The face is a small mesh whose lighting is painted once and whose points move on a normal canvas, not a 3D engine, so it stays light on a 3.6 GB phone. Check-ins use scheduled notifications, never a running AI. The floating bubble is optional and the app works fully without overlay permission; while it is on, it needs a small service with a quiet notification. Checked for speed and battery in Phase 11.
10. **Phone actions** (Phase 10.6, added 2026-12-28). A fixed list, recognised by rules and never by the model. Android does not let apps switch Wi-Fi, Bluetooth or mobile data, so those open the settings page. Calls and messages may come later and must always ask first. Reading the screen or tapping in other apps is left out on purpose.
11. Extra screens go into the More tab, so the bottom bar stays simple.

## Known gaps in Phase 9 so far

- The 0.8B model makes mistakes: about half the quiz questions in a test were good; one had a doubtful answer. Screens say the AI can be wrong. Quiz and flashcards from a typed topic come from the model's own knowledge, and say so.
- Long documents: summaries and quizzes read parts spread from start to end (about 3,600 characters), and say so.
- Speed on the test phone: summary about 45 s, answer about 30 s, quiz about 70 s, flashcards about 60 s.

- Scanned PDFs (pictures of pages) have no text and are refused with a clear message; there is no OCR.
- Search by meaning needs an extra model (132 MB) that the user adds; without it search matches words only. The model is small: in a test of 44 searches the right text was first in 32 and among the results in 36. New texts are made ready only while Documents and search is open (about half a second per part of a document).
- Word forms: a light English rule set ("rebasing" finds "rebase"); Sinhala words must match as typed.
- Old .doc Word files, .odt and slides are not supported.

## Known gaps after Phase 8

- The weekly summary alarm was checked on the phone (set for Sunday 19:00) and the notification was shown by a device test; the real alarm firing at 19:00 has not been watched yet. If the phone is off at that time, that week's summary is skipped.
- Insights reads all tasks and focus sessions each time; fine for now, to be checked with large data in Phase 11.
- No Insights card on the Home screen yet.

## Known gaps after Phase 7

- Money: one currency for the whole app; changing it does not convert amounts (only currencies with the same decimals are offered). No recurring entries, no export to a spreadsheet, no assistant tool to log spending by chat yet.
- Lifestyle: water and bedtime reminders were checked by unit tests and alarm scheduling on the phone; only the medicine reminder was watched firing on the phone. Exercise and water entries can only be logged for today. No Home screen card for water or medicine yet.
- Neither is on the Home dashboard or in the widget yet.

## Known gaps after Phase 5

- **Fingerprint unlock** was not tried (it needs the owner's finger); PIN unlock is verified.
- **Widget while app lock is on** (titles hidden) is unit-tested, not tried on the phone.
- **Widget row count** follows the widget's size; rows that do not fit are counted in "+N more in the app".
- **File picker taps** can be blocked by another app's floating icon (Android safety rule); keyboard or removing the floating icon works.

## Known gaps in Phase 6 so far

- **Speed on the test phone** (3.9 GB, no fast AI maths): the model loads in 5–8 s. Opening the chat reads the fixed start of the prompt in advance (about 25 s, while the user types); after that a reply takes about 7–15 s. Without that head start the first reply takes about 35–45 s.
- **Sinhala and Singlish:** commands the app understands itself (tasks, reminders) work. Free questions in Singlish get confused or off-topic replies from the 0.8B model, and its Sinhala script output is often garbled. Recorded as weak; a bigger model would need more memory than this phone has.
- **Dates from the model:** the model sometimes gives a date the user never said. The app keeps the model's date only if all its words are in the user's message; otherwise it reads the date from the user's own message, or sets none.
- **Sinhala reply setting:** app messages (confirmations, errors) now follow it, tested on the phone. Long Sinhala answers could loop on one sentence; a loop guard now stops them (tested on the phone).
- **Two items with the same name:** "Which one?" now shows a button per item, with dates for tasks with the same name. Tested on the phone (tap a button, then confirm).
- **File picker and other apps' floating icons:** Android's file picker ignores taps while another app draws a floating icon on screen (a system safety rule). Seen on the test phone; not a LifePilot bug.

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
- **Samsung "sleeping apps"**: reminders arrived on time with the default battery setting during a short test; a multi-day test is planned for Phase 11.
- The notification has the three snooze buttons from the scope (Android shows at most three actions); to complete the task, tap the notification and mark it done.
- The task list loads all tasks at once. Fine for hundreds of tasks; paging comes in Phase 11.
- Language choice in onboarding shows English only; Sinhala and Tamil are not translated yet.
- The Assistant tab shows an honest "being built" message.
- Startup times so far are from debug builds only (see PERFORMANCE_REPORT.md).
