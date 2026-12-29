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

## 2026-12-26 — Phase 4: Goals and habits

- Domain: `Goal`, `Milestone`, `GoalProgress` (milestones and linked tasks count as steps; cancelled tasks left out), `GoalDraft` validation; `Habit`, `HabitSchedule` (every day, some days, times per week), `HabitStats` (current and best streak, 30-day rate, this week), `Habit.nextReminder`; `FocusSession`, `FocusStats`; `FocusTimer` interface. Tasks gained `goalId`. 20 new unit tests.
- Database v4: tables `goals`, `milestones`, `habits`, `habit_checks`, `focus_sessions`, and `tasks.goal_id` (deleting a goal keeps its tasks; deleting a task keeps its focus history). `MIGRATION_3_4`, migration tests 3→4 and 1→4. Repositories for goals, habits and focus with 14 instrumented tests.
- `:core:notifications`: shared `Alarms` helper; `HabitReminderSync` (one alarm per habit, "Done" button, missed reminder after restart within 2 hours); `FocusTimerController` (no service: saved session, system-drawn countdown in an ongoing silent notification, exact end alarm, "finished" alert with "start break/focus"). Reboot/update/clock/zone receiver now also resyncs habits and the timer.
- New modules `:feature:goals`, `:feature:habits`, `:feature:focus`. Task editor: goal picker and a focus button. Home: Focus/Habit/Goal quick actions (scrolling row) and Habits/Goals sections. More tab: Tools list (Habits, Goals, Focus timer) and focus/break lengths; its title is now "More". Tapping a habit or focus notification opens that screen.
- Tested on the phone. Found and fixed: tapping "Add milestone" left the cursor in the previous field; "0 of 1 steps".
- Final run: 100 JVM tests and 63 instrumented tests on the phone, all passed.


## 2026-12-26 — Plan extended

- Added from the extended feature list: AI actions through tools, personal memory, conversation history, AI model manager, Sinhala/Singlish text (Phase 6); finance and lifestyle (Phase 7); documents, knowledge search, study and developer helpers (Phase 9); voice with English first and Sinhala experimental (Phase 10).
- Phases renumbered: Analytics is now 8, Optimization 11, Final testing and release 12.

## 2026-12-26 — Plan extended: RoboFace

- Added Phase 10.5, RoboFace companion, after Voice (it needs voice to speak and listen). It reuses the assistant, voice and reminder modules rather than adding its own copies; see DEVELOPMENT_STATUS.md, added features item 9.

## 2026-12-26 — Phase 6: device testing and fixes

- Tested on the phone: remember, memory edit and delete, delete task with confirmation (reminder alarm removed), note, habit (honest "couldn't find"), focus timer, chat history list/search/delete, model delete, prompt warm-up with Qwen3.5 0.8B (state snapshot for recurrent models).
- Fixed: model unloaded while chatting on "running low" memory signals (now only in background); memory edit put the cursor at the start; chat search results kept a deleted chat; model's invented or missing dates (now checked against the user's own words).
- Added: "Ask AI" on Home. "Plan my day" now uses a calendar icon, so the sparkle icon only means the AI.
- 199 JVM tests pass.
- Then: in-app model import tested; reply language setting now also sets the language of app messages; loop guard for replies that repeat a sentence (Sinhala); "which one?" answers are buttons (tasks, memories, habits) and same-named tasks show their dates; follow-up date words are kept when the model drops them. 204 JVM tests pass.
- Choice buttons tested on the phone. Test tasks, note, memory and this session's test chats removed from the phone. Phase 6 done.

## 2026-12-26 — Phase 5: finished and tested on the phone

