# LifePilot — Architecture

## Pattern

MVVM with Clean Architecture layers:

- **UI** (Compose screens) observes **ViewModels** through `StateFlow`, collected with `collectAsStateWithLifecycle` so nothing runs while a screen is off.
- ViewModels call **repository interfaces** defined in `:domain`.
- `:data` implements those interfaces using `:core:database` (Room) and `:core:datastore` (DataStore).
- **Hilt** wires implementations to interfaces.

## Modules

```
:app                      Activity, navigation shell, theme selection, Hilt entry point
:feature:onboarding       First-run questions (saved only on finish or skip)
:feature:dashboard        Home dashboard (progress, quick add, today, next 7 days)
:feature:tasks            Task list, filters, task editor, categories
:feature:calendar         Calendar (day/week/month/agenda) and Plan my day
:feature:goals            Goals list, goal detail, goal editor
:feature:habits           Habits list with check-ins, habit editor
:feature:focus            Focus timer screen
:feature:finance          Money: month overview, charts, budgets, entries, categories, savings goals
:feature:lifestyle        Health and lifestyle: water, exercise, sleep, medicine
:feature:analytics        Insights: week and month reports (tasks, habits, focus, money, health), weekly summary switch
:feature:documents        Documents and search: import, reading view, search; AI summary, study notes, questions with sources
:feature:study            Study helper: quiz, flashcards, revision plan (from a topic or a document)
:feature:assistant        (Phase 6)
:feature:roboface         RoboFace: full-screen talking face (a 3D mesh head drawn in code; no picture) and voice talk with the assistant
:feature:settings         "More" tab: tools list and all user preferences
:data                     Repository implementations + Hilt bindings
:domain                   Pure Kotlin: models, repository interfaces, rules (analytics: PeriodReport, AnalyticsReporter, WeeklyReport; knowledge: TextChunker, KeywordSearch, KnowledgeSearch; finance: Money, MonthReport; lifestyle: LifestyleSchedule, LifestyleStats; DayRhythm, Recurrence, TaskDraft validation, TaskQuery, ReminderPlanner, DayPlanner, calendar entries, GoalProgress, HabitStats, FocusStats)
:core:common              Pure Kotlin: TimeSource (testable clock)
:core:designsystem        Colours, type, shapes, shared components (column chart, bar row, money format)
:core:database            Room database, entities, DAOs
:core:datastore           Preferences DataStore and mapping
:core:documents           Reads the text of PDF (PdfBox-Android), Word .docx and text files; size and text limits
:core:llm                 On-device AI runtimes: llama.cpp (text) and whisper.cpp (speech) sharing one ggml; model files
:core:voice               Spoken replies with the phone's own text-to-speech voice (Speaker) and the microphone (VoiceInput: records until a pause, then asks the Transcriber)
:core:phone               The assistant's phone actions through Android's public APIs: open an app, alarm, timer, flashlight, media volume, settings pages, a Google search in the browser
:core:web                 Looking knowledge questions up in Wikipedia; the only module with the internet permission, used only when the user turned it on
:core:notifications       Task, habit and lifestyle (medicine, water, bedtime) reminders, weekly summary, focus timer, snooze, rescheduling receivers
build-logic/convention    Gradle convention plugins (one place for shared build settings)
```

## Dependency rules

```
app ──> feature:* ──> domain, core:designsystem, core:common
app ──> data ──> domain, core:database, core:datastore, core:common
core:datastore ──> domain
core:notifications ──> domain, core:common
feature:tasks, feature:settings, feature:habits ──> core:notifications   (only to check and request reminder permissions)
core:designsystem ──> domain   (models only: enums and DayRhythm, to label them)
```

- Feature modules never depend on each other or on `:data`. They only see interfaces from `:domain`.
- `:domain` and `:core:common` are plain Kotlin (no Android), so their tests run on the JVM in seconds.
- The AI module (Phase 6) will call the same domain interfaces through validated tools. It will not touch Room or notifications directly.

## Data

