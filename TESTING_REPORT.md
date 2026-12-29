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

## Phase 3 — 2026-12-26

Tested on the **physical phone** (Samsung SM-A217F, Android 11, One UI) after it was detected over USB again.

### Unit tests (JVM) — 78 passed, 0 failed

| Suite | Tests | Result |
|---|---|---|
| `domain` RemindersTest (trigger time, no reminder without date/time/choice or when closed, snooze, time-zone change, daylight-saving gap, planner order, missed reminders, cap of 100, snooze options, "tomorrow" after midnight) | 10 | Passed |
| `domain` DayPlannerTest (free time outside work hours, work hours on weekends, fixed tasks, gap filling, rounding "now", breaks, unplanned reasons, which tasks may move, three strategies, day crossing midnight, after bedtime, deterministic) | 15 | Passed |
| `domain` CalendarEntriesTest (range, completed shown, repeats, overdue repeats only after today, cap, sort) | 7 | Passed |
| `feature:calendar` CalendarRangeTest (week start, six-week month grid, stepping months, lanes for overlapping blocks) | 5 | Passed |
| Earlier suites (domain 35, datastore 5, dashboard 1) | 41 | Passed |

### Instrumented tests on the phone — 34 passed, 0 failed

| Suite | Tests | Result |
|---|---|---|
| `core:database` MigrationTest (1→2, **2→3, 1→3**) and TaskDaoTest | 7 | Passed |
| `data` DefaultTaskRepositoryTest (Phase 2 tests plus **snooze and shown marks stored, editing keeps or clears a snooze, next occurrence starts fresh, reopening drops a snooze, apply due changes and undo restores everything, deleted tasks skipped**) | 18 | Passed |
| `feature:onboarding`, `feature:dashboard`, `feature:tasks` UI tests | 9 | Passed |

Command: `.\build.ps1 testDebugUnitTest :domain:test :core:database:connectedDebugAndroidTest :data:connectedDebugAndroidTest :feature:dashboard:connectedDebugAndroidTest :feature:onboarding:connectedDebugAndroidTest :feature:tasks:connectedDebugAndroidTest`

### Manual checks on the phone

| Check | Result |
|---|---|
| Upgrade over the Phase 1 install (database v1 → v3); Home loads | Passed |
| Home "Reminder": new task due at the next full hour with the default reminder; "You will be reminded at 08:50" | Passed |
| Alarm registered as exact wake-up alarm for the chosen time (`dumpsys alarm`) | Passed |
| **Reminder fires with the app process killed and the phone dozing, screen off**: posted 3.7 s after 08:20:00 | Passed |
| Notification shows title, "Due at 08:20" and the buttons 10 min / 1 hour / Tomorrow | Passed |
| Snooze 10 min: notification removed, new alarm exactly 10 minutes later; fired 2.6 s late with the screen off | Passed |
| App update (reinstall) while a snooze is pending: alarm set again for the same time | Passed |
| Tapping the reminder opens that task in the editor | Passed |
| Marking the task done removes its notification; other alarms stay | Passed |
| Plan my day: work hours on by default on Saturday, existing timed task kept fixed, three tasks suggested from 08:50, summary times correct | Passed |
| Apply: tasks get their times and default 10-minute reminders (alarms at 08:40, 09:10, 09:40); the 08:40 one fired 1.6 s late | Passed |
| Undo after apply: task back to unplanned, its alarm removed | Passed |
| Calendar month (Monday first, dots, day list), week, day timeline (blocks at the right times, work shading, now line), agenda | Passed (2 layout fixes, below) |
| Settings > Reminders on Android 11: notifications on, exact-alarm row hidden (not needed), battery "Optimized" with a working link to the system page | Passed |

### Bugs found and fixed during Phase 3 testing

1. Day view: 30-minute blocks were too short for the time line under the title. Short blocks now show "Title · 08:50" on one line.
2. Week strip showed day numbers without weekday letters. Added.
3. Battery hint in Settings was four lines long; shortened.
4. A planner test of my own expected a block touching another to share its width; the code was right (touching is not overlapping) and the test was corrected.

### Not tested yet

- Android 12+ exact-alarm permission page and Android 13+ notification permission dialog (the phone runs Android 11).
- Rescheduling after a phone restart or a time-zone change on the device.
- "1 hour" and "Tomorrow" snooze on the device (covered by unit tests).
- Remaining Phase 2 manual checks on the phone (see DEVELOPMENT_STATUS.md).
- TalkBack walk-through of the calendar.

