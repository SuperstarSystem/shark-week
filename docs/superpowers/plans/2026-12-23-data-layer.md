# Data layer: the database, the settings store and the real repositories

**Linear:** ALI-6741
**Planner:** planner-tidalwatch-1
**Epic:** ALI-6697
**Blocked by:** ALI-6731
**Model:** opus/high
**Files:**
- android/app/src/main/kotlin/dev/alinanova/tidalwatch/data/**
- android/app/src/main/kotlin/dev/alinanova/tidalwatch/di/**
- android/app/src/main/kotlin/dev/alinanova/tidalwatch/TidalWatchApp.kt
- android/app/src/main/AndroidManifest.xml
- android/app/src/test/**
- android/app/src/debug/**
- android/config/**
- android/app/schemas/**
- android/app/build.gradle.kts
- android/app/dependencies/**
- android/build.gradle.kts
- android/gradle/libs.versions.toml
- android/core/**
- android/CONSTRAINTS.md
- DESIGN.md

Spec: `docs/specs/2026-12-23-android-architecture-and-quality.md` sections 2 and 3; plan 6 of
its section 6. Rules: `DESIGN.md` section 4, `HANDOFF.md` sections 2, 3 and 10,
`android/CONSTRAINTS.md`. The contracts to implement are
`android/core/src/main/kotlin/dev/alinanova/tidalwatch/core/repo/`: read both interfaces and
both fakes before the first task.

## Goal

The two repository interfaces get their real implementations: logs in a Room database,
settings in a DataStore file. Both survive a restart, behave exactly as the fakes do
(proved by one set of contract cases run against both), and are handed out by
`AppContainer`. This plan also settles two open points in the contract itself: ALI-6739
and ALI-6740.

Not in this plan: any screen, the stored API key, the lock, encrypting the database (the
app lock plan decides that with the maintainer; this plan only leaves the door open),
backup files, reminders.

## Decisions

| Topic | Decision | Why |
|---|---|---|
| Logs | Room 3 (`androidx.room3`), one database file `tidalwatch.db`, schema version 1, schema exported to `android/app/schemas/` | `HANDOFF.md` section 3 says Room. Room 3 is its current stable line, and a new app has no reason to start on the old one. If experiment 1 shows it cannot work in this build, fall back to the newest Room 2.8 and say so |
| SQLite | The phone's own, through the driver in `androidx.sqlite:sqlite-framework`. Not the bundled SQLite | Nothing native is added to the app |
| Settings | One typed DataStore file, `settings.json`, holding all of `Settings` as JSON, the user's own symptoms and gear included | `SettingsRepository.update` must be one atomic step. Split between a DataStore and two database tables, it could not be. This replaces the `custom_symptom` and `gear` tables of `DESIGN.md` section 4: correct that section |
| Settings format | The same JSON that the backup's `settings` object uses, written and read by `:core` | One tolerant reader, already tested. Make `:core` offer `settingsToJson(settings): String` and `settingsFromJson(text): Settings` in `core.backup`, built on the code that is there |
| A damaged settings file | Falls back to `Settings()` and carries on. Never crashes the app at start | The user can set things again; a crash loop cannot be fixed by the user |
| Dates in the database | Text, `YYYY-MM-DD`, through one pair of type converters | `HANDOFF.md` section 10: never timestamps, never milliseconds |
| Flow in the database | Text, the `FlowLevel` key; null when not logged | Readable, and stable if the enum is reordered |
| Symptoms of a day (ALI-6739) | Kept in the order given. A repeat is dropped, the first one kept. Stored with a position. This and the empty-day rule apply wherever days come in: `saveDay`, `updateDay`, `replaceAll` and the fake's starting state | A day's chips should not reorder themselves. The fakes do the same after this plan, and the contract says so |
| Editing one day (ALI-6740) | New `suspend fun updateDay(date, change: (DayLog?) -> DayLog?)` on `LogRepository`: reads the day and keeps the result in one step, with no other change between. `change` may run more than once and must only compute. A null or empty result removes the day; a result whose date differs fails | Two quick taps must not lose one. Screens use this for toggles; `saveDay` stays for whole-day writes |
| Consistent reads | `history` emits whole snapshots: all four tables read in one transaction. It never emits a mix of old and new tables | A `History` with a symptom for a day that is not there would be a lie |
| detekt's `TooManyFunctions` | Set `ignoreOverridden: true` in `android/config/detekt/detekt.yml`, and give each table its own DAO | `LogRepository` has 11 members after this plan, so every implementation would trip the rule by doing its job. The planner allows this one change to the rule; write it into `android/CONSTRAINTS.md` |
| Code generation | KSP for Room | Room's current way. It is a build tool, not shipped |
| Encryption | None here. The database is built by one function that takes an optional `SQLiteDriver` (on Room 2.8: an open-helper factory), and the settings store by one function that takes an optional pair of byte transforms applied around the JSON | So the app lock plan can add encryption to both files, if the maintainer chooses that, without touching the repositories. The user's own symptom and gear names are in the settings file, so it needs the same door |
| Wiring | `AppContainer` in `di` builds the database, the store and both repositories once; `TidalWatchApp` (an `Application`) owns it | Spec section 2: no injection library |

## Names other plans rely on

| Name | Where | Shape |
|---|---|---|
| `LogRepository.updateDay` | `:core` | As in Decisions. `FakeLogRepository` gains it |
| `settingsToJson`, `settingsFromJson` | `core.backup` | `settingsFromJson` never throws: anything unreadable gives `Settings()` |
| `LogRepositoryContract`, `SettingsRepositoryContract` | `:core` test fixtures | Each a list of named cases, `suspend (repository) -> Unit`, each given a new, empty repository, using plain `check` and no test framework, so `:core` (JUnit Jupiter) and `:app` (JUnit 4) can both run them |
| `RoomLogRepository`, `DataStoreSettingsRepository` | `...tidalwatch.data` | The implementations. Nothing outside `data` and `di` names them |
| `AppContainer` | `...tidalwatch.di` | `val logs: LogRepository`, `val settings: SettingsRepository`. Later plans add to it |
| `TidalWatchApp` | `...tidalwatch` | `val container: AppContainer`, made in `onCreate` |

## Tables

| Table | Columns | Key |
|---|---|---|
| `shark_week` | `start` text, `end` text or null | `start` |
| `day_log` | `date` text, `flow` text or null, `note` text | `date` |
| `day_symptom` | `date` text, `position` integer, `symptom` text | `date` and `symptom`; `date` refers to `day_log` and is deleted with it |
| `not_a_start` | `date` text | `date` |

## Versions

Looked up on 23 Dec 2026; look each up again and use the newest stable.

| What | Version | Shipped? |
|---|---|---|
| Room 3 (`androidx.room3`: `room3-runtime`, `room3-compiler`, `room3-testing`, and its Gradle plugin if the documentation uses it for the schema folder) | 3.0.3 | runtime yes |
| `androidx.sqlite:sqlite-framework` | 2.7.1 | yes |
| Room 2.8, only as the fallback | 2.8.5 | |
| DataStore (`androidx.datastore:datastore`) | 1.3.0 | yes |
| KSP plugin (`com.google.devtools.ksp`) | 2.3.16 | no |

Room and DataStore are named in `HANDOFF.md` section 3, so they are already agreed, and so
are their own parts that `buildHealth` makes you declare (such as Room's common part,
`androidx.sqlite`, `datastore-core`) and what they bring in (DataStore brings Okio). List
all of them in the `DONE` message from the dependency list's diff. A library that is not
part of Room, SQLite or DataStore needs the maintainer's say-so first: stop and ask.

## Experiments to settle first (Task 2)

Write each finding into `android/CONSTRAINTS.md` under "Why these tools".

1. **Room 3 and KSP with this build.** Room 3.0.3 and KSP 2.3.16 with Kotlin 2.5.0 and the
   Android Gradle Plugin's built-in Kotlin, on the phone's SQLite driver: one entity, one
   DAO, a build, and experiment 2. If it does not work, look in the KSP and
   Room documentation for the supported pairing. Do not fall back to kapt without telling
   the planner.
2. **Room under Robolectric.** A file-backed database (not in-memory) opened, closed and
   opened again inside one test, on the setup the theme plan left (API 36).
3. **The tools and generated code.** Kover, detekt, Spotless and the architecture test must
   leave Room's generated code alone and still pass. Exclude generated code by its folder
   or, for Kover, by the narrowest class-name pattern that matches only Room's generated
   classes, never by weakening a rule for hand-written code.
5. **Migration tests on the JVM.** `MigrationTestHelper` must find the exported schema in a
   Robolectric unit test. Follow Room's documentation for where the schema folder has to be
   visible (assets of the debug build, with Android resources included in unit tests).
4. **Configuration cache** stays on with KSP and Room's schema export.

## Tests this plan must have

| Test | Proves |
|---|---|
| Contract cases, on the fakes (`:core`) | Every member of both interfaces, including `updateDay`, symptom order and repeats and empty-day removal through `saveDay`, `updateDay` and `replaceAll`, `changeSharkWeek`'s every branch, `replaceAll`, `deleteEverything`, and that after each change the flow reaches the expected state. A case waits for that state with a real-time limit; it never expects an exact list of emissions, because a database may merge or repeat them. Run the cases with `runBlocking` |
| Contract cases, on the real ones (`:app`, Robolectric) | The same list, unchanged, passes against `RoomLogRepository` and `DataStoreSettingsRepository` |
| Restart | Write, close everything, build new instances on the same files: all of it is back, symptom order included |
| Each table | Round trip of every column, null and not null; deleting a day deletes its symptoms; text with quotes, emoji and a line break in a note and a symptom |
| Dates | 29 February, 31 December to 1 January; the stored text is `YYYY-MM-DD` (read the raw column) |
| Snapshots | While `replaceAll` alternates quickly between two histories that differ in every table, every `history` emission equals one of the two, never a mix |
| Atomic edits | 50 concurrent `updateDay` calls on a multi-threaded dispatcher that each add a different symptom leave all 50; the same for `SettingsRepository.update` |
| Damaged settings | Garbage, an empty file and a truncated file each give `Settings()`, and the next `update` works |
| Migrations | The exported schema for version 1 exists and `MigrationTestHelper` opens it. A test pins version 1's identity hash, so changing an entity without raising the version fails instead of quietly rewriting `1.json`. `android/CONSTRAINTS.md` gains the rule: a schema change raises the version, adds a migration and a test for it, and never uses a destructive fallback |
| Wiring | `AppContainer` hands out the same instances each time; `TidalWatchApp` is the manifest's application |
| Architecture, permissions, dependency list | Still pass. The dependency list changes only by Room and DataStore and what they bring |

## Known traps

- **Never log data.** No query logging, no `toString` of a log in a message, no exception
  text that contains a note or a date from the user. The architecture rule on logging
  already bites; this is about exception messages and test names too.
- **No queries on the main thread.** Do not allow them, not in tests either.
- **A `Flow` per table, combined, breaks the snapshot rule.** Observe table changes and read
  all four tables in one transaction per change.
- **`replaceAll` and `deleteEverything`** are one transaction each. A crash half way must
  leave the old data, not half of each.
- **Foreign key.** A symptom row needs its day row. Since an empty day is removed, a day
  with only symptoms still has a `day_log` row.
- **DataStore: one instance per file per process.** Tests that build a second one on the
  same file must close the first (give the store its own scope and cancel it).
- **Phone backup is on.** The database and the settings file are in the app's private
  storage and go into the phone's backup, as `DESIGN.md` section 9 wants. Leave the backup
  rules files as they are.
- **Do not touch what ALI-6731 set up** for Robolectric and Roborazzi except to add to it.
- **`:core` still has no Android.** The contract cases and the JSON helpers are plain Kotlin.
- **The repository is public** and so is the exported schema. It holds table and column
  names only.

## Build rules

No emulator. Run Gradle through mise (`mise trust` first in a new worktree).
`mise run format` before each commit; `mise run deps` when the dependency list is meant to
change.

## Tasks

### Task 1: Refresh against base

`git fetch origin`, merge `origin/main` if it moved, `mise trust`, `mise install`,
`mise run check` must pass. Read the two interfaces, the two fakes and
`android/CONSTRAINTS.md`.

### Task 2: Experiments

The four above. Done when each has a written finding and `mise run check` passes with a
one-table database in place.

### Task 3: The contract, in `:core`

`updateDay`, the rule for symptom order and repeats written into the interface's
documentation, the fakes brought in line, `settingsToJson` and `settingsFromJson`, and the
two lists of contract cases run against the fakes. Done when `mise run check` passes.

### Task 4: The database and `RoomLogRepository`

Entities, converters, DAO, `AppDatabase` with its builder function, the repository, and its
tests from the table above. Done when the contract cases and the restart, snapshot and
atomic tests pass.

### Task 5: `DataStoreSettingsRepository`

The serializer, the store, the repository, and its tests. Done when the contract cases and
the restart, atomic and damaged-file tests pass.

### Task 6: Wiring

`AppContainer`, `TidalWatchApp`, the manifest entry, their test. `MainActivity` is not
changed. Done when `mise run check` and `mise run build` pass.

### Task 7: Docs, review and merge

- `DESIGN.md` section 4: the tables as built (the `position` column; no `custom_symptom` or
  `gear` table; the settings that go in a backup as one file) and one line on `updateDay`.
  Values bound to one phone (lock, backup folder, last backup date, the key) get their own
  store in the plans that add them: say so, so nobody adds them to this file.
- `android/CONSTRAINTS.md`: the migration rule and the experiment findings.
- Close ALI-6739 and ALI-6740 with a line saying where each was settled.
- Run the `swarm:converge` agent, then the merge review in `CLAUDE.md`, and a security
  review of the branch (what is stored, where, and what could reach a log or a backup).
- `DONE` message: versions, findings, what now ships (from the dependency list's diff), and
  anything the screens plans must know.