| Data | Where | Notes |
|---|---|---|
| Preferences (theme, day rhythm, planning) | Preferences DataStore file `user_preferences` | Written atomically; unknown or broken values fall back to defaults |
| Tasks, subtasks, tags, categories | Room database `lifepilot.db` (version 4) | Foreign keys on; deleting a task removes its subtasks and tag links; deleting a category keeps its tasks; schema exported to `core/database/schemas` |
| Goals, milestones, habits, habit check-ins, focus sessions | Same database (version 4) | Deleting a goal removes its milestones and keeps its tasks (`goal_id` set to null); deleting a habit removes its check-ins; deleting a task keeps its focus sessions (`task_id` set to null) |
| Money: categories, entries, savings goals, deposits | Same database (version 7) | Amounts are whole minor units in a Long (never floating point). Deleting a category keeps its entries; deleting a goal removes its deposits. The currency is a preference |
| Lifestyle: water, exercise, sleep, medicines, taken doses | Same database (version 8) | One sleep log per date; deleting a medicine removes its taken doses. Targets and reminder settings are preferences (`UserPreferences.lifestyle`); the sleep schedule is the day rhythm |
| Documents and their text in parts (chunks of about 1,000 characters with a little overlap, each with its PDF page) | Same database (version 9) | Only the text is kept, never the original file. Deleting a document removes its chunks. Limits: 25 MB file, 600,000 characters |

Analytics has no tables of its own. `AnalyticsReporter` (domain) reads the existing repositories and builds a `PeriodReport`; the Insights screen, the weekly summary notification and the assistant ("how was my week") all use it, so they always show the same numbers.

