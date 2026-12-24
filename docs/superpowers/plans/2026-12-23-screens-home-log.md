# Screens: the app shell, Home and Log

**Linear:** ALI-6750
**Planner:** planner-tidalwatch-1
**Epic:** ALI-6697
**Blocked by:** ALI-6741
**Model:** opus/high
**Files:**
- android/app/src/main/kotlin/dev/alinanova/tidalwatch/ui/shell/**
- android/app/src/main/kotlin/dev/alinanova/tidalwatch/ui/home/**
- android/app/src/main/kotlin/dev/alinanova/tidalwatch/ui/log/**
- android/app/src/main/kotlin/dev/alinanova/tidalwatch/ui/common/**
- android/app/src/main/kotlin/dev/alinanova/tidalwatch/ui/theme/**
- android/app/src/main/kotlin/dev/alinanova/tidalwatch/MainActivity.kt
- android/app/src/main/kotlin/dev/alinanova/tidalwatch/di/**
- android/app/src/main/res/**
- android/app/src/main/AndroidManifest.xml
- android/app/src/test/**
- android/app/build.gradle.kts
- android/app/dependencies/**
- android/gradle/libs.versions.toml
- android/CONSTRAINTS.md
- DESIGN.md

Spec: `docs/specs/2026-12-23-android-architecture-and-quality.md` section 2 ("How a screen is
built") and section 3; plan 7 of its section 6. Rules: `DESIGN.md` section 6,
`HANDOFF.md` sections 2, 9 and 10, `android/CONSTRAINTS.md`, and the notes in ALI-6749.
Behaviour and every word come from `index.html`: the page shell (`<header>`, `<nav>`),
`renderHome`, `askDate`, `askRange`, `saveRange`, `addEarlier`, `askStarted`, `updateLog`,
`toggleFlow`, `toggleSym`, `renderLog`, `nice`, `plural`, the tide code (`tidePath`,
`applyTide` and the `.tide` styles) and `splash`. Read them all before the first task.
Never edit the file.

## Goal

The app opens on a real Home screen, with a working Log screen beside it: the top bar, the
bottom bar with four tabs, the tide background, the fin splash, the sheets that ask
questions, and everything Home and Log do in the web app except tips. History and Settings
are tabs that show nothing yet (plan 8 fills them). After this plan the app can be used to
log, on real storage.

Not in this plan: History and Settings (plan 8); the Tips card on Home (the tips plan);
reminders and opening Log from one (the reminders plan); the lock; moving the words under
the wording guard (plan 9, though every word already goes in `strings.xml` here).

## Decisions

| Topic | Decision | Why |
|---|---|---|
| Moving between tabs | No navigation library. The shell keeps the selected tab and the Log screen's day in saved state. Back from another tab goes to Home; back on Home leaves the app, with the system's back preview | Four tabs and no deep stack do not need one, and it would be another shipped library |
| View models | `androidx.lifecycle` view models, one per screen, with factories in `di` | Spec section 2. Use only lifecycle parts that the release dependency list already has (declaring one directly because `buildHealth` asks is not a new library). `lifecycle-viewmodel` and `lifecycle-runtime-compose` are expected to be there already (2.11.1 looked up on 23 Dec 2026). If `lifecycle-viewmodel-compose` would be new to the list, do not add it and do not stop: get the view models in `MainActivity` with `by viewModels { factory }` and pass them down |
| "Today" | View models take a `Flow<LocalDate>` and never read the clock. `di` builds the real one, which emits again at midnight and when the app comes to the front, so the day turns over without a restart | `:core` and the view models stay testable with a fixed day |
| The heads-up banner's words | One message per day: `pick(HEADS_UP, x)` with `x` derived from the date, so it does not change each time the screen redraws | The web app picks a new one on every redraw, which would flicker here |
| Saving on Log | Every tap saves at once through `LogRepository.updateDay`. The note saves as it is typed, at most a few times a second. A waiting save belongs to the day it was typed for, and is written at once when the day changes, the field loses focus, the tab changes or the app stops; a save must not be lost because the view model's scope ended. What comes back from the repository never overwrites text while it is being typed |
| The Log day | Kept across rotation and process death. If it was "today" when last used and the day has turned, it moves on to the new today | The web app starts on today after a reload; nobody should log on yesterday by accident |
| Before the data arrives | Until both repositories have emitted once, the shell draws only its background in the phone's light or dark colour: no status words, no theme | Otherwise each start flashes "Not enough info yet." in Classic colours | "Saved on this phone as you go." |
| Dates in sheets | A field that opens Material's date picker as a dialog (it is too wide to sit inside a padded sheet at 360dp). No day after today can be picked. In the date sheet for "ended", no day before the start either. In the range sheet the end is not limited by the start, and has a way to clear it. Dates go in and out as `LocalDate`; if the picker only gives milliseconds, convert as UTC in one tested function | The web app's limits, exactly |
| Closing a sheet | Swiping it away, tapping outside or going back is "Cancel": nothing is written, and the add-again loop ends. For `StartedSheet` that means neither "Yes" nor "Not yet" | "Not yet" marks days for good, so it must be a tap on its button |
| The fin splash | As the web app's `splash`: after a change that leaves the day logged (taps and note typing; not starts or ends), and at most once in 5 seconds | Copy, including the limit |
| An end chosen in the range sheet | Through `validEnd` from `:core` on save | The web app silently drops an end before the start or more than 20 days after |
| Words | Every string the screens add goes in `res/values/strings.xml`, copied from the web app character for character, emoji and the en dash in "maybe 3–7 days" included. Plurals as Android plurals that give the web app's exact English. The words that already live in `:core` under golden tests (flow words, built-in symptoms, shark facts, heads-up messages) stay there and are not copied. Dates read as the web app's `nice` does: weekday, month and day, short, in the phone's own order | `HANDOFF.md` section 6; plan 9 guards this file |
| Motion | The tide and the fin splash do not move when the phone's "remove animations" setting is on: the tide is drawn still, the splash is skipped | `HANDOFF.md` section 10 |
| Notes from the theme review (ALI-6749) | Outlined buttons write their label in `onSurface`. A selected symptom chip has an outline. Flow chips have no border. The bottom bar gets a picture at 360dp wide and the largest font; if "Settings" clips, shrink nothing: let labels wrap or drop to icons with labels for screen readers, and say which | From the screenshot review |

## Names other plans rely on

| Name | Where | Shape |
|---|---|---|
| `AppShell` | `ui.shell` | The scaffold: top bar with the fin and "Tidal Watch", `FlagStripe`, the tide behind the content, the bottom bar, the selected tab. `Tab` is `HOME, LOG, HISTORY, SETTINGS` |
| `ShellState.openLog(date)` | `ui.shell` | Switches to Log on that day. Home's "Log today" and "More…" use it; plan 8's calendar and the reminders plan will too |
| `TideBackground(level, enabled)` | `ui.common` | `level` from `tideLevel`; hidden when `Settings.tide` is false |
| `FinSplash` | `ui.common` | Shown once after a change that leaves a day logged, as the web app's `splash` |
| `QuestionSheet`, `DateSheet`, `RangeSheet`, `StartedSheet` | `ui.common` | Material bottom sheets for the web app's `ask`, `askDate`, `askRange`, `askStarted`. Plan 8 reuses `RangeSheet` to edit a past shark week (it has the "Remove" button there) |
| `HomeState`, `HomeEvent`, `HomeViewModel`, `HomeScreen(state, onEvent)` | `ui.home` | As spec section 2. One `onEvent: (HomeEvent) -> Unit`, not a callback per button: detekt's parameter limit is 5 |
| `LogState`, `LogEvent`, `LogViewModel`, `LogScreen(state, onEvent)` | `ui.log` | The same |
| `AppContainer.today` | `di` | `Flow<LocalDate>`, as in Decisions |

## What Home shows

Copy the logic of `renderHome` exactly. In short, top to bottom:

1. **Status card.** One of the web app's status lines and its second line, by the same
   conditions (active; more than 14 days past the guess; days until; today; a little late;
   not enough info, in its two wordings). Then the "before" hint, only with a prediction,
   and the "after" hint; then the heads-up banner when `inHeadsUpWindow` is true.
2. **"Did shark week start?" card**, when not active and `recentUncovered` finds a day. Its
   button opens `StartedSheet`: "Yes, it started" adds the chosen start; "Not yet" marks
   every day of that run of flow days as not a start.
3. **Four buttons**: "Shark week started" (date sheet, default today), "Shark week ended"
   (disabled unless active; not before the start), "Log today" (adds " (edit)" when today
   has a log) and "Add an earlier one" (range sheet, start defaulting to 28 days ago; after
   adding, the sheet opens again for the next one, until cancelled).
4. **Quick card.** Its title changes when active. Flow chips only when active, or today has
   a flow value (`flow != null`: "none" counts, so do not use `hasFlow`), or the guess is
   within 3 days either way. Then the 6 most used symptoms
   (`mostUsedSymptoms` with the built-in list), plus any of today's that are not among
   them, then "More…". Tapping a flow chip that leaves today an uncovered flow day opens
   `StartedSheet`.
5. **Shark fact**, `factOfDay` over `SHARK_FACTS`.

No tips card. Nothing counts days logged, and nothing remarks on a gap.

## What Log shows

Copy `renderLog`: the day (not after today), the five flow chips (tapping the selected one
clears it), "How it feels" with the built-in symptoms then the user's own, "Add your own"
(trimmed, at most 40 characters, empty ignored; added to the user's symptoms if new, and
selected for the day), the note, and "Saved on this phone as you go." A flow tap that
leaves that day an uncovered flow day opens `StartedSheet`.

## Tests this plan must have

| Test | Proves |
|---|---|
| `HomeViewModel`, with the fakes and a fixed day | Each status wording at both edges of its condition; hints present and absent; the banner only in the window and the same all day; the start card; each button's effect on the repositories; the quick card's flow-chip rule at 3 and 4 days, and that tapping "none" keeps the row; the symptom list's order and the extras; "Not yet" marks the whole run |
| `LogViewModel` | Toggles; clearing the last thing removes the day; add-your-own's trimming, 40 limit, repeat and empty cases; the note is saved on leaving, and a note typed just before a day change lands on the day it was typed for; the Log day moves on with today only if it was today; 20 quick toggles of different chips all land (through `updateDay`) |
| Sheet logic | `validEnd` applied; clearing the end; editing replaces; the add-again loop ends on cancel and on dismiss; dismissing `StartedSheet` writes nothing |
| Splash | Shown for taps and typing that leave the day logged, not for a removal, a start or an end; not twice within 5 seconds (test clock) |
| Loading | Nothing but the background is drawn until both repositories have emitted |
| The today flow | Emits at midnight and on return to the front, with a test clock |
| Screenshots, Home | No data; one start; a guess some days off with both hints; the heads-up banner; active on day 3 with flow chips; the start card; a busy day with long custom symptoms. Each in Classic light. Plus: the typical one in Classic dark, in Trans dark (the stripe), and at the largest font |
| Screenshots, Log | Empty day; a typical day; a busy day with many custom symptoms and a long note; the largest font |
| Screenshots, sheets and shell | Date sheet, range sheet (add and edit forms), started sheet; the bottom bar at 360dp and the largest font; the tide at three levels, still |
| Strings | A test that scans the sources under `ui` and fails on a string literal handed to a text composable (words from `:core` come in as values, so they pass); the status lines and plurals equal the web app's for 0, 1, 2 and 14 days |
| Accessibility | Every tappable thing is at least 48dp; chips announce selected or not; the fin, the tide and the stripe are hidden from screen readers; the status card reads as one sentence |

Pictures use only words from the web app and made-up data: built-in symptom words,
invented dates, no names. How to take them:

- A sheet is its own window, so the theme plan's way of capturing the root may not see it.
  Capture the sheet's content composable directly, or the whole screen; settle which in
  Task 3 and use it throughout.
- The date picker marks the real current day. Show it on a month well in the past, so the
  picture does not change with the calendar.
- At the largest font Home is longer than the screen: use a taller device for those.

Test libraries, none shipped: `kotlinx-coroutines-test` 1.11.0 and Turbine 1.2.1 (looked up
on 23 Dec 2026; look up again).

## Known traps

- **Never-show words and guilt.** Nothing on these screens may count, score or remark on how
  often the user logs. Predictions keep the web app's "only a guess" wording.
- **Never log** dates, flow, symptoms or notes, in debug builds either.
- **The note field and the keyboard.** Edge to edge with the keyboard open: the note stays
  visible, and the bottom bar does not ride up over it. This may need the activity's
  `windowSoftInputMode` in the manifest; add no permission.
- **State across rotation and process death.** The selected tab, the Log day and an open
  sheet's typed values survive; a half-typed note is already saved.
- **Do not hold a `History` in saved state.** Read it from the repository.
- **Architecture rule 3.** `ui` sees only `:core` interfaces and never imports `data` or
  `di`. View model factories live in `di`.
- **Coverage.** Composables are left out, so the logic must sit in the view models, where the
  70% floor applies.
- **Largest font and narrow screens.** Chip rows wrap; buttons in a row of two stack when
  they do not fit. Test at 360dp.
- **The fin in the top bar** is the web app's small drawing (two paths in `<header>`); in
  themes other than Classic its wave takes the accent colour, as the web app's style rule
  does.
- **New pictures are committed** with the change, by `mise run screenshots`.

## Build rules

Gradle through mise. **The emulator is one at a time:** before Task 7, ask the coordinator
(`swarm send coordinator "worker-<ID> asks for the emulator"`), and tell it when it is free.

## Tasks

### Task 1: Refresh against base

`git fetch origin`, merge `origin/main` if it moved, `mise trust`, `mise install`,
`mise run check` must pass. Read the web app parts named at the top, ALI-6749, and the
`DONE` notes on ALI-6731 and ALI-6741.

### Task 2: The shell

View models (see Decisions), the today flow, the loading state, `AppShell` with
the four tabs, the theme taken from `SettingsRepository`, `MainActivity` showing it. Done
when the shell's tests and pictures pass in `mise run check`.

### Task 3: Shared parts

`TideBackground`, `FinSplash`, the four sheets, with tests and pictures. Done when
`mise run check` passes.

### Task 4: Home's logic

`HomeState`, `HomeViewModel` and its tests. Done when every row of the Home test passes.

### Task 5: Home's screen

`HomeScreen`, strings, pictures. Done when `mise run check` passes.

### Task 6: Log

`LogState`, `LogViewModel`, `LogScreen`, strings, tests, pictures. Done when
`mise run check` passes.

### Task 7: On an emulator

On `tidalwatch-pixel10-api37` (headless, `ANDROID_SERIAL` set), then
`tidalwatch-pixel6-api36`: install, add two earlier shark weeks, log today with flow and a
note, answer the "did it start?" sheet, force-stop and reopen (all of it is still there),
rotate, switch dark mode, switch "remove animations" on. Screenshots of Home and Log from
each, saved under `~/.local/state/swarm/screenshots/<plan ID>/` and posted on the issue.

### Task 8: Docs, review and merge

- `DESIGN.md` section 6: one line each for "no navigation library" and the daily heads-up
  wording.
- Close ALI-6749 with a line per note saying what was done.
- Run the `swarm:converge` agent, the merge review in `CLAUDE.md`, and the screenshot review
  (an Opus subagent over the pictures and the web app's wording).
- `DONE` message: what ships that is new (from the dependency list's diff), every place the
  screens differ from the web app and why, the pictures' comment link, and "check by hand"
  for anything the emulator could not show.
