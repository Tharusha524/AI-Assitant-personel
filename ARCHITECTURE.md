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
:feature:assistant        (Phase 6)
:feature:settings         "More" tab: all user preferences
:data                     Repository implementations + Hilt bindings
:domain                   Pure Kotlin: models, repository interfaces, rules (DayRhythm, Recurrence, TaskDraft validation, TaskQuery, ReminderPlanner, DayPlanner, calendar entries)
:core:common              Pure Kotlin: TimeSource (testable clock)
:core:designsystem        Colours, type, shapes, shared components
:core:database            Room database, entities, DAOs
:core:datastore           Preferences DataStore and mapping
:core:notifications       Reminder alarms, notifications, snooze, rescheduling receivers
build-logic/convention    Gradle convention plugins (one place for shared build settings)
```

## Dependency rules

```
app ──> feature:* ──> domain, core:designsystem, core:common
app ──> data ──> domain, core:database, core:datastore, core:common
core:datastore ──> domain
core:notifications ──> domain, core:common
feature:tasks, feature:settings ──> core:notifications   (only to check and request reminder permissions)
core:designsystem ──> domain   (models only: enums and DayRhythm, to label them)
```

- Feature modules never depend on each other or on `:data`. They only see interfaces from `:domain`.
- `:domain` and `:core:common` are plain Kotlin (no Android), so their tests run on the JVM in seconds.
- The AI module (Phase 6) will call the same domain interfaces through validated tools. It will not touch Room or notifications directly.

## Data

| Data | Where | Notes |
|---|---|---|
| Preferences (theme, day rhythm, planning) | Preferences DataStore file `user_preferences` | Written atomically; unknown or broken values fall back to defaults |
| Tasks, subtasks, tags, categories | Room database `lifepilot.db` (version 3) | Foreign keys on; deleting a task removes its subtasks and tag links; deleting a category keeps its tasks; schema exported to `core/database/schemas` |

Database rules: every version bump has a migration and a migration test. Destructive migration is never used.

## Time

All code reads "now" from `TimeSource`. The time zone is read on every call (never cached), so a time-zone change is picked up at once.

- Moments (created, completed) are stored as UTC epoch milliseconds.
- Due dates are stored as a calendar day (epoch day) plus an optional minute of day. "Due Friday" stays Friday if you travel to another time zone.

## Navigation

Type-safe Navigation Compose routes (`@Serializable` objects). `NavigationSuiteScaffold` shows a bottom bar on phones in portrait and a side rail in landscape or on wide screens. Each tab keeps its own state.

## Battery rules

- No services, WorkManager jobs, wake locks or polling. The only background work is one alarm per upcoming reminder (at most 100) and three broadcast receivers that run for milliseconds.
- Flows are shared with `WhileSubscribed(5_000)`: they stop 5 seconds after the screen goes away.
- The Home greeting refreshes when the screen resumes, not on a timer.

## Tasks

- **Validation lives in the domain.** `TaskDraft.normalized().validate()` trims text and checks limits. The repository refuses an invalid draft (`InvalidTaskException`), so no screen, and later no AI tool, can save bad data.
- **Repeating tasks** keep one row per occurrence. Completing one creates the next (date worked out by `Recurrence.nextOccurrence`, never later than needed, always after today). Undo deletes that copy again. Reopening a completed one makes it a one-off, because the series has moved to the next copy.
- **All multi-step writes are single Room transactions** (task + subtasks + tags; complete + next occurrence).
- **The editor draft** is kept in `SavedStateHandle` as JSON, so typing survives rotation and Android killing the app.
- **Lists** are filtered and sorted in memory from one observed query. Paging is planned for Phase 8.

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
