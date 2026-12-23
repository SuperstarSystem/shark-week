# Quality gates: formatting, static analysis, architecture tests, coverage and the bar

**Linear:** ALI-6712
**Planner:** planner-tidalwatch-1
**Epic:** ALI-6697
**Blocked by:** ALI-6705
**Model:** opus/high
**Files:**
- android/**
- mise.toml
- .github/workflows/android.yml
- CLAUDE.md
- docs/specs/2026-12-23-android-architecture-and-quality.md

Spec: `docs/specs/2026-12-23-android-architecture-and-quality.md`, sections 2 ("Rules of
dependency"), 4 and 5. This is plan 2 of its section 6. It runs after the skeleton
(ALI-6698) and the first core plan (ALI-6705), so the gates are set up over real code.

## Goal

`mise run check` becomes the whole quality bar: formatting, static analysis, architecture
rules, coverage floors, a guarded dependency list, a permission allow-list and a secret
scan. The bar is written down in `android/CONSTRAINTS.md`. After this plan, a change that
breaks a rule of the spec fails on the worker's machine and again on GitHub.

Every tool here runs at build or test time only. Nothing in this plan may add to the
release app's runtime classpath; Task 6 proves it.

Not in this plan: the wording guard (plan 9), Robolectric and Roborazzi (the plans that
first need them), any product code.

## Decisions

| Topic | Decision | Why |
|---|---|---|
| Where the build logic lives | In the three existing `build.gradle.kts` files and `android/config/`. No `build-logic` module, no convention plugins | Two modules do not earn one. This replaces "`android/build-logic/**`" in the spec's plan table; correct that row |
| Formatter | Spotless with ktfmt, ktfmt's default (Meta) style, for `*.kt` and `*.gradle.kts` | No style options to argue over |
| Android Lint on `:core` | Apply the `com.android.lint` plugin to `:core`, with the same settings as `:app` | The skeleton left `:core` unanalysed. The plugin only runs Lint; it adds no Android dependency. `:core` still has no `android.*` or `androidx.*` import |
| Architecture tests | Konsist, in `:app`'s unit tests (`...tidalwatch.arch`), scanning both modules | `:app` is the only place that sees everything |
| Coverage | Kover. Floors: 90% of lines in `:core`; 70% of lines in `:app`, not counting composable functions, `MainActivity` and generated code | Spec section 7, approved |
| Dependency list | dependency-guard on `:app`'s `releaseRuntimeClasspath`; the list is committed | A new library in the shipped app shows up in review as a diff |
| Unused dependencies | The Dependency Analysis plugin; `buildHealth` fails on any advice | |
| Secrets | gitleaks over the working tree in `mise run check`, and over the whole history in the workflow | The repository is public |
| Compose | Move to the newest stable Compose BOM and compile against platform 37.1 | The skeleton had to hold the BOM at 2026.09.00 because only 37.0 was installed. 37.1 is installed now |

## Versions

Looked up on 23 Dec 2026. Look each up again, use the newest stable, never a preview, and
list differences in the `DONE` message.

| What | Version | Coordinates |
|---|---|---|
| Spotless | 8.12.0 | plugin `com.diffplug.spotless` |
| ktfmt | 0.64 | `com.facebook:ktfmt` (named in the Spotless block) |
| detekt | 1.23.8 | plugin `io.gitlab.arturbosch.detekt` |
| Compose rules for detekt | 0.4.23 | `io.nlopez.compose.rules:detekt`. Not "the newest": take the release that the project's compatibility table pairs with the detekt version in use. 0.5.0 and later are for detekt 2.0 |
| Konsist | 0.18.1 | `com.lemonappdev:konsist` |
| Kover | 0.9.11 | plugin `org.jetbrains.kotlinx.kover` |
| dependency-guard | 0.5.0 | plugin `com.dropbox.dependency-guard` |
| Dependency Analysis | 3.21.0 | plugin `com.autonomousapps.dependency-analysis` |
| gitleaks | 8.30.1 | mise tool |
| Compose BOM | 2026.12.00 | |

## Experiments to settle first (Task 2)

Do each in the worktree, keep the result, and write one line per finding into
`android/CONSTRAINTS.md` under "Why these tools".

1. **detekt and Kotlin 2.5.0.** detekt 1.23.8 was built with Kotlin 2.0.21, so expect
   trouble. Apply it and run it on both modules. If it fails because of the Kotlin version:
   first try what detekt's documentation gives for running on a newer Kotlin (pinning the
   Kotlin version of detekt's own configuration); then look for a stable detekt release
   that supports 2.5.0. If neither works, leave detekt and the Compose rules out, say so in `CONSTRAINTS.md` and the
   `DONE` message, and file a `Follow-up` to add it when a stable release exists. Do not
   use an alpha or a release candidate.
2. **Compile SDK 37.1.** Set the compile SDK to 37 with minor level 1 and the BOM to the
   newest stable. If the Android Gradle Plugin refuses 37.1, or Lint or the build fails for
   that reason, go back to 37.0 and BOM 2026.09.00 and say so. `targetSdk` stays 37.
3. **Kover and Compose.** Find the Kover filter that leaves composable functions out
   (by the `androidx.compose.runtime.Composable` annotation) and confirm on a scratch
   composable that it works.
4. **Konsist and Kotlin 2.5.0.** One trivial Konsist test must run on both modules' sources.
   If Konsist cannot parse them, stop and tell the planner: the architecture rules are not
   optional, and the fallback needs a decision.

## The gates

| Gate | Gradle or command | Fails when |
|---|---|---|
| Format | `spotlessCheck` | Any `.kt` or `.gradle.kts` file under `android/` is not formatted |
| detekt | `detekt` on both modules | Any finding. Config in `android/config/detekt/detekt.yml`, built on the default rules; no baseline file |
| Android Lint | `lint` on both modules | Any warning or error, except the two informational checks the skeleton names |
| Architecture | `ArchitectureTest` in `:app` | See "Architecture rules" |
| Coverage | `koverVerify` | A module is under its floor |
| Dependency list | `dependencyGuard` | The release classpath differs from `android/app/dependencies/releaseRuntimeClasspath.txt` |
| Unused dependencies | `buildHealth`, with every kind of advice set to fail (the default only warns) and wired into `check` | Any advice |
| Permissions | `ManifestTest` | The merged manifest of the debug or the release build asks for a permission that is not in the allow-list. There is no release unit test task, so `testDebugUnitTest` is handed both merged manifests, as two properties |
| Secrets | `gitleaks git` from the repository root | Any finding in committed content. It scans the git history, so ignored files, build output and other worktrees are never read. Always pass `--config android/.gitleaks.toml` once that file exists; it is not picked up by itself |
| Workflows | `actionlint` | As now |

All of these hang off `./gradlew check` or run in `mise run check` after it, so one command
runs everything. Order them so the fast ones fail first.

### Architecture rules

The rules cover production sources only (`src/main`), not tests. Each rule checks imports
and also the file text for the same names written out in full, so
`android.util.Log.d(...)` without an import is caught too. Declare both modules'
`src/main` folders as inputs of `:app`'s unit test task, or the build cache can skip the
test after a source-only change.

One test per rule, each named after the rule. Each must be proved to bite: Task 4 breaks
the rule on purpose in a scratch file, sees the test fail, and removes the file.

1. Nothing under `...tidalwatch.core` imports `android.` or `androidx.`.
2. Nothing in `:core` reads the clock or does I/O: no `LocalDate.now`, `Instant.now`,
   `Clock.system*`, `System.currentTimeMillis`, `System.nanoTime`, and no import from
   `java.io`, `java.nio.file` or `java.net`.
3. No file under `...tidalwatch.ui` imports from `...tidalwatch.data`, `.keys`, `.tips`,
   `.remind` or `.backup`.
4. Only files under `...tidalwatch.tips` import a network class: `java.net`, `javax.net`,
   `okhttp3`, `com.anthropic`, `io.ktor`.
5. Only files under `...tidalwatch.remind` import `android.app.Notification`,
   `android.app.NotificationManager`, `android.app.NotificationChannel` or
   `androidx.core.app.NotificationCompat` and `NotificationManagerCompat`.
6. No file imports `android.util.Log`, except one wrapper,
   `dev.alinanova.tidalwatch.SafeLog`, which this plan does not create. The rule allows that
   one file name for the plan that needs it.
7. No file in either module uses `java.util.Date`, `java.util.Calendar` or
   `java.sql.Date`, and nothing in `:core` uses `java.time.Instant`.

Most of these packages do not exist yet. The rules must pass on an empty package and bite
as soon as code arrives.

### Permission allow-list

`ManifestTest` checks the debug and the release merged manifests against one list in the
test, where every entry has a comment saying which plan added it and why. It starts with
the one entry the skeleton found: the app's own `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`
(with and without the `.debug` suffix). Later plans add their own lines.

## `android/CONSTRAINTS.md`

Short, in plain words:

- The gates table, and that `mise run check` must pass before a merge.
- The floors, what is left out of coverage and why.
- The seven architecture rules, in words.
- Never lower a floor, add a baseline file, suppress a rule or mark a test ignored to get to
  green. If a gate is wrong, stop and ask the planner.
- A suppression that is truly needed (`@Suppress`, a Lint `tools:ignore`) carries a comment
  with the reason, sits on the smallest scope, and is listed in the `DONE` message.
- A new library in the shipped app, a new permission or a new network call needs the
  maintainer's say-so (`HANDOFF.md` section 9), and shows up as a change to the dependency
  list or the allow-list.
- "Why these tools": one line each, with the experiment findings.

## mise tasks

| Task | Does |
|---|---|
| `mise run check` | Everything in the gates table |
| `mise run format` | `spotlessApply` |
| `mise run deps` | Rewrites the dependency list (`dependencyGuardBaseline`). Only for a change that means to alter it |

Add `gitleaks` to `[tools]`. In the workflow, check out the full history for the gitleaks
step and scan it there; keep every action pinned by commit hash.

## Known traps

- **Formatting touches existing files.** Run `mise run format` once over everything that is
  on the base branch, as its own commit with nothing else in it.
- **Other workers.** Plans that merge after this one get these gates when they refresh
  against the base branch. That is intended. Do not weaken a gate because existing code
  from another plan fails it: fix the code if it is small and obviously right, otherwise
  stop and tell the planner.
- **Coverage on almost no code.** After the exclusions `:app` has nearly nothing to measure.
  Check that `koverVerify` passes in that state and fails when an untested class with
  logic is added (then remove it).
- **dependency-guard and the BOM.** Do the BOM move (experiment 2) before writing the first
  list, so the list is not rewritten twice.
- **The Dependency Analysis plugin.** Read its documentation for how to apply it with the
  current Gradle (root project, each module, or its settings plugin). Expect advice at once:
  `core-ktx` is probably unused, and `MainActivity` uses libraries it only gets transitively.
  Follow advice that is right, including removing `core-ktx`. If advice about the platform
  launcher or the BOM is wrong, configure that one exclusion with a comment.
- **Configuration cache.** It is on. If a plugin breaks it, find the setting that keeps it
  on; do not switch it off for the whole build without telling the planner.
- **Gradle memory** is 2 GB in `gradle.properties`. If the new tasks need more, say so.
- **gitleaks and test data.** If it flags a made-up value in a test, allow that one path in
  `android/.gitleaks.toml` with a comment. Never allow a rule globally.
- **The workflow only runs for Android changes**, so a secret pushed in a web app file is
  not scanned until the next Android push. Say so in `CONSTRAINTS.md`.
- **The repository is public.** Do not touch the web app files or anything outside the
  Files list.

## Build rules

No build slots and no emulator. Run Gradle through mise (`mise trust` first in a new worktree).

## Tasks

### Task 1: Refresh against base

`git fetch origin`, merge `origin/main` if it moved, `mise trust`, `mise install`,
`mise run check` must pass before any change. Read the spec sections named at the top.

### Task 2: Experiments

The four under "Experiments to settle first". Done when each has a written finding.

### Task 3: Formatting and static analysis

Spotless with ktfmt, detekt (unless experiment 1 ruled it out), the Lint plugin on `:core`,
the formatting commit, `mise run format`. Done when `./gradlew spotlessCheck detekt lint`
passes, and an unformatted line and a detekt finding each make it fail.

### Task 4: Architecture rules

`ArchitectureTest` with the seven rules. Done when all pass, and each has been seen to fail
on a scratch file that breaks it.

### Task 5: Coverage

Kover on both modules with the floors and exclusions, wired into `check`. Done when
`koverVerify` passes, and fails when a floor is raised to 100 for a moment or an untested
class is added.

### Task 6: Dependencies, permissions and secrets

dependency-guard with its first list, the Dependency Analysis plugin, the permission
allow-list over both build types, gitleaks in `mise run check` and the workflow. Done when:
adding a library to `:app` makes `dependencyGuard` fail, and leaving it unused makes
`buildHealth` fail; adding `INTERNET` to the main manifest, and then to a release-only
manifest, each makes `ManifestTest` fail; a committed fake key makes gitleaks fail (on a
scratch commit that is then dropped, never merged); and the
dependency list contains none of this plan's tools.

### Task 7: The written bar, docs, review and merge

- `android/CONSTRAINTS.md`.
- `CLAUDE.md`, "Tools and checks": name `mise run format` and `mise run deps`, and point at
  `android/CONSTRAINTS.md` as the bar that is never lowered. Update the platform line if the
  compile SDK moved.
- The spec: section 4, only where an experiment changed a tool or a version.
- Run the `swarm:converge` agent, then the merge review in `CLAUDE.md`.
- `DONE` message: the versions pinned, each experiment's finding, every suppression, and
  how long `mise run check` now takes from a warm cache.
