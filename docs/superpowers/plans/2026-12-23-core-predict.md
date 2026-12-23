# Core: data shapes, prediction and the golden data

**Linear:** ALI-6705
**Planner:** planner-tidalwatch-1
**Epic:** ALI-6697
**Blocked by:** ALI-6698
**Model:** sonnet/high
**Files:**
- android/core/src/main/kotlin/dev/alinanova/tidalwatch/core/model/**
- android/core/src/main/kotlin/dev/alinanova/tidalwatch/core/predict/**
- android/core/src/test/kotlin/dev/alinanova/tidalwatch/core/model/**
- android/core/src/test/kotlin/dev/alinanova/tidalwatch/core/predict/**
- android/core/src/test/resources/golden/**
- android/core/build.gradle.kts
- android/gradle/libs.versions.toml
- android/tools/golden/**
- mise.toml
- DESIGN.md

Spec: `docs/specs/2026-12-23-android-architecture-and-quality.md` (sections 2 and 3; plan 3
in section 6). Rules for the logic: `DESIGN.md` section 5 and `HANDOFF.md` sections 6, 7
and 10. The source of truth for behaviour is `index.html`: the block between `// <predict>`
and `// </predict>`, and the functions under "Derived info" and "Spotting -> did shark week
start?". Read them before the first task. Never edit `index.html`.

## Goal

`:core` gets its data shapes and every prediction function the web app has, and a set of
golden files, made by running the web app's own code, that the Kotlin tests must reproduce
exactly. After this plan the app predicts as the web app does, proved by a machine.

Not in this plan: tide level, reminder decisions and messages, the shark fact list, tips
text, the backup format, settings and the repository interfaces (plan 4, which also adds
`Settings` to the `model` package).

## Decisions

| Topic | Decision | Why |
|---|---|---|
| Dates | `java.time.LocalDate` everywhere. No strings, timestamps or milliseconds for days | `HANDOFF.md` section 10 |
| "Today" | Every function that needs it takes `today: LocalDate`. Nothing reads a clock | `HANDOFF.md` section 6 |
| State | Functions take what they need as parameters. No global state, no singletons holding data | The web app's `S` global does not come over |
| Hints with equal counts | Sorted by hits, most first; equal hits go by name, A to Z (plain string order) | The web app leaves equal hits in the order the days were first logged, which the database does not keep. Home shows only the first hint, so with a tie the Android app may name a different symptom than the web app would. The rule here is fixed and does not depend on storage. Record it in `DESIGN.md` section 5 in this plan |
| Invalid dates | Not this plan's problem: these functions take `LocalDate`. The backup reader (plan 4) decides what to do with a date like 31 February | Keeps this code total |
| JSON in tests | `kotlinx-serialization-json` as a test dependency of `:core` to read the golden files | Plan 4 needs the same library for backups |
| Node | Plain Node from `mise.toml`, no npm packages, no `package.json` | One small script |

## Names other plans rely on

Package `dev.alinanova.tidalwatch.core.model`:

| Name | Shape |
|---|---|
| `Flow` | Enum `NONE, SPOTTING, LIGHT, MEDIUM, HEAVY`, each with `key`: the web app's word (`none`, `spotting`, `light`, `medium`, `heavy`), and `Flow.fromKey(String): Flow?` |
| `DayLog` | `date: LocalDate`, `flow: Flow?` (null when not logged), `symptoms: List<String>`, `note: String`. `hasFlow` is true for any flow but `NONE` and null |
| `SharkWeek` | `start: LocalDate`, `end: LocalDate?` |
| `History` | `sharkWeeks: List<SharkWeek>` (sorted by start, one per start), `logs: Map<LocalDate, DayLog>`, `notStart: Set<LocalDate>`. `starts` gives the start dates in order. Building one from unsorted or repeated starts sorts and drops repeats; when two share a start, the last one given wins |

Package `dev.alinanova.tidalwatch.core.predict`:

| Name | Web app function | Shape |
|---|---|---|
| `Prediction` | result of `predict` | Sealed: `None`; `NeedMore(last)`; `Ok(last, median: Int, gaps: List<Int>, next, low, high)` |
| `predict(starts)` | `predict` | Takes any collection of dates |
| `SymptomHint` | items of `symptomHints` | `name`, `offset: Int`, `hits: Int`, `seen: Int` |
| `symptomHints(starts, logs)` | `symptomHints` | |
| `symptomHintsAfter(sharkWeeks, logs)` | `symptomHintsAfter` | |
| `mostUsedSymptoms(logs, n, defaults)` | `mostUsedSymptoms` | |
| `factOfDay(date, facts)` | `factOfDay` | Generic over the list's item type |
| `activeStart(history, today)` | `activeStart` | `LocalDate?` |
| `sharkDays(history, today)` | `sharkDays` | `Set<LocalDate>` |
| `inHeadsUpWindow(prediction, history, headsUpDays, today)` | `inWindow` | |
| `uncoveredFlowDay(history, day)` | `uncoveredFlowDay` | |
| `runStart(history, day)` | `runStart` | |
| `recentUncovered(history, today)` | `recentUncovered` | `LocalDate?` |

All are top-level functions or members of plain objects, with no Android import.

## Exact numbers

From the web app, version 15. If the web app has moved on, its code wins: use what it does
now, and list every number that differs from this table in the `DONE` message.

| Rule | Number |
|---|---|
| A gap between starts counts only if it is | 15 to 90 days, both included |
| The guess | last start plus the median of the counted gaps, rounded half up |
| The range | from the last 6 counted gaps, and never narrower than the median minus 2 to plus 2 |
| Before the first counted gap | `NeedMore`; with no starts, `None` |
| A start with no end is active for | 0 to 10 days after it, and only if it is the latest start |
| A logged end counts only if it is | 0 to 19 days after its start |
| Hints before a start look at | 1 to 4 days before; a start counts only if any day in those 4 has a log |
| Hints after an end look at | 1 to 5 days after; same rule for counting |
| A hint needs | at least 2 hits, at least 2 counted starts, and hits on at least half of them |
| Heads-up window | from `headsUpDays` before the guess to 3 days after it, and never while one is active |
| A flow day is already covered when a start is | from 12 days before it to 3 days after it |
| `recentUncovered` looks back | today and the 3 days before |

## Known traps

- **Rounding.** JavaScript's `Math.round` rounds a half upwards. A median of two gaps can end
  in .5. Kotlin's `roundToInt` does the same for these values; say so in a test with gaps
  28 and 29.
- **Ties.** In both hint functions the smaller offset wins a tie for one symptom (the web
  app only replaces on strictly more hits). Between symptoms with equal hits, see Decisions.
  `mostUsedSymptoms` breaks ties by comparing the names as plain strings, as JavaScript's
  `<` does; Kotlin's `compareTo` on `String` gives the same order.
- **"Has a log".** The web app counts a day as logged if it has any entry at all, even one
  with no symptoms and no flow. Keep that: a `DayLog` in the map counts.
- **`factOfDay`** hashes the date written as `YYYY-MM-DD` with 32-bit unsigned arithmetic
  (`h * 31 + code`, kept to 32 bits). Use `UInt`. Test it against the golden file.
- **Repeated starts** are dropped and starts are sorted before anything else.
- **`symptomHintsAfter`** only uses shark weeks with an end that counts (0 to 19 days).
- **An end that does not count still counts as an end for `activeStart`.** The web app
  returns no active start if the latest start has any end at all. `sharkDays` then gives
  just the start day for it. Test both with such an end while today is within 10 days.
- **The ranges can cross a month or a year end**, and a leap day. Include those in the tests.
- **No user data in test names, logs or failure messages** beyond made-up dates and the
  built-in symptom words.

## The golden data

`android/tools/golden/generate.mjs`, run with Node from the repository root:

- Reads `index.html`, takes the text between the two markers, and evaluates it. It fails with
  a clear message if a marker is missing or one of the five golden functions (`predict`,
  `symptomHints`, `symptomHintsAfter`, `mostUsedSymptoms`, `factOfDay`) is not defined.
- Takes `DEFAULT_SYMPTOMS` and `APP_VERSION` from `index.html` too (they sit outside the
  markers), fails if either is missing, and writes the symptom list into the file as an
  input. The Kotlin test reads it from there.
- Makes histories with a small seeded random generator written in the script (a fixed seed;
  never `Math.random` and never today's date), so two runs give byte-for-byte the same files.
- At least 300 histories, covering: empty; one start; regular; irregular; repeated dates;
  gaps under 15 and over 90 days; exactly 15 and exactly 90; two gaps whose median ends in
  .5; more than 6 gaps; logs with symptoms before starts and after ends, including ties
  between offsets and between symptoms; ends missing, before the start, and 20 or more days
  after it; month, year and leap-day crossings.
- For each history it records the input and the web app's answers for `predict`,
  `symptomHints`, `symptomHintsAfter` and `mostUsedSymptoms` (with `n` of 3 and 6 and the web
  app's default symptom list). Both hint answers are re-sorted by hits, then name, before
  they are written (see Decisions); nothing else about them changes.
- `factOfDay` does not depend on a history: one separate section, 30 dates against a list
  of 7 items.
- Hint cases must include: hits on exactly half the counted starts and just under half; 1
  hit and 2 hits; a symptom at offsets 4 and 5 before a start, and 5 and 6 after an end;
  ends 0, 19 and 20 days after the start; two symptoms with equal hits.
- Writes `android/core/src/test/resources/golden/predict.json` with a header: the web app's
  `APP_VERSION`, the commit that last changed `index.html`
  (`git log -1 --format=%H -- index.html`), the seed, and the SHA-256 of the block between
  the markers.
- `--check` writes nothing: it makes the data again and fails only if the block's hash, an
  input or an answer differs from the committed file. A different version or commit alone
  is printed, not failed.

mise tasks: `mise run golden` (write) and `mise run golden-check` (`--check`). Neither is part
of `mise run check`: the web app changes on `main` without warning, and that must not break
other workers' builds. The planner runs `golden-check` when `index.html` moves.

## Tests this plan must have

| Test | Proves |
|---|---|
| Golden test | Every history in `predict.json` gives the same answer in Kotlin for all five functions, field by field. It fails if the file has fewer than 300 histories |
| `predict` rules | Each row of "Exact numbers" that concerns it, at both edges (14, 15, 90 and 91 days; 6 and 7 gaps; the rounding case) |
| Derived functions | `activeStart` at day 0, 10 and 11, with an end, and when a later start exists; `sharkDays` for a closed week, an active one, an end that does not count, and a lone start; `inHeadsUpWindow` at both edges and while active |
| Start detection | `uncoveredFlowDay` at 12 and 13 days after a start and 3 and 4 days before one, with `NONE`, and with a day in `notStart`; `runStart` over a run of flow days and a single day; `recentUncovered` picking the latest of several and finding none |
| Hint rules | The edges listed under "The golden data", written as unit tests too; and a `logs` map built out of date order with two symptoms on equal hits, which must still come out A to Z |
| Model | `Flow.fromKey` for each word and an unknown one; `History` sorting, dropping repeats, and the last-one-wins rule |

The functions outside the markers (derived and start detection) have no golden data: they
read the web app's global state. Port them by reading the code, and write their tests from
the rules above.

## Build rules

No build slots and no emulator. Run Gradle through mise (`mise trust` first in a new
worktree).

## Tasks

### Task 1: Refresh against base

`git fetch origin`, merge `origin/main` if it moved, `mise trust`, `mise install`. Check that
the skeleton is there (`mise run check` passes). Read the parts of `index.html` named at the
top, note its `APP_VERSION`, and compare the numbers with "Exact numbers".

### Task 2: The golden generator

Write `android/tools/golden/generate.mjs` and the two mise tasks, and commit the generated
`predict.json`. Done when `mise run golden` twice in a row leaves `git status` clean after
the first commit, and `mise run golden-check` passes.

### Task 3: The data shapes

The `model` package with its tests. Done when `mise exec -- ./gradlew :core:test` passes
from `android/`.

### Task 4: Prediction and hints

`predict`, `symptomHints`, `symptomHintsAfter`, `mostUsedSymptoms`, `factOfDay`, the golden
test and the rule tests. Add `kotlinx-serialization-json` (look the version up; 1.13.0 on
23 Dec 2026) to the catalog as a test dependency of `:core`, Parse with `JsonElement`; do not
add the serialization Gradle plugin. Done when the golden test passes on all histories.

### Task 5: Derived functions and start detection

The other six functions with their tests. Add the rule for hints with equal counts to
`DESIGN.md` section 5, in one line. Done when `mise run check` passes.

### Task 6: Review and merge

Run the `swarm:converge` agent, then the merge review in `CLAUDE.md`. In the `DONE` message:
the web app version and commit the golden data came from, any number that differed, and
any place where the Kotlin had to differ from the web app and why.