## Phase 4 — 2026-12-26

Tested on the **physical phone** (Samsung SM-A217F, Android 11).

### Unit tests (JVM) — 100 passed, 0 failed

| Suite | Tests | Result |
|---|---|---|
| `domain` HabitStatsTest (days in a row, today still open does not break the streak, a missed day ends it, best streak, some-days habits skip days off, times-per-week streaks including this week, 30-day rate since creation, new habit rate 0 %, next reminder skips done days and days off, met weekly target, schedule validation) | 12 | Passed |
| `domain` GoalAndFocusTest (progress from milestones and linked tasks, empty goal 0 % and completed goal 100 %, overdue and days left, draft validation, running session counts down, a session past its end counts as finished, stopped early counts only the time spent, stats count focus not breaks) | 8 | Passed |
| `feature:focus` CountdownTextTest (rounding up, hours) | 2 | Passed |
| `core:datastore` PreferencesMapperTest (now round-trips focus and break lengths and the new Home sections) | 5 | Passed |
| Earlier suites | 73 | Passed |

### Instrumented tests on the phone — 63 passed, 0 failed

| Suite | Tests | Result |
|---|---|---|
| `core:database` MigrationTest (adds **3→4** and **1→4**) and TaskDaoTest | 9 | Passed |
| `data` GrowthRepositoriesTest (goal with milestones in order, update keeps done state, invalid goal refused, complete/reopen, linked tasks count and survive goal deletion, task edit keeps the goal; habit schedule and reminder round-trip, double check-in harmless, invalid schedule refused, archive and delete; focus start/stop early, late finish capped at planned end, starting again closes the running session, deleting the task keeps history) | 14 | Passed |
| `data` DefaultTaskRepositoryTest | 18 | Passed |
| `feature:goals` GoalScreensTest (empty state, card progress and days left, singular "step", milestone toggle, new milestone gets the cursor) | 5 | Passed |
| `feature:habits` HabitScreensTest (streak and today check, fixing yesterday from the week strip, some-days chips and reminder time) | 3 | Passed |
| `feature:focus` FocusContentTest (idle length and start, countdown and stop, time up asks to finish) | 3 | Passed |
| `feature:dashboard` (adds HomeGrowthSectionsTest: habit check, goal row, empty sections, Goal chip in the scrolling row) | 5 | Passed |
| `feature:onboarding`, `feature:tasks` | 6 | Passed |

Command: `.\build.ps1 assembleDebug testDebugUnitTest :domain:test :core:database:connectedDebugAndroidTest :data:connectedDebugAndroidTest :feature:dashboard:connectedDebugAndroidTest :feature:onboarding:connectedDebugAndroidTest :feature:tasks:connectedDebugAndroidTest :feature:goals:connectedDebugAndroidTest :feature:habits:connectedDebugAndroidTest :feature:focus:connectedDebugAndroidTest`

### Manual checks on the phone

| Check | Result |
|---|---|
| Upgrade over the Phase 3 install (database v3 → v4); all tasks kept | Passed |
| More tab: Tools list opens Habits, Goals, Focus timer; tool pages hide the bottom bar | Passed |
| New habit with a daily reminder; alarm registered for exactly that time | Passed |
| **Habit reminder with the app process killed**: alarm delivered at 09:35:00.006, notification "Read 10 pages · Time for this habit" with a Done button | Passed |
| "Done" on the notification: notification removed, today ticked, next alarm moved to tomorrow 09:35 | Passed |
| Habits list after the app process was killed: navigation restored, 1-day streak; ticking yesterday in the week strip makes it 2 | Passed |
| Habit editor: stats tiles; "Some days" with no day picked blocks saving with "Pick at least one day"; discard dialog | Passed |
| Home: Habits section shows the habit ticked with its streak; Goals section empty hint with "Add" | Passed |
| New goal with a milestone and a target date; Home shows 0 % and "5 days left" | Passed |
| Goal "Add task" opens the task editor with the goal already picked; task appears under Linked tasks; ticking the milestone gives 50 % | Passed |
| Task editor focus button opens the timer with the task picked | Passed |
| Start focus: countdown on screen, timer icon in the status bar, silent ongoing notification, end alarm at the planned end | Passed |
| App process killed during focus: notification stays; reopening shows the right time left and 1 min logged | Passed |
| Stop: notification and end alarm removed; next suggestion stays "Focus" | Passed |
| **5-minute break with the app process killed**: end alarm delivered 4 ms after the planned end; "Break over" alert with "Focus 25 min"; ongoing notification removed | Passed |
| "Focus 25 min" on the alert starts a new 25-minute session on the same task (new end alarm, ongoing notification back) | Passed |
| Delete goal (tasks kept), delete habit (its alarm cancelled), delete task | Passed |

