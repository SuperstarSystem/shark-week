# Screens: History and Settings

**Linear:** ALI-6759
**Planner:** planner-tidalwatch-1
**Epic:** ALI-6697
**Blocked by:** ALI-6750
**Model:** sonnet/high
**Files:**
- android/app/src/main/kotlin/dev/alinanova/tidalwatch/ui/history/**
- android/app/src/main/kotlin/dev/alinanova/tidalwatch/ui/settings/**
- android/app/src/main/kotlin/dev/alinanova/tidalwatch/ui/common/**
- android/app/src/main/kotlin/dev/alinanova/tidalwatch/ui/shell/**
- android/app/src/main/kotlin/dev/alinanova/tidalwatch/di/**
- android/app/src/main/kotlin/dev/alinanova/tidalwatch/MainActivity.kt
- android/app/src/main/res/**
- android/app/src/test/**
- android/app/build.gradle.kts
- android/CONSTRAINTS.md
- DESIGN.md

Spec: `docs/specs/2026-12-23-android-architecture-and-quality.md` sections 2 and 3; plan 8 of
its section 6. Rules: `DESIGN.md` section 6, `HANDOFF.md` sections 2, 9 and 10,
`android/CONSTRAINTS.md`. Behaviour and every word come from `index.html`:
`renderHistory`, `editPast`, `saveRange`, `addEarlier`, `renderSettings` (only the cards
named below), `allGear`, the `THEMES` list, and the `.cal`, `.day`, `.legend`, `.list` and
`.themes` styles. Read them, and the Home and Log plan
(`docs/superpowers/plans/2026-12-23-screens-home-log.md`) with its `DONE` notes on
ALI-6750, before the first task. Build these two screens the way that plan built its two:
same state and event shapes, same sheets, same way of taking pictures, same strings rule.
Never edit `index.html`.

## Goal

The History and Settings tabs work. History shows the month calendar and the list of past
shark weeks, and edits both. Settings changes the colour theme, the tide background, the
heads-up days and the things the user wears or uses, shows the version, and deletes
everything. After this plan the app does everything the web app does that needs no
permission, no key and no file.

Not in this plan, each with its own plan that adds its own card to Settings: phone
reminders, check-in reminders and the link to Android's notification settings (reminders);
tips, the key and the model (tips); app lock and hiding in recent apps (lock); backups
(backups). The web app's "App updates" card is not built: the app makes no network call
for it; the app is updated by Obtainium or a downloaded APK (`DESIGN.md` section 10).

## Decisions

| Topic | Decision | Why |
|---|---|---|
| Settings has four slots | The screen's order is the web app's: Colour theme, Tide background, Heads-up, Things I wear or use, Tips, App lock, Your data, then the version line. This plan builds the five that are not Tips and App lock. Later plans fill four slots, `SettingsSlot`: `HEADS_UP` (drawn inside the Heads-up card, under the days), `TIPS` and `APP_LOCK` (whole cards at their places), `YOUR_DATA` (drawn inside Your data, above "Delete everything"). An empty slot draws nothing | In the web app reminders sit inside the Heads-up card and backups inside Your data. Four later plans add content; none should have to rewrite the screen |
| Heads-up card | Here it holds only "Heads-up this many days before", 1 to 7, saved with `Settings.withHeadsUpDays`. The reminders plan adds the rest of the card | The rest needs the notification permission |
| Week starts on Monday | Always, with the web app's letters M T W T F S S | The web app does not follow the phone's setting here |
| A day after today | Shown, not tappable | Log cannot hold a day after today. The web app lets the tap through; this is a difference on purpose, record it in `DESIGN.md` |
| The month shown | Starts on the current month; kept across rotation and process death; the arrows have no limit either way | As the web app within one visit |
| The calendar's marks | Exactly the web app's five: filled for `sharkDays`, a dot for a logged day, a ring for today, dashed for the guess (only when the guess is today or later), and the flow shade from `LocalFlowColors` for spotting to heavy (not for "none") | `renderHistory` |
| How marks combine | As the `.day` styles: a flow shade replaces the shark-week fill and sets the number's colour, and the shark-week border stays; the today ring is drawn outside everything; the dot takes the number's colour; a day logged with "none", or with only symptoms or a note, has the dot and no shade | Read the CSS; do not guess |
| Under the list | "Add an earlier one", the same sheet and add-again loop as Home's (one shared piece of logic, not a copy), and "Nothing logged yet." when the list is empty. A length is the end minus the start plus one, from the stored end | `renderHistory` |
| Read aloud | Each day is one item: the full date, then what marks it ("shark week", the flow word, "something logged", "the guess for the next start"), and "today". The legend's colour squares are hidden; its words are read | Colour is never the only signal for a screen reader |
| Editing a past shark week | `RangeSheet` from the Home and Log plan in its edit form, with "Remove"; saved with `LogRepository.changeSharkWeek` or `removeSharkWeek`. "Remove" acts at once, as in the web app | One sheet for add and edit |
| Theme choices | Eight: the web app's seven in its order with its names and all of each one's preview colours in order (`THEMES`: four for most, five for Trans, seven for Agender), then the wallpaper choice with the name `DESIGN.md` gives it (if it gives none, "Match my wallpaper", written into `DESIGN.md`), its swatches being the current scheme's background, surface, primary and tertiary. Tapping one applies it at once | `DESIGN.md` section on look and feel |
| Things I wear or use | The built-in suggestions from `:core` then the user's own; tap toggles; "Add your own" trims, cuts at 40, ignores empty, adds to the user's list if new and selects it | `renderSettings` |
| Delete everything | The web app's question and two buttons, word for word. On "Delete everything": the logs are cleared, then the settings reset, then each step that later plans register (the key, the lock, saved tips), every one attempted even if an earlier one failed. The app stays on Settings, as the web app does. If any step failed, the question is shown again so the user can retry: there are no web app words for a failure and this plan adds none | The question promises "All logs, settings and your key". Each later plan must add its own data to this one place |
| Version | "App version" and the version name, at the bottom. No button. The name reaches the screen as state, read once in `di` from the installed package, so pictures use a fixed value | No update check |
| Saving | Every change saves at once through `SettingsRepository.update`; nothing has a Save button | As the web app |

## Names other plans rely on

| Name | Where | Shape |
|---|---|---|
| `HistoryState`, `HistoryEvent`, `HistoryViewModel`, `HistoryScreen(state, onEvent)` | `ui.history` | As the Home and Log plan's |
| `SettingsState`, `SettingsEvent`, `SettingsViewModel`, `SettingsScreen(state, onEvent, modifier, slots)` | `ui.settings` | `slots: Map<SettingsSlot, @Composable () -> Unit>`, empty by default. It is put together where the shell gets its view models (see ALI-6750's `DONE` notes), so a later plan's content can have its own view model. Every public composable takes `modifier: Modifier = Modifier` |
| `SettingsSlot` | `ui.settings` | `HEADS_UP, TIPS, APP_LOCK, YOUR_DATA` |
| `SettingsCard(title) { ... }` | `ui.settings` | The frame every card uses: `TidalCard`, the heading, the web app's small grey text style for explanations |
| `ToggleRow(label, checked, onChange)` | `ui.common` | The web app's `.toggle` row: the whole row is the switch's touch target and is read as one item |
| `AppContainer.deleteEverything()` and `AppContainer.onDeleteEverything(step)` | `di` | The second registers a `suspend () -> Unit`. `ui` never imports `di`: `SettingsViewModel` takes `deleteEverything: suspend () -> Boolean` (true when every step worked) from its factory |

## Tests this plan must have

| Test | Proves |
|---|---|
| `HistoryViewModel`, fakes and a fixed day | The grid for a month starting on each weekday, 28, 29, 30 and 31 days, December to January; each mark alone and together; the guess mark absent when the guess is before today; "none" gets no shade; days after today are not tappable; the list newest first with each wording ("first one logged", "3 days after the one before", "1 day", "length not logged"); edit, remove, add-again |
| `SettingsViewModel` | Each control writes the right field; heads-up clamps to 1 to 7; gear toggle and add-your-own cases (trim, 40, repeat, empty, a built-in name typed again); theme applies |
| Delete everything | Cancel and dismiss do nothing; confirm clears logs and settings and runs each registered step once, also when one step fails: the others still run, the result is false and the question shows again. The app stays on Settings |
| Screenshots, History | No data; a typical month with every mark; a month that needs six rows; the list with one, and with many; Classic light and dark; a flag theme; the largest font; 360dp wide |
| Screenshots, Settings | Each card; the whole screen top and bottom; the theme card with each of the eight selected is not needed: one selected in light, one in dark; the delete question; the largest font |
| Strings and accessibility | As the Home and Log plan: the source scan passes; every target at least 48dp (a calendar day too, at 360dp wide); the calendar's read-aloud text for a day with every mark |

Pictures use only words from the web app and made-up data.

## Known traps

- **Seven columns at 360dp.** Seven 48dp targets need 336dp, which leaves 12dp a side for
  the screen margin and the card's padding together. So: the calendar grid has no gaps
  between cells and at most 12dp a side in total around it on a 360dp screen (let the grid
  reach nearer the card's edge than the text does), and the visible square is drawn inset
  inside its cell. Do not shrink the target. At the largest font the day numbers must not
  clip.
- **Nothing here counts or judges.** The list says how long and how far apart, as the web
  app does, and nothing more: no averages, no "regular", no totals.
- **The dashed guess is a guess.** Keep the legend's wording exactly.
- **Dates** come from `:core` as `LocalDate`. Month names and the list's dates follow the
  phone's language settings, as the web app's do; pin the locale in tests.
- **The wallpaper theme** needs no permission. Under Robolectric its colours are the
  system's fixed defaults, which is enough for the pictures; real wallpaper colours are
  checked on the emulator in Task 6.
- **Do not build the missing cards as disabled placeholders.** A card appears when its plan
  lands.
- **Architecture rule 3 and coverage**: as in the Home and Log plan. Logic in view models.

## Build rules

Gradle through mise. **The emulator is one at a time:** before Task 6, ask the coordinator
(`swarm send coordinator "worker-<ID> asks for the emulator"`), and tell it when it is free.

## Tasks

### Task 1: Refresh against base

`git fetch origin`, merge `origin/main` if it moved, `mise trust`, `mise install`,
`mise run check` must pass. Read what the top of this plan names.

### Task 2: History's logic

`HistoryState`, `HistoryViewModel` and its tests. Done when every row of its test passes.

### Task 3: History's screen

The calendar, the legend, the list, the sheets wired in, strings, pictures. Done when
`mise run check` passes.

### Task 4: Settings' logic

`SettingsState`, `SettingsViewModel`, `AppContainer.deleteEverything`, the two new view
models wired in where ALI-6750 wired its own, and their tests.

### Task 5: Settings' screen

`SettingsCard`, `ToggleRow`, the five cards, the delete question, the version line, strings,
pictures. Done when `mise run check` passes.

### Task 6: On an emulator

On `tidalwatch-pixel10-api37` (headless, `ANDROID_SERIAL` set), then
`tidalwatch-pixel6-api36`: with a few shark weeks and logs added, page the calendar, tap a
day into Log and come back, edit and remove a past one, change every theme (the wallpaper
one too), switch the tide off and on, add a thing of your own, force-stop and reopen (all
kept), delete everything (still on Settings, with the defaults back; Home then shows "Not enough info yet."). TalkBack reads a calendar
day as the plan says. Also the checks ALI-6741 left for a device: type a note with a rare
word, delete everything, then with `adb shell run-as` on the debug app look for that word
in every file under `databases/` and `files/` (it must be gone), and list those files'
permissions (readable by the app only). Screenshots saved under `~/.local/state/swarm/screenshots/<plan ID>/`
and posted on the issue.

### Task 7: Docs, review and merge

- `DESIGN.md` section 6: days after today are not tappable; no "App updates" card.
- Run the `swarm:converge` agent, the merge review in `CLAUDE.md`, and the screenshot
  review (an Opus subagent over the pictures and the web app's wording).
- `DONE` message: every place the screens differ from the web app and why, how a later plan
  adds a Settings card and a delete step, the pictures' comment link, and "check by hand".
