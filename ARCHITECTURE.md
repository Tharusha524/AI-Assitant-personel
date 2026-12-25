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
:feature:calendar         (Phase 3)
:feature:assistant        (Phase 6)
:feature:settings         "More" tab: all user preferences
:data                     Repository implementations + Hilt bindings
:domain                   Pure Kotlin: models, repository interfaces, rules (DayRhythm, Recurrence, TaskDraft validation, TaskQuery)
:core:common              Pure Kotlin: TimeSource (testable clock)
:core:designsystem        Colours, type, shapes, shared components
:core:database            Room database, entities, DAOs
:core:datastore           Preferences DataStore and mapping
build-logic/convention    Gradle convention plugins (one place for shared build settings)
```

## Dependency rules

```
app ──> feature:* ──> domain, core:designsystem, core:common
app ──> data ──> domain, core:database, core:datastore, core:common
core:datastore ──> domain
core:designsystem ──> domain   (models only: enums and DayRhythm, to label them)
```

- Feature modules never depend on each other or on `:data`. They only see interfaces from `:domain`.
- `:domain` and `:core:common` are plain Kotlin (no Android), so their tests run on the JVM in seconds.
- The AI module (Phase 6) will call the same domain interfaces through validated tools. It will not touch Room or notifications directly.

## Data

| Data | Where | Notes |
|---|---|---|
| Preferences (theme, day rhythm, planning) | Preferences DataStore file `user_preferences` | Written atomically; unknown or broken values fall back to defaults |
| Tasks, subtasks, tags, categories | Room database `lifepilot.db` (version 2) | Foreign keys on; deleting a task removes its subtasks and tag links; deleting a category keeps its tasks; schema exported to `core/database/schemas` |

Database rules: every version bump has a migration and a migration test. Destructive migration is never used.

## Time

All code reads "now" from `TimeSource`. The time zone is read on every call (never cached), so a time-zone change is picked up at once.

- Moments (created, completed) are stored as UTC epoch milliseconds.
- Due dates are stored as a calendar day (epoch day) plus an optional minute of day. "Due Friday" stays Friday if you travel to another time zone.

## Navigation

Type-safe Navigation Compose routes (`@Serializable` objects). `NavigationSuiteScaffold` shows a bottom bar on phones in portrait and a side rail in landscape or on wide screens. Each tab keeps its own state.

## Battery rules already in place

- No background work, services, alarms or permissions yet.
- Flows are shared with `WhileSubscribed(5_000)`: they stop 5 seconds after the screen goes away.
- The Home greeting refreshes when the screen resumes, not on a timer.

## Tasks

- **Validation lives in the domain.** `TaskDraft.normalized().validate()` trims text and checks limits. The repository refuses an invalid draft (`InvalidTaskException`), so no screen, and later no AI tool, can save bad data.
- **Repeating tasks** keep one row per occurrence. Completing one creates the next (date worked out by `Recurrence.nextOccurrence`, never later than needed, always after today). Undo deletes that copy again. Reopening a completed one makes it a one-off, because the series has moved to the next copy.
- **All multi-step writes are single Room transactions** (task + subtasks + tags; complete + next occurrence).
- **The editor draft** is kept in `SavedStateHandle` as JSON, so typing survives rotation and Android killing the app.
- **Lists** are filtered and sorted in memory from one observed query. Paging is planned for Phase 8.