- Widget: "Add widget to Home screen" in More (Android's own add dialog). Fixed: the widget read the task list once per drawing session, so for about a minute after a tap it kept showing old data (a tick seemed to do nothing, a new task did not appear); it now watches the data live. Fixed: on Android 11 a tick box inside the scrolling widget list could lose its row; rows are now a plain column sized to the widget, with "+N more".
- Backup and restore: encrypted backup saved, wrong password refused, right password shows the summary, restore put back the same data and reminder alarms. Backup and delete-all texts now mention assistant chats and AI memory (they were always included).
- Fixed an out-of-date backup test (it assumed database version 5). Final run: 204 JVM tests and 79 instrumented tests on the phone, all passed. Phase 5 done.

## 2026-12-27 — Phase 7: Finance and lifestyle

- Money (`:feature:finance`, database v7): first-time currency picker (guessed from the SIM country), income and expenses with categories, month overview (spent, income, left), spending-by-day and by-category charts, monthly budgets with near/over warnings, "above usual" and "large expense" insights from the user's own history, savings goals with add/take out. Amounts are exact (minor units in a Long).
- Lifestyle (`:feature:lifestyle`, database v8): water with daily goal and optional reminders while awake (stop when the goal is met, "+250 ml" on the reminder), exercise with a weekly target (150 min default), sleep schedule from the day rhythm with sleep log, 7-day average and bedtime reminder, medicines with daily times, "Taken" chips and a reminder with a "Taken" button. A note says it is not medical advice.
- Reminders reuse the shared alarm helper and come back after restart, restore and clock changes. Settings live in `UserPreferences.lifestyle` and are included in backups.
- Incident: a full `connectedDebugAndroidTest` (which includes `:app`) uninstalled the app on the user's phone and erased its data. Restored from the 21:57 encrypted backup. From now on, device tests run per library module only.
- Tested on the phone: database upgrades 6→7→8 on real data, money entries, budget warning, savings, water, exercise, sleep, medicine reminder firing at the set minute and "Taken" from the notification, bedtime alarm. Test data removed afterwards.
- 226 JVM tests and the device tests for database, data, finance and lifestyle (74) pass.

## 2026-12-27 — Phase 8: Analytics

- Domain: `PeriodReport` (week or month: tasks done per day, on time, still late, postponed, by category; habit rates with "times per week" spread over the days counted and today counted only once done; focus minutes and top tasks; spending and income; water, exercise, sleep and medicine doses; highlights), compared with the same days of the period before. `AnalyticsReporter` builds it from the existing repositories (no new tables); `WeeklyReport` picks the last evening of the week (19:00).
- `:feature:analytics`: Insights screen in More (week/month, earlier periods, cards for each area, weekly summary switch). Shared `LpColumnChart`, `LpBarRow` and `MoneyFormat` moved to `:core:designsystem`; the Money screen now uses them.
- `:core:notifications`: `WeeklyReportSync` (one alarm, rescheduled after restart and updates; shown only when something was recorded; lock screen shows only "Your weekly summary is ready").
- Assistant: "how was my week" / "last week" in English, Singlish and Sinhala, answered from the same report without the model.
- Fixed old docs that still said Phase 8 for battery and performance work (now Phase 11).
- Tested on the phone: Insights on real data, weekly alarm set for Sunday 19:00 and kept after an update, the summary notification text (device test), "How was my week?" in the assistant. Test chat removed.
- 211 JVM tests (debug and plain JVM modules) and 62 device tests (data 52, Insights 3, Money 5, notifications 2) pass.

## 2026-12-27 — Phase 9, part 1: Documents and keyword search

- Phase 9 split into three parts so each can be tested on its own: (1) documents and keyword search, no AI model needed; (2) AI helpers (summarize, ask questions about documents, study and developer helpers), using part 1's search to pick the text for the model; (3) optional meaning search with a small embedding model, downloaded only with approval.
- `:core:documents`: reads PDF page by page (PdfBox-Android, Apache 2.0), Word .docx (its XML), TXT and Markdown (UTF-8/UTF-16 with BOM, else UTF-8, else Windows-1252). Refuses scanned, password-locked, unknown and broken files with a reason. Counts bytes as it reads, so a wrong size from the file's app cannot get past the 25 MB limit.
- Domain `knowledge/`: `TextChunker` (about 1,000-character parts, broken at paragraphs, then sentences, with overlap; overlap removed again for reading), `KeywordSearch` (BM25, light English word forms, prefixes, Sinhala vowel signs kept), `KnowledgeSearch` over notes, AI memory and documents.
- Database v9: `documents` and `document_chunks` (migration 8→9 and test).
- `:feature:documents`: "Documents and search" in More: import, list, search with snippets and page numbers, reading view that jumps to and highlights the found part, rename, delete. Opening a note or memory result goes to its own screen.
- Fixed during phone testing: "rebasing" did not find "rebase" (word-form rules made consistent, test added); size showed "0 B" when the file's app reported no size (now counted while reading).
- Tested on the phone: database upgrade 8→9 on real data; imported a 2-page PDF and a Word file; searched; opened a result on page 2; deleted. Test documents and files removed afterwards.
- 220 JVM tests (debug and plain JVM modules) and device tests (documents 4, database 15, data 56, documents screen 5) pass.

## 2026-12-27 — Phase 9, part 2: AI helpers

- `agent/knowledge`: one helper for every AI writing job. `SourcePicker` gives the model only what fits (best search hits for a question; parts spread through a document for a summary). Prompts are short and fixed per job. Too-long prompts are retried with less text.
- Documents: ✨ menu on a document with Summary, Study notes, Ask (answers with page chips that open the page), Save as note.
- `:feature:study` (More > Study helper): quiz with score, flashcards, revision plan from an exam date (topics from the model, dates from code, tasks added only after a tap). Works from a typed topic or a document.
- Assistant: Chat / My files / Study / Code chips. Only Chat can run actions. Code blocks shown in a code font; Markdown marks cleaned.
- Found on the phone and fixed: the model invented an answer ("discovered by Virgil von Koenigswald in 1862") for a question the document did not answer. Answers from files now need a "found" flag first, and names or numbers not in the sources make the answer "not found". Quiz options came with "a. b. c." labels that were wrong after shuffling (removed in code); "all of the above" questions keep their order. PDF lines broken mid-sentence are joined on import.
- Code mode gave a wrong and harmful answer on the phone: for "undo my last commit but keep the changes" it suggested `git reset --hard HEAD`, which deletes the changes. Fixed three ways: the prompt now answers how-to questions directly and avoids deleting commands; `DevRecipes`, a small checked cheat sheet of common Git and SQL questions and errors, is added to the prompt when the question matches (the phone then answered `git reset --soft HEAD~1`); and `DangerCheck` puts a red warning under any answer that contains a command that can delete work (reset --hard, push --force, rm -rf, DROP, DELETE/UPDATE without WHERE…).
- Inline `code` shows in a code font; the "From:" line names each file once with its pages ("Biology (p. 1, 3)").
- Checked on the phone: summary, ask with page chips, "not found" for an answer that is not in the file, quiz, flashcards, revision plan (7 tasks added with the right dates, then deleted), Save as note, and the My files, Study and Code modes. Test data was removed afterwards.
- Tests: agent 65 JVM tests; on the phone feature:assistant 3, feature:study 6, feature:documents 8, core:documents 4 (library modules only).
- The model was copied to the app's private folder straight from the computer (one copy on the phone, checksum matched) and turned on in AI models.

## 2026-12-27 — Phase 10, part 1: spoken replies

- `domain/voice`: `Speaker`, `VoiceSettings`, `SpeechText` (what is read aloud: no code, no [1], no links or Markdown; list items become sentences; long text split between sentences). New `:core:voice` with `AndroidSpeaker` (Android text-to-speech, the voice already on the phone; music is lowered while it speaks). Voice settings are kept in their own small file (`voice_settings`), not in backups, like the AI settings.
- Assistant: a speaker button on every answer (tap again to stop); "Speak replies" reads each new answer aloud. AI models and settings has a Voice section: Speak replies, speed (slow, normal, fast), Test voice, and whether a Sinhala voice is on the phone.
- On the phone (Samsung TTS): English speaks, stop works, a new answer stops the one before; a chat answer was read aloud with Speak replies on. No Sinhala voice is installed, so Sinhala answers are shown but not read; the app says so.
- Tests: domain SpeechText 5; on the phone core:voice 3 and feature:assistant 3.
- Next: offline speech recognition with whisper.cpp needs a Whisper model download (about 75 to 150 MB), so it waits for approval.

## 2026-12-27 — Phase 10, part 2: offline speech recognition

- whisper.cpp added as a submodule (`third_party/whisper.cpp`, MIT). Only its model code is built, in `core:llm`'s native build, against llama.cpp's ggml: one ggml in the APK (whisper adds about 1 MB).
- Model: Whisper base, multilingual, Q5_1 (59.7 MB), downloaded with approval, checksum matched, copied into the app's private `files/speech` (one copy). Settings → Voice shows it and can add or delete a model, and choose the language you speak (English, or Sinhala as an experiment).
- Microphone button in the assistant (when the box is empty). Recording stops after a 1.3 s pause, after 7 s with no speech, or at 30 s; ✓ finishes early, ✕ cancels. The words go into the message box to check before sending; an answer to a spoken question is read aloud. Audio stays in memory and is never saved.
- On the phone: a sentence made by the phone's own voice was written down word for word ("Remind me to call my mother tomorrow at 6 in the evening.") in about 1.7 to 2.1 s for 3.2 s of speech. On silence Whisper wrote "you"; such made-up words are now removed. Microphone permission is asked only on first tap (allowed "only this time" during testing). "I didn't hear anything" shows when nothing was said.
- Fixed: the assistant's messages (no voice, nothing heard) were cancelled before they showed.
- Tests: domain ListeningTest 6; on the phone core:llm 2 (Whisper), feature:assistant 5, core:voice 3.
- Not done yet: a test with a real person talking, Sinhala speech, and voice history.


## 2026-12-27 — Phase 10.5, part 1: RoboFace screen

- New `:feature:roboface`. A full-screen dark face you talk to: tap the mic, speak, and it answers out loud with the same assistant as the chat (the talk is saved as a normal conversation). A spoken "yes" or "no" answers its questions (`SpokenAnswer`), or tap Yes/No; "which one?" buttons work too.
- Shared state in `agent/presence`: `AssistantMood` and `PresenceFeed` (listening, thinking, speaking, happy, sorry, idle). The assistant reports start and finish; RoboFace only draws.
- The face: first tried as the user's own picture bent with a mesh; replaced, at the user's request, by a face drawn entirely in code with no picture. The first drawn face (code characters) did not have a clear enough shape, so it became a blue 3D mesh head with ears and neck: `FaceShape` is the lit 3D surface, `FaceMesh` the net of points that bends around the eyes, nose and mouth, and `FaceRenderer` stretches the painted skin over it and draws the lines, glowing eyes, floating hexagons and sparks behind, rings while listening and a scan line while thinking. The head turns and nods a little. Eyelids close to blink; lips part and the chin drops while speaking. The screen stays on while it is open.
- Opened from More (RoboFace) and the face button in the Assistant.
- On the phone (picture version): blinking, listening rings and auto-stop on silence work. Fixed a crash from wrong text drawing arguments. The mouth movement was checked in a preview on the computer with the same math; a real talk test by the user is pending.
- Tests: agent 69 (SpokenAnswer 2, PresenceFeed 2), feature:roboface 12 (FaceMesh 6, FaceShape 3, FaceMotion 3).

## 2026-12-28 — Phase 10.5, part 2: spoken reminders and RoboFace settings

- Reminders can be said aloud (off by default): tasks, habits, medicine, water and bedtime. The rules are in `ReminderSpeech` (domain): never in quiet hours, on silent or vibrate, in Do Not Disturb, during a call, or while LifePilot is already speaking or listening. Medicine names are never said; with the app lock on, task and habit names are not said either. The notification always appears; the voice (`ReminderVoice`) is an extra.
- Optional: tapping a task reminder opens RoboFace, which says it and offers Done, In 10 minutes and Open.
- RoboFace settings screen (gear on the face): name, speak reminders, quiet hours, open from reminders. Voice speed stays in AI models and settings.
- Checked on an Android 15 emulator (no phone connected): the new face, the settings, a task reminder spoken with the app fully closed, tapping it to open RoboFace, and Done. Not checked: smoothness of the face, the sound itself, and anything on the real phone.
- Fixed there: a slow-starting voice engine made the first spoken reminder silent (speaking now outlives the alarm's receiver); the clock and battery icons were unreadable in the light theme; the face took too long to appear (skin painted on all cores, then kept, and faded in).
- Tests: domain SpokenRemindersTest 6.

## 2026-12-28 — Phase 10.5, part 3: morning and evening check-ins

- Two optional daily check-ins (off by default, 7:30 and 20:30, times can be changed). Morning: today's tasks and the first one, overdue tasks, habits to do. Evening: tasks finished, tasks and habits left; not sent if there is nothing to tell. `CheckIn` (domain) counts and words them; the AI is not used and nothing runs between alarms (`CheckInSync`, `CheckInReader`).
- Spoken under the same rules as reminders. The lock screen shows only the title. Tapping one opens RoboFace, which reads the day again, says it and offers Plan my day / Plan tomorrow.
- Turning one on asks for the notification permission if needed.
- Checked on the Android 15 emulator with its clock moved: both arrive and are spoken with the app closed, open RoboFace when tapped, and the next day's alarm is set; Plan tomorrow opens tomorrow's plan; the mouth moves while speaking. Not checked on the phone.
- Tests: domain CheckInTest 6.
- Next: optional floating bubble.

## 2026-12-28 — Phase 10.5, part 4: floating bubble

- Optional small round RoboFace over other apps, off by default (RoboFace settings, Floating bubble). Turning it on explains and opens Android's "Display over other apps" page; the switch turns on by itself on coming back. New permissions, only for this: display over other apps, foreground service (special use).
- Tap opens RoboFace (through the normal app lock). Drag to move; it rests on the nearer edge and remembers its place. Drop it on the cross, or use the button on its quiet notification, to turn it off. It hides while LifePilot is open, shows no user text, and moves its mouth when a reminder or check-in is spoken.
- Battery: still when idle except a short blink about every 9 seconds; nothing is drawn with the screen off; no idle movement in battery saver.
- The emulator itself crashed twice (a fault in the emulator program, cause not proven) with the first version, which bent the face's mesh on the graphics chip. The face is now drawn into a small picture first; no crash since.
- Checked on the Android 15 emulator: permission flow, drag, cross, notification button, turning the phone, tap, speaking, permission taken away and given back, and coming back after a restart (restart checked with the first version). Idle: 62 frames in 27 seconds; screen off: 0. Not checked: the real phone, Samsung's battery limits, app lock with the bubble, battery saver.
- Tests: domain BubblePlaceTest 3, feature:roboface BubblePaceTest 3.

## 2026-12-28 — Phase 10.6: phone actions

- New `:core:phone` and `agent/phone`. By chat or voice: open an app, set an alarm (once, every day, weekdays or named days) or a timer through the phone's Clock app, flashlight on/off, media volume, and settings pages. English, Singlish and Sinhala; works without a model.
- Limits, said plainly in the replies: alarms that ring once must be within 24 hours; alarms and timers cannot be changed or cancelled by the app (it opens the Clock); Wi-Fi, Bluetooth, mobile data, hotspot, airplane mode and location can only be switched by the user, so the page is opened.
- Only new permission: set alarms (Android gives it without asking). The names of installed apps are read when an app is asked for, and not kept.
- Fixed while testing: "6:30 a.m." at the end of a sentence was read as the evening.
- Checked on the Android 15 emulator by typing: alarm (in the system's alarm list), timer, flashlight, volume, Wi-Fi page, opening YouTube. Not checked: the real phone and Samsung's Clock, talking the commands, Singlish and Sinhala on a device.
- Tests: agent PhoneActionsTest 10.

## 2026-12-28 — First check of Phases 10.5 and 10.6 on the phone

- Installed as an update on the Samsung SM-A217F after a full backup; tasks, chats and the AI model are all still there.
- RoboFace drew only about 17 frames a second there: its net was thousands of separate lines in every frame. The lines are now painted onto the skin once and move with it: about 50 frames a second (514 in 10 seconds), same look.
- Still to check with the user: talking, phone commands, spoken reminders, check-ins, the bubble.

## 2026-12-28 — Spoken commands: heard better, done sooner

- Reported by the user: "turn on the flash light" took very long and did nothing. The phone had written "One glass light" and "One flash light."; no rule matched, so the language model answered after 53 and 41 seconds.
- Hearing: Whisper is now given a list of likely words (`EXPECTED_ENGLISH`), tries once only, and has a length limit. Before, short commands were often written twice or repeated for up to 7.6 seconds.
- Speed: the speech model loads while the user talks, listening ends after 1 second of quiet (was 1.3), five cores instead of four, and the phone's voice is started when RoboFace opens.
- Words: "flash/glass/black light" count as flashlight. A short sentence that is nearly a flashlight or volume command gets "Did you mean…?" (`PhoneCommands.guess`) instead of the language model; nothing happens without a yes.
- Measured on the phone with speech made by its own voice: 1.8 seconds to write down a command (2.2 with four cores; six was between 1.6 and 2.6). With noise at a quarter of the voice's loudness all were right; at half, "Open YouTube" was wrong for one of two noises, and "6 AM" was heard as "50m".
- Not checked: a real person's voice with the new version. The word list is for English only.
- Tests: agent PhoneActionsTest 11, domain ListeningTest extended, phone WhisperTranscriberTest 3.

## 2026-12-28 and 29 — Male voice, voice history, Phase 11 and Phase 12

- **Used by the user on the phone:** flashlight on and off, YouTube and WhatsApp worked by voice; the action came 0.1 to 2 seconds after the words were written down. "Mute the volume" was written twelve times in a row and went to the language model (57 seconds, wrong answer). `Transcript.clean` now keeps only the first copy.
- **Male voice** (asked for by the user): Robo and read-aloud use a man's voice. The Samsung engine on the phone has only female English voices, so Google's engine is used; `en-us-x-tpd-local` was picked by measuring the pitch of every installed voice (140 Hz; the female ones 216 to 258 Hz). It works offline. Its first words took almost 9 seconds, so it is warmed up without sound when RoboFace opens; after that "OK." is said within 1.8 seconds. Sinhala has no male voice; it is only made deeper, and needs a Sinhala voice, which the phone does not have.
- **Voice history:** spoken messages are marked with a small microphone, and chat history has a "By voice" filter. Database version 10 (one new column); the phone's data was upgraded and is complete. Older messages count as typed.
- **Phase 11:** the task list is worked out off the screen's thread. 3,000 tasks are read in about 0.3 seconds on the phone, so paging was not built. Measurements are in PERFORMANCE_REPORT.md and BATTERY_REPORT.md.
- **Phase 12:** first release build. It failed at first (an optional decoder PdfBox mentions), and then crashed right after onboarding because shrinking renamed a class that navigation looks up by name; both fixed in `proguard-rules.pro`. Signed with a key kept outside the project. Version 1.0.0. New screen: More, About, Open-source notices.
- Checked on the Android 15 emulator with the release build: onboarding, every tool in More, adding a task by chat, data kept after a restart, 6,000 random taps without a crash, large text and dark mode on Home. Fixed there: bottom bar names broke over two lines with large text; the bubble showed a grey square while a keyboard was used.
- Not checked: the release build on the real phone (it was locked), so the AI and speech recognition in the release build are unproven: the emulator cannot run them. Also spoken reminders, check-ins and the bubble on the phone.
- Not built: search by meaning (Phase 9 part 3). It needs one more model to be downloaded, which needs the user's yes.

## 2026-12-29 — Release app on the phone; Phase 9 part 3: search by meaning

- **Release app on the phone:** installed beside the debug app, data moved with the app's own backup and restore, and the debug app removed at the user's request after the backup was compared row by row. AI answers, a reminder with the app closed (on time), flashlight and RoboFace work; the user tried talking. The bubble was tested: permission page, shows, moves, tap opens RoboFace, cross removes it.
- **Search by meaning:** optional. A small model (multilingual-e5-small, MIT) turns each text into 384 numbers; near numbers mean near meaning. `MeaningIndex` (domain) prepares only new or changed texts and forgets deleted ones, `LlamaTextEmbedder` runs the model with llama.cpp, `FileVectorStore` keeps the numbers next to the model. `KnowledgeSearch` joins word and meaning results, so the Documents screen, My files answers and questions about a document all use it. No database change; the numbers are not in backups and are made again.
- **Two problems found by measuring.** The first model file downloaded had the wrong word table: it loaded, but read every word as "unknown". The app now tries a model when it is added and refuses such a file. And some short texts looked close to every search; each text's closeness to 8 neutral queries is now taken off (right text first: 28 to 32 of 44).
- The chat model list refuses this kind of model, with a hint where to add it.
- Correction: the unit test count of 328 in earlier notes counted 29 tests twice; it was 293, now 299.
- Tests: domain MeaningSearchTest 6, phone MeaningSearchModelTest 3.

## 2026-12-29 — Phase 9 part 4: online answers from Wikipedia

- Asked for by the user: the small offline model is often wrong on knowledge questions. Off by default (More, AI models, Look things up in Wikipedia). This is the first use of the internet permission, so the in-app texts and the privacy policy were corrected.
- "What is X" is answered with the article's own first sentences, without the model: about 3 seconds, and nothing can be invented. Other questions are answered by the model from about 1,100 characters of the best articles and checked by `Grounding`: 22 to 25 seconds.
- The article and its link are under the answer. Health questions end with "please see a doctor". Without internet the model answers and says it may be wrong. When nothing fits, he offers a Google search in the browser; "search Google for…" also works.
- Sent: only the search words. Questions about the user, live things (weather, time) and opinions ("most beautiful country") are not looked up.
- Wikipedia refuses many searches in a row (seen from the computer); one search per question is fine.
- Fixed after the phone test: an answer without a source number named three articles; now only the one it came from.
- "Who is the president of Sri Lanka" described the post and not the person; the sentence naming the current holder is now used (`WebAnswer.holder`).
- Not tried: spoken questions on the phone.
- Tests: agent OnlineAnswerTest 12, core:web WikipediaAnswerTest 4.
