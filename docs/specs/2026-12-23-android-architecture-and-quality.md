# Tidal Watch for Android: architecture and quality bar

Status: approved by the maintainer on 23 Dec 2026, including the four decisions in section 7. It adds to `DESIGN.md` and
`HANDOFF.md`; it does not change any product decision. Where they disagree, they win.

Versions named here were looked up on 23 Dec 2026 (Google's Maven repository and Maven
Central). The skeleton plan looks them up again and pins them in
`android/gradle/libs.versions.toml`.

## 1. Goals

- A small app whose logic can be read, tested and changed without a phone.
- Every product rule that can be checked by a machine is checked by one, on every change.
- Workers can build different parts at the same time without touching the same files.

## 2. Structure

Two Gradle modules, as decided in `HANDOFF.md` section 6. No more: the app is small, and
the layers inside `:app` are kept apart by packages and by architecture tests.

| Module | Kind | Holds |
|---|---|---|
| `:core` | Kotlin on the JVM, no Android | Data shapes, prediction, patterns, tide level, heads-up and check-in decisions, tips summary and instructions, built-in lists and messages, backup format, repository interfaces |
| `:app` | Android application | Screens, theme, Room, DataStore, WorkManager, notifications, key storage, lock, backup files, the tips request |

Debug builds use the app ID `dev.alinanova.tidalwatch.debug`, so a debug build can sit beside
the real app on a phone and can never replace it or touch its data. The release ID stays
`dev.alinanova.tidalwatch`, for ever.

### Packages

`:core` (`dev.alinanova.tidalwatch.core`):

| Package | Holds |
|---|---|
| `model` | `SharkWeek`, `DayLog`, `FlowLevel`, `Settings` and the other plain data shapes |
| `lists` | The built-in symptoms, gear, shark facts and the heads-up and check-in messages |
| `predict` | Prediction, symptom patterns, "did shark week start?" |
| `tide` | Tide level |
| `remind` | "Should we notify today?" for heads-ups and check-ins |
| `tips` | The summary text and the instructions |
| `backup` | Reading version 1 and 2, writing version 2 |
| `repo` | `LogRepository`, `SettingsRepository` and the other interfaces `:app` implements. Plans 11, 12 and 13 add the ones for the stored key, the lock and backups |

`:app` (`dev.alinanova.tidalwatch`):

| Package | Holds | May use |
|---|---|---|
| `ui.home`, `ui.log`, `ui.history`, `ui.settings`, `ui.lock` | One screen each: composables, a view model, a state class | `:core`, `ui.common`, `ui.theme` |
| `ui.common`, `ui.theme` | Shared parts, the seven themes, the tide background | `:core` |
| `data` | Room, DataStore, the repository implementations | `:core` |
| `keys` | Keystore-backed storage for the API key, PIN hash | `:core` |
| `remind` | The daily worker, channels, notifications | `:core` interfaces |
| `tips` | The one network call | `:core` interfaces, `keys` |
| `backup` | Folder access, automatic backup, Android backup rules | `:core` interfaces |
| `di` | `AppContainer`: builds everything once and hands it out | everything |

### Rules of dependency

1. `:core` imports nothing from `android.*` or `androidx.*`, reads no clock and does no I/O.
2. A `ui` package never imports `data`, `keys`, `tips`, `remind` or `backup`. It sees
   only the interfaces in `:core`.
3. Only `tips` may use a network class. Only `remind` may post a notification.
4. Nothing calls `android.util.Log` with user data. The simplest rule that holds: no `Log`
   calls outside one small wrapper that takes fixed strings only.
5. Dates are `LocalDate`. No `Date` or `Calendar` anywhere, and no `Instant` or milliseconds
   in `:core`.

These five are written as tests (section 4), so breaking one fails the build.

### How a screen is built

- One state class per screen, immutable. The view model exposes it as a `StateFlow` and
  takes events as function calls.
- The screen composable takes the state and event functions as parameters and holds no
  logic. This is what lets screenshot tests draw every state without a database.
- View models take `:core` interfaces, a `Clock` and a coroutine dispatcher in their
  constructor. Tests pass fakes, a fixed date and a test dispatcher.
- No dependency-injection library. `AppContainer` builds the objects by hand. The app has
  about a dozen of them, and a library would be one more dependency to justify.

Left to the screens plan, to settle against the current documentation: Navigation Compose
(2.10.2) or Navigation 3 (1.2.2) for the four tabs and the back-gesture preview.

## 3. Tests

| Layer | What is proved | How |
|---|---|---|
| `:core` logic | Same answers as the web app; every rule in `DESIGN.md` section 5 | Golden files from the web app's own code, plus unit tests (JUnit) |
| Backup format | Version 1 files load; version 2 round-trips; a key in an old file is ignored | Unit tests with sample files |
| View models | Each event leads to the right state | Unit tests with fakes and Turbine (1.2.1) |
| Database, settings | Each table, a restart, each migration | Robolectric (4.18.1) and Room's migration tests |
| Screens | Empty, typical and busy data; each theme; dark; large font | Roborazzi (1.82.0) screenshots, compared against committed pictures |
| Reminders | "Should we notify today?" | Unit tests in `:core`; the worker with WorkManager's test tools |
| Tips | Request shape, each error, a refusal; the key never in logs or backups | A local fake server |
| By hand | `HANDOFF.md` section 9's list | On the emulators, then the Pixel 6 |

