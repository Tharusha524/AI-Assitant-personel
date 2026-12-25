# LifePilot — Testing Report

Only tests that were actually run are listed.

## Phase 1 — 2026-12-25

### Unit tests (JVM) — 15 passed, 0 failed

| Suite | Tests | Result |
|---|---|---|
| `domain` DayRhythmTest (midnight wrap, night shifts, validation, conversions) | 9 | Passed |
| `core:datastore` PreferencesMapperTest (defaults, full round trip, broken stored values) | 5 | Passed |
| `feature:dashboard` GreetingTest | 1 | Passed |

Command: `.\build.ps1 testDebugUnitTest :domain:test`

### Instrumented tests on the physical phone — 6 passed, 0 failed

Device: Samsung Galaxy A21s (SM-A217F), Android 11.

| Suite | Tests | Result |
|---|---|---|
| `core:database` TaskDaoTest (insert/read, delete category keeps task, open count, delete one) | 4 | Passed |
| `feature:onboarding` OnboardingContentTest (skip, full walk-through saves answers) | 2 | Passed |

Command: `.\build.ps1 :core:database:connectedDebugAndroidTest :feature:onboarding:connectedDebugAndroidTest`

### Manual checks on the physical phone

| Check | Result |
|---|---|
| Install debug APK | Passed |
| First launch shows onboarding, no crash | Passed |
| Time picker opens; chosen time (06:00) is saved | Passed |
| Finishing onboarding opens Home with the saved values | Passed |
| All 5 tabs open | Passed |
| Change theme to Light and accent to Teal; applies at once | Passed |
| Force-stop and reopen: settings kept, onboarding not shown again | Passed |
| Rotate to landscape: no crash, data kept, side rail replaces bottom bar | Passed |
| Wallpaper-colour option hidden on Android 11 (needs Android 12) | Passed |
| Crash log (`adb logcat -b crash`) after all checks | Empty |

### Not tested yet

- Compose UI tests for the Home and Settings screens.
- Emulator runs (not needed while the phone is available).
- Offline mode, reboot recovery, notifications: no feature uses them yet.

## Phase 2 — 2026-12-26

All Phase 2 tests ran on the **emulator** (`lifepilot_test`, Android 15 / API 35, x86_64), because the phone was not detected over USB. Final run from a clean rebuild (`--rerun-tasks`): **67 passed, 0 failed**, no compiler warnings.

### Unit tests (JVM) — 41 passed, 0 failed

| Suite | Tests | Result |
|---|---|---|
| `domain` DayRhythmTest | 9 | Passed |
| `domain` RecurrenceTest (daily/weekly/monthly/yearly, intervals, chosen weekdays, 31st in short months, leap day, catching up after missed days) | 10 | Passed |
| `domain` TaskDraftTest (trimming, limits, invalid estimate/reminder/recurrence, duplicate tags) | 8 | Passed |
| `domain` TaskQueryTest (views, search, filters, sorting, daily summary, overdue) | 8 | Passed |
| `core:datastore` PreferencesMapperTest (now includes hidden Home sections) | 5 | Passed |
| `feature:dashboard` GreetingTest | 1 | Passed |

### Instrumented tests on the emulator — 26 passed, 0 failed

| Suite | Tests | Result |
|---|---|---|
| `core:database` TaskDaoTest | 4 | Passed |
| `core:database` MigrationTest (v1 → v2 keeps every task and converts due dates) | 1 | Passed |
| `data` DefaultTaskRepositoryTest (create, validation, update, repeat completion, undo, duplicate, delete, categories, reopen, **reopening a repeating task does not double the series**, **marking done from the editor creates the next occurrence**) | 12 | Passed |
| `feature:onboarding` OnboardingContentTest | 2 | Passed |
| `feature:tasks` TaskEditorContentTest (create and save, discard guard, close without changes, delete confirmation) | 4 | Passed |
| `feature:dashboard` HomeContentTest (progress and lists, complete and quick add, hide a section) | 3 | Passed |

Command: `.\build.ps1 assembleDebug testDebugUnitTest :domain:test :core:database:connectedDebugAndroidTest :data:connectedDebugAndroidTest :feature:onboarding:connectedDebugAndroidTest :feature:tasks:connectedDebugAndroidTest :feature:dashboard:connectedDebugAndroidTest --rerun-tasks`

### Manual checks on the emulator

| Check | Result |
|---|---|
| Fresh install, skip onboarding, Home shows empty state | Passed |
| Quick add from Home; task appears in Today and progress updates | Passed |
| Edit task: title, priority, weekly repeat; Save | Passed |
| Unsaved edits survive rotation | Passed |
| Unsaved edits survive the app being killed in the background (`am kill`) | Passed |
| New task with Urgent, Tomorrow, 2 h, new category, tag, 2 subtasks | Passed |
| Search ("dent"), sort by priority and by title | Passed |
| Filter by priority; Clear filters | Passed |
| Complete weekly task: next copy due exactly 7 days later; Undo bar shown | Passed |
| Reopen from Completed view: no duplicate series (after fix) | Passed |
| Delete asks for confirmation; Discard dialog on Back with unsaved changes | Passed |
| Complete from Home: ring goes to 100%, Undo bar | Passed |
| Customize Home: hidden section stays hidden after force-stop (after fix) | Passed |
| Short dates follow the device locale ("Jan 2, 2027" in US English) | Passed |

### Bugs found and fixed during Phase 2 testing

1. Reopening a completed repeating task kept its repeat rule, so the series ran twice. Fixed in the repository; covered by a new test.
2. Setting status to Done in the editor and saving did not create the next occurrence. Fixed; covered by a new test.
3. Customize Home: only the small checkbox responded, not its label. Whole row now toggles; covered by a UI test.
4. "1 open tasks" wording: now uses plural resources.
5. Undo bar disappeared after 4 s; now stays 10 s.
6. Short dates used a fixed "2 Jan" order; now follow the locale.
7. Subtask checkboxes had no spoken label for screen readers; added.

### Not tested yet

- **All Phase 2 checks on the physical phone** (USB data connection lost; to be re-run).
- Screen-reader (TalkBack) walk-through. Note: `uiautomator dump` does not list the Tasks "New task" button although it is visible and works; to be checked with TalkBack.