### Bugs found and fixed during Phase 4 testing

1. Goal editor: after "Add milestone", typing still went into the previous field. The new milestone now gets the cursor and keyboard; the keyboard's Next key moves between fields.
2. Goal progress read "0 of 1 steps"; now a plural ("0 of 1 step").

### Not tested yet

- The Stop button on the running focus notification (could not be read with UI Automator while the countdown ticks; the same receiver handled "Focus 25 min").
- Habit and focus rescheduling after a phone restart or time-zone change on the device.
- Android 13+ notification permission banner in the habit editor (the phone runs Android 11).
- "Some days" and "times per week" reminders on the device (unit-tested), habit archive/unarchive, goal archive and reopen.
- TalkBack walk-through of the new screens.

## Phases 5 to 10.6

Recorded with each phase in DEVELOPMENT_LOG.md and DEVELOPMENT_STATUS.md.

## Phases 11 and 12 — 2026-12-28 and 29

| What | Where | Result |
|---|---|---|
| All unit tests | Computer | 293 passed, 0 failed (first written here as 328, which counted 29 tests twice) |
| `core:database` (migrations 1 to 10, tasks) | Phone | 16 passed |
| `data` (repositories, backup, 3,000 tasks) | Phone | 57 passed |
| `feature:assistant` | Phone | 5 passed |
| `core:voice` (male voice, stop, warm start) | Phone | 4 passed |
| `core:llm` speech recognition | Phone | 3 passed |
| Release build: all tools in More, task by chat, restart, By voice filter | Emulator, Android 15 | Passed after two fixes |
| Release build: 6,000 random events | Emulator, Android 15 | No crash |

Not run again this time: the screen tests of the other feature modules. Not tested: the release build on the phone, TalkBack, fingerprint unlock, several days of use.

## Search by meaning (Phase 9 part 3) — 2026-12-29

| What | Where | Result |
|---|---|---|
| All unit tests | Computer | 299 passed, 0 failed |
| `core:llm` meaning search with the real model, wrong files refused, vector file | Phone | 3 passed (the speech tests were skipped: no speech model given) |
| `data` (with "delete all data" clearing the vectors) | Phone | 57 passed |
| `feature:documents` | Phone | 8 passed |

How the limits were chosen: 40 short notes and 60 searches (44 with a right answer, 16 with none), English and Sinhala, multilingual-e5-small Q8_0 on the Galaxy A21s.

| | Right text first, of 44 |
|---|---|
| Closeness as the model gives it | 28 |
| After taking off each text's closeness to 8 neutral queries | 32 |

With the limits in `MeaningMerge` the right text is among the results in 36 of 44, with 26 unrelated extras in all, and none of the 8 unrelated searches held back found anything. The limits were chosen on this same set, so real notes may do somewhat worse.

## Online answers from Wikipedia — 2026-12-29

| What | Where | Result |
|---|---|---|
| All unit tests | Computer | 321 passed, 0 failed |
| "what is the kidney problems" | Phone, release build | Correct, from Wikipedia, with the doctor note |
| "what is dengue", "what is photosynthesis" | Phone | Correct, 3 and 4 seconds |
| "how tall is mount everest", "who invented the telephone" | Phone | Correct, 22 and 25 seconds (the model reads the article) |
| Nonsense word | Phone | Offers a Google search; "yes" was not tapped |
| Tap on the source line | Phone | Android asks which browser to use |
| Wi-Fi off, "what is malaria" | Phone | Own answer in 16 seconds, says it may be wrong |
| "what are my tasks today" | Phone | Answered as before |
| Singlish "diabetes kiyanne mokakda" | Phone | Correct, in English, 4 seconds |
| Sinhala: what is dengue; the capital of Sri Lanka | Phone | Both correct, in Sinhala, 4 seconds |
| "who is the president of sri lanka" | Phone | Correct with the name, 5 seconds, after a fix (it first described only the post) |

Not tested on the phone: asking by voice, the source line in RoboFace.