Tests never call the real Claude API and never need a network.

## 4. Quality gates

Every gate runs in one command, `mise run check`, and again in GitHub Actions. All of these
tools run at build time only. None of them ships inside the app.

| Gate | Tool | What it catches |
|---|---|---|
| Formatting | Spotless (8.12.0) with ktfmt (0.64) | Style arguments; noisy diffs |
| Code smells | detekt (1.23.8), with the Compose rules set (0.4.23, the release that pairs with it) | Long or tangled functions, unsafe calls, Compose mistakes |
| Android mistakes | Android Lint (part of the Android Gradle Plugin), warnings as errors | Wrong API use, accessibility gaps, mistakes in the backup rules |
| Architecture | Konsist (0.18.1) tests | The five rules of dependency in section 2 |
| Coverage | Kover (0.9.11) with a floor | Untested logic. Floor: 90% of lines in `:core`, 70% in `:app` outside composables |
| Dependencies | dependency-guard (0.5.0) | A new or changed library in the release app shows up as a diff to a committed list |
| Unused dependencies | Dependency Analysis plugin (3.21.0) | Libraries declared and not used |
| Permissions | A test over the merged manifest | Any permission outside the list in `HANDOFF.md` section 9 |
| Wording | The wording guard test | Any never-show word in resources, manifest labels, `core`'s built-in texts, strings in the code or a drawn screen; tips instructions that do not name exactly the agreed words |
| Screens | Roborazzi verify | A screen that changed without its picture being updated |
| Secrets | gitleaks (8.30.1) | A key or password in a commit |
| Workflows | actionlint (1.7.12) | Mistakes in GitHub Actions files |

Plan 2 settled by experiment that detekt 1.23.8 works on this Kotlin 2.5.0 build. Still to
check with a small experiment before relying on it: that Robolectric 4.18.1 runs against
API 36 (plan 6, its first user).

Android Lint's `GradleDependency`, `AndroidGradlePluginVersion` and `NewerVersionAvailable`
checks are informational, not errors, in both modules: they fire when a newer version is
published, with no change in the code.

The bar is written down in `android/CONSTRAINTS.md` by plan 2: the gates, the
floors, and the rule that a worker never lowers one to get to green.

## 5. Reviews

| When | Who | Against what |
|---|---|---|
| Before a plan is filed | An Opus subagent | `DESIGN.md`, `HANDOFF.md`, the web app, other open plans |
| When a plan's tasks are done | The `swarm:converge` agent | The plan, the spec, the issue |
| Before a merge | An Opus subagent over the branch | Correctness, tests, the product rules, `HANDOFF.md` sections 5, 9 and 10 |
| Plans touching keys, lock, backup or the network call | A security review as well | Key handling, what leaves the phone, what reaches logs and backups |
| Screens | An Opus subagent over the screenshots | Wording, the never-show list, layout, large font, contrast |
| Before a release | The maintainer | The by-hand list, on a real phone |

Merges stay local and swarmd pushes `main`. GitHub Actions runs the same checks on every
push to `main` that touches `android/**`, as a second opinion from a clean machine.

## 6. Plans

One epic, "Tidal Watch for Android, version 1". Each row is one plan for one worker.

| # | Plan | Blocked by | Files |
|---|---|---|---|
| 1 | Skeleton: both modules, version catalog, Gradle wrapper, `mise run check`, GitHub workflow | none | `android/**` (all new), `.github/workflows/**`, `mise.toml` |
| 2 | Quality gates and `CONSTRAINTS.md` (section 4) | 1, 3 | The build files, `android/config/**`, `android/CONSTRAINTS.md`, `mise.toml`, the workflow; formatting touches every Kotlin file |
| 3 | Core: model, prediction, golden data | 1 | `android/core/**/model/**`, `predict/**`, `android/tools/**` |
| 4 | Core: tide, reminders logic, tips text, backup format, repository interfaces | 3 | the other `android/core/**` packages |
| 5 | Theme | 1 | `android/app/**/ui/theme/**` |
| 6 | Data layer | 4 | `android/app/**/data/**` |
| 7 | Screens: Home and Log | 4, 5 | `ui/home/**`, `ui/log/**`, `ui/common/**` |
| 8 | Screens: History and Settings | 7 | `ui/history/**`, `ui/settings/**` |
| 9 | Wording guard | 7 | `android/app/src/test/**/wording/**` |
| 10 | Reminders | 6 | `android/app/**/remind/**` |
| 11 | Tips and key storage | 6 | `tips/**`, `keys/**` |
| 12 | App lock | 6, 11 | `ui/lock/**`, `keys/**` |
| 13 | Backups | 6 | `android/app/**/backup/**` |
| 14 | Release | all | release settings, signing workflow |

Plans 3 and 5 can run together once 1 has merged; plan 2 follows 3, so the gates are set up
over real code. Plans 10, 11 and 13 can run together after 6.

## 7. Decisions for the maintainer

1. The tool list in section 4. Each is a build-time dependency.
2. No dependency-injection library (section 2).
3. Coverage floors: 90% for `:core`, 70% for `:app` outside composables.
4. Local merges with checks before the merge and again on GitHub after the push. The
   alternative is a pull request per plan, where GitHub's checks must pass first: safer for
   the live site, slower, and it needs more set up on GitHub.