Search: `KnowledgeSearch` (domain) gathers notes, memories and document chunks and ranks them with `KeywordSearch` (BM25, title words count double). It is plain Kotlin with no index to keep in sync, which is fast enough for a phone's worth of notes and documents. The AI helpers (`agent/knowledge`: `KnowledgeHelper`, `SourcePicker`, `Grounding`, `StudyFormats`, `RevisionPlanner`) use the same search to pick the parts to give the model, so the documents screen, the study helper and the assistant's My files / Study / Code modes share one implementation. Answers from the user's files are JSON with a "found" flag and are checked in code: names and numbers must appear in the sources. Quiz, flashcard and topic answers are forced into exact JSON shapes by a grammar and checked item by item. Revision dates are computed in code, never by the model, and tasks are only created when the user taps Add. Voice: `domain/voice` holds the `Speaker` interface, `VoiceSettings` and `SpeechText` (code blocks, citations, links and Markdown are not read out; Sinhala letters pick the Sinhala voice). `:core:voice` implements it with Android `TextToSpeech` in a man's voice (`MaleVoice` knows the male voices by name; without one the usual voice is made deeper), one speaker for the whole app, so RoboFace (Phase 10.5) reuses it. Speech recognition: `domain/voice` has `VoiceInput`, `Transcriber`, `EndOfSpeech` (pause detection from loudness, tested in plain Kotlin) and `Transcript` (removes Whisper's sound notes and made-up words on silence). `:core:voice` records 16 kHz audio in memory only; `:core:llm` runs whisper.cpp (`WhisperTranscriber`, `SpeechModels`). whisper.cpp is compiled in the same native build as llama.cpp and links to the same ggml libraries, so there is one ggml in the app and both use the CPU variant picked at start. Short recordings use a smaller audio window, which is several times faster. English speech is given a short list of likely command words, so "flashlight" wins over words that only sound like it, and the model is loaded while the user is still talking (`Transcriber.prepare`). Code mode adds a matching recipe from `DevRecipes` (checked Git and SQL answers) to the prompt, and `DangerCheck` marks any answer containing a command that can delete work with a warning. Presence: `agent/presence` has `AssistantMood` (the assistant reports when it starts and finishes an answer and whether an action was done) and `PresenceFeed`, which joins it with the microphone and the voice into one state (listening > speaking > thinking > happy/sorry moment > idle). RoboFace only draws that state; it has no AI or voice code of its own, so the floating bubble reuses the same feed. The face uses no picture: `FaceShape` (plain Kotlin, tested) is the lit 3D surface of a head, `FaceMesh` is the net of points over it, and `FaceRenderer` paints the skin once, then each frame only moves the net's points and draws the lines and glowing eyes on top. Floating bubble (`feature/roboface/bubble`, off by default): `BubbleController` starts `BubbleService` when the user turned the bubble on and allowed "display over other apps"; the service is a foreground service (type specialUse) with a quiet notification, because Android removes such windows otherwise. `BubbleWindow` places and drags the round `BubbleView`, which draws the same head without the lines. `BubblePace` keeps it still when idle (a one-second blink every nine seconds, nothing with the screen off, no idle movement in battery saver), and `BubblePlace` (domain) works out where it rests. It never runs the AI or the microphone, shows no user text, hides while LifePilot is open, and tapping it opens RoboFace through the normal app lock. Phone actions: `domain/phone/PhoneControl` is the whole fixed list of what the assistant may do outside LifePilot. `agent/phone` recognises the commands with plain rules (`PhoneCommands`), finds the app meant (`AppFinder`) and runs them (`PhoneActions`); the language model has no phone actions at all, so it cannot start one by mistake. `:core:phone` carries them out and reports a refusal honestly. Online answers (`AiSettings.onlineLookup`, off by default): `WebQuestion` (agent, plain rules) decides whether a message is a knowledge question and makes the search words; anything about the user, their plans, a remembered person or the assistant stays on the phone. `OnlineLookup` (domain) is implemented by `WikipediaLookup` in `:core:web`: one HTTPS request to English or Sinhala Wikipedia. `WebAnswer` answers "what is X" with the article's own sentences and no model; for other questions the model answers from short excerpts, checked by `Grounding`, and a failed check falls back to the best matching sentence or an offer to open Google. The model can only write text here, so nothing in an article can start an action. The answer's label holds the article title and, on a second line, its address.

Search by meaning (optional): `MeaningIndex` (domain) holds one vector per searchable text, made by a `TextEmbedder` (`LlamaTextEmbedder` in `:core:llm`) and kept by a `VectorStore` (`files/meaning/index.bin`). `MeaningMerge` joins both result lists by rank and holds the limits. Without a model everything falls back to words.

Database rules: every version bump has a migration and a migration test. Destructive migration is never used.

## Time

All code reads "now" from `TimeSource`. The time zone is read on every call (never cached), so a time-zone change is picked up at once.

- Moments (created, completed) are stored as UTC epoch milliseconds.
- Due dates are stored as a calendar day (epoch day) plus an optional minute of day. "Due Friday" stays Friday if you travel to another time zone.

## Navigation

Type-safe Navigation Compose routes (`@Serializable` objects). `NavigationSuiteScaffold` shows a bottom bar on phones in portrait and a side rail in landscape or on wide screens. Each tab keeps its own state.

## Battery rules

- No services, WorkManager jobs, wake locks or polling. The only background work is one alarm per upcoming task reminder (at most 100), one per habit with a reminder, one for a running focus timer, and broadcast receivers that run for milliseconds.
- Flows are shared with `WhileSubscribed(5_000)`: they stop 5 seconds after the screen goes away.
- The Home greeting refreshes when the screen resumes, not on a timer.

## Tasks

- **Validation lives in the domain.** `TaskDraft.normalized().validate()` trims text and checks limits. The repository refuses an invalid draft (`InvalidTaskException`), so no screen, and later no AI tool, can save bad data.
- **Repeating tasks** keep one row per occurrence. Completing one creates the next (date worked out by `Recurrence.nextOccurrence`, never later than needed, always after today). Undo deletes that copy again. Reopening a completed one makes it a one-off, because the series has moved to the next copy.
- **All multi-step writes are single Room transactions** (task + subtasks + tags; complete + next occurrence).
- **The editor draft** is kept in `SavedStateHandle` as JSON, so typing survives rotation and Android killing the app.
- **Lists** are filtered and sorted in memory from one observed query. The rows are read and turned into tasks off the screen's thread. 3,000 tasks take about 0.3 seconds on the test phone, so there is no paging.

## Reminders (Phase 3)

- **Rules in the domain, Android in `:core:notifications`.** `Task.reminderTrigger(zone)` gives the moment a reminder fires (due date + time − minutes before, or the snooze time). `ReminderPlanner.plan` picks the soonest 100 upcoming reminders and the "missed" ones (time passed in the last 12 hours, never shown). Both are unit-tested, including time-zone and daylight-saving cases.
- **`ReminderSync`** watches the task list while the process runs and sets or cancels one `AlarmManager` alarm per task, touching only what changed. Alarms are exact (`setExactAndAllowWhileIdle`) when Android allows it; without the Android 12+ "Alarms & reminders" permission it falls back to `setAndAllowWhileIdle`, which Android may delay by a few minutes.
- **The alarm checks before it shows.** The receiver reloads the task and only posts the notification if the reminder is still wanted for that exact time and was not shown yet (`last_reminder_at`). A stale alarm can never show a wrong reminder.
- **Snooze** (10 min, 1 hour, tomorrow at wake-up time) stores `snoozed_until` on the task, so it survives restarts. Moving the task, changing its reminder or closing it clears the snooze.
- **Rescheduling**: `RescheduleReceiver` sets every alarm again after reboot, app update, clock change, time-zone change and exact-alarm permission change. Due dates are local date + minute, so after a zone change 9:00 still means 9:00 local.
- **Notifications are taken down** when their task is completed, deleted, moved or snoozed.
- Tapping a reminder opens the task: the launch intent carries the task id and `MainActivity` hands it to the navigation.

## Planning (Phase 3)

`DayPlanner.plan` is pure and deterministic. Free time = awake window (may cross midnight) minus tasks that already have a time, minus work hours (off by default on Saturday and Sunday, switchable), minus the past when planning today. Candidates are open tasks without a time that are overdue, due within 7 days, or undated; tasks with a time on a later day are never moved. They are ranked by the user's strategy (priority, deadline, or balanced score) and placed by walking the free time and filling each gap with the best-ranked task that fits; a 15-minute break is added before planned work would pass 90 minutes in a row. Applying a plan writes all new times in one transaction (`applyDueChanges`) and returns the old values for Undo, including the postponed count.

## Calendar (Phase 3)

The calendar reads the same task list. `calendarEntries(from, to, today)` adds future occurrences of open repeating tasks for display only (at most 400 per task, only after today, matching how completion creates the next copy). Mode and selected day are kept in `SavedStateHandle`.

## Goals, habits and focus (Phase 4)

- **Goals.** A goal has milestones and may have linked tasks (`tasks.goal_id`). Progress = (done milestones + completed linked tasks) / (milestones + linked tasks that are not cancelled); a completed goal shows 100 %. The editor replaces the milestone list in one transaction.
- **Habits.** One row per check-in day (`habit_checks`, primary key habit + day), so a double tap is harmless. Streaks: for "every day" and "some days", consecutive scheduled days done, where today still counts as open until it ends; for "times per week", consecutive weeks that met the target. Check-ins for the last seven days can be fixed from the list.
- **Habit reminders.** `Habit.nextReminder` (domain) gives the next day the habit is still wanted at its reminder time, skipping done days and weeks whose target is met. `HabitReminderSync` keeps one alarm per habit like `ReminderSync` does for tasks; the alarm checks again before showing, and "Done" ticks today and moves the alarm on. Notifications use the tag `habit`, so their ids never clash with task reminders.
- **Focus timer.** No foreground service. `FocusTimerController` (implements the domain `FocusTimer`) saves the session, sets an exact alarm at the planned end and posts a silent ongoing notification whose countdown the system draws (`setChronometerCountDown`), so the app does not need to run. The end alarm closes the session (capped at the planned end) and posts the finished alert with a button for the next break or focus. On app start, reboot or clock change, `restore()` closes a session whose time passed (announcing it only if it ended in the last 10 minutes) or puts back its notification and alarm. The timer screen ticks once a second only while visible.
- Feature modules never depend on each other: Home, the task editor and the More tab get callbacks (`HomeGrowthActions`, `onStartFocus`, `MoreTools`) that the app wires to the goal, habit and focus routes.

