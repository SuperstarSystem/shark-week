# Android constraints

The quality bar for the Android build. `mise run check` runs all of it and must pass before a
merge. GitHub Actions runs it again.

## Never lower the bar

- Never lower a floor, add a baseline file, suppress a rule or mark a test ignored to get to
  green. If a gate is wrong, stop and ask the planner.
- A suppression that is truly needed (`@Suppress`, a Lint `tools:ignore`) carries a comment with
  the reason, sits on the smallest scope, and is listed in the `DONE` message.
- A new library in the shipped app, a new permission or a new network call needs the
  maintainer's say-so (`HANDOFF.md` section 9). It shows up as a change to the dependency list
  or to the permission allow-list.

## Gates

In the order they run:

| Gate | Runs | Fails when |
|---|---|---|
| Secrets | `gitleaks git` | Anything that looks like a secret in the committed history of `HEAD`, also on a line marked `gitleaks:allow` |
| Workflows | `actionlint` | A mistake in a file under `.github/workflows/` |
| Format | `spotlessCheck` | A `.kt` file under a module's `src/`, or a build or settings `.gradle.kts` file, is not formatted. `mise run format` fixes it |

The rest run in `./gradlew check`:

| Gate | Runs | Fails when |
|---|---|---|
| detekt, both modules | `detekt` | Any finding in any source set. Rules: detekt's defaults, the Compose rules and `config/detekt/detekt.yml`, without the rules that need type information |
| Android Lint, both modules | `lint`, and `lintRelease` in `:app` | Any warning or error, except the three below |
| Unit tests, both modules | `test` | A failing test, including the architecture rules and the permissions |
| Screenshots | `verifyRoborazziDebug` | A screenshot test draws a picture that differs from the committed one in any pixel, or there is no committed one |
| Coverage | `koverVerify` | A module is under its floor |
| Dependency list | `dependencyGuard` | The release classpath differs from `app/dependencies/releaseRuntimeClasspath.txt`, or that file is missing |
| Unused dependencies | `buildHealth` | Any advice from the Dependency Analysis plugin |

detekt's plain task skips the rules that need type information. `detektMain`, which runs them, is
not used: it wrongly reports unreachable code in `Prediction.kt`, and `:app` has no such task.
A `detekt-baseline.xml` has no effect.

detekt's `TooManyFunctions` does not count overrides (`ignoreOverridden`): an implementation of a
repository would trip it only by doing its job. The interface itself is still counted.

### Lint exceptions

`GradleDependency`, `AndroidGradlePluginVersion` and `NewerVersionAvailable` are informational
in both modules. All three fire when a newer version is published, with no change in the code.

## Coverage floors

- `:core`: 90% of lines.
- `:app`: 70% of lines, on the debug variant, the one with unit tests. A rule on Kover's total
  would also count release classes that no test runs.
- Left out of `:app`: composables (screenshot tests are to prove screens), `MainActivity` (only
  Android can start it), and generated code (`BuildConfig`, `R`, `ComposableSingletons`, Room's
  `*_Impl` classes in `data`).

## Screenshots

The pictures are under `app/src/test/screenshots/`. `mise run screenshots` records them again, only
for a change that means to alter one. A changed picture is committed with the change that caused it
and is looked at in the merge review.

- The comparison is exact, set in `ScreenshotSettings.kt` for every screenshot test: comparator
  distance 0, no pixel shift, 0 changed pixels allowed. The pictures are not resized.
- A failed comparison leaves the drawn picture and a side-by-side one in
  `app/build/outputs/roborazzi/`, which GitHub uploads with the reports.
- A plain `./gradlew test` takes and compares no pictures. `check` does.

## Contrast

`ContrastTest` asks for 4.5 to 1 for text and 3 to 1 for `outline`. Over the web app's own colours
exactly four pairs are under 4.5 to 1, all in Classic light:

| Pair | Ratio |
|---|---|
| `--muted` on `--soft` | 4.29 |
| `--accent` on `--bg` | 4.20 |
| `--accent` on `--soft` | 3.89 |
| `--accent` on `--warn` | 4.29 |

The test keeps them as known exceptions until the maintainer decides; it fails if one gets worse or
is no longer needed. The `--accent` on `--bg` pair also shows up in Classic dark, as a snackbar's
action (`inversePrimary` on `inverseSurface`). Every other pair in the dark sets, the generated
light sets and the flow shades passes.

## Architecture rules

`ArchitectureTest` in `:app` reads the production sources of both modules.

1. `:core` uses nothing from `android.*` or `androidx.*`.
2. `:core` reads no clock and does no I/O. The date and the data are passed in.
3. A `ui` package never uses `data`, `keys`, `tips`, `remind` or `backup`.
4. Only the `tips` package uses a network class. `android.net.http`, `android.webkit` and
   `DownloadManager` count as one.
5. Only the `remind` package uses notification classes.
6. Nothing writes to Logcat (`android.util.Log`, `print`, `println`, `System.out`, `System.err`,
   `printStackTrace`) except `SafeLog`, a wrapper that is not written yet.
7. No `Date` or `Calendar` anywhere, and no `Instant` in `:core`. Dates are `LocalDate`.

The rules match names in the source text, comments left out, so a name inside a string counts
too: reword the string. They cannot see everything, for example a `typealias`
(`typealias Day = LocalDate`, then `Day.now()`, even in one file) or `with(LocalDate) { now() }`.
A comment mark in a string inside a string template can hide the code after it, if the template
also has braces, a line break or a string two levels deep.
They read Kotlin only, so production code must be Kotlin, not Java.

## Database schema

A damaged database file is replaced by an empty one by Android itself (the framework driver's
default error handling), without a message. This is open for the maintainer to decide. A driver that
cannot read a file has it taken for damaged, so never open an encrypted file with the plain default
driver.

Schema version 1 may be on a phone once a build is handed out. From then on:

- A schema change raises the version of `AppDatabase`, adds a migration and adds a test of that
  migration with `MigrationTestHelper`, starting from the exported schema.
- Never use a destructive fallback (`fallbackToDestructiveMigration` and its kin): it deletes what
  the user logged.
- A released schema file in `app/schemas` is never edited. The build writes the current version's
  file again each time, so `SchemaTest` pins its identity hash: a changed entity fails there. Pin
  each new version's hash beside the old ones and do not replace them.

## Permissions

`ManifestTest` checks the merged manifests of the debug and the release build against one
allow-list. Each entry has a comment saying which plan added it and why. An entry that neither
manifest asks for fails too.

## Dependencies

- Declare every library the code uses directly, even one that another library already brings
  in. `buildHealth` asks for this.
- `mise run deps` rewrites the dependency list. Run it only for a change that means to alter it.
  Nothing else creates the file.

## Secrets

- A finding names its file and commit; the secret itself is redacted.
- gitleaks reads the history of `HEAD` only. Uncommitted changes and other branches are not
  scanned.
- The workflow runs only for Android changes, so a secret pushed in a web app file is not
  scanned until the next Android push.
- `android/.gitleaks.toml` does not exist yet. The check passes it to gitleaks once it does.
  It may allow one path, with a comment, never a whole rule. Do not add a `.gitleaksignore`.

## Why these tools

- Spotless 8.12.0 with ktfmt 0.64: one default style, so there is nothing to argue over.
- detekt 1.23.8 with Compose rules 0.4.23: runs on both modules of this Kotlin 2.5.0 build with no version pinning, and reports planted findings in each.
- Android Lint: comes with the Android Gradle Plugin; the `com.android.lint` plugin adds it to `:core`.
- Konsist 0.18.1: a test in `:app` reads the production sources of both modules of this Kotlin 2.5.0 build.
- Kover 0.9.11: `annotatedBy("androidx.compose.runtime.Composable")` leaves composables, and the lambdas inside them, out of the report, while a plain function in the same file is counted.
- dependency-guard 0.5.0: makes a change to what ships visible in review.
- Dependency Analysis 3.21.0: finds unused and undeclared libraries. It warns that it has not been tested with this Android Gradle Plugin version, and works.
- gitleaks 8.30.1: the repository is public.
- actionlint 1.7.12: catches workflow mistakes before a push.
- Compile SDK 37.1 with Compose BOM 2026.12.00: the Android Gradle Plugin takes it, and the debug build and Lint pass. targetSdk stays 37.
- Robolectric 4.18.1 runs the screenshot tests at API 36 (`robolectric.properties`). On JDK 17 it
  stops with "Android SDK 36 requires Java 21 (have Java 17)", so `:app`'s unit tests, and nothing
  else, run on a JDK 21 toolchain. `mise.toml` installs it under the name `jdk21` and passes its
  folder in `TIDALWATCH_JDK21`, which Gradle reads; Gradle never downloads a JDK. `JAVA_HOME` and
  Gradle itself stay on 17. A second version under `java` was not used: it turns `tools.java` into a
  list, and mise then cannot read the `[env]` block of a `mise.toml` in a parent folder, as for a
  git worktree inside the main checkout. Gradle also looks for JDKs on its own, so on a machine with
  another JDK 21 it may run the tests on that one.
- Roborazzi 1.83.0 with Android Gradle Plugin 9.5.3: record and verify both work with the
  configuration cache on, and a second run reuses it. `check` depends on `verifyRoborazziDebug`.
  A test result from Gradle's cache records nothing anew, so `mise run screenshots` reruns the tests.
- The same pixels: the device is pinned (Pixel 10 size, 420 dpi, US English) and Robolectric's
  native graphics mode is set on each screenshot test. The drawing code comes with Robolectric's
  Android jar and the fonts with its `nativeruntime-dist-compat` library, not from the machine. A
  picture recorded in one worktree matched exactly in a second, clean one on the same machine, with
  the build cache off. GitHub's runner has not been compared: another processor could round soft
  edges differently. If it does, loosen the comparator only as far as the measured difference.
- differ 0.3.0: the comparator that Roborazzi brings, declared to set it to an exact match.
- Gradle's 2 GB heap was enough; it is unchanged.
- Room 3.0.3 with KSP 2.3.16 builds with Kotlin 2.5.0 and the Android Gradle Plugin's built-in Kotlin,
  on the phone's own SQLite (`AndroidSQLiteDriver` from sqlite-framework 2.7.1). No kapt, no fallback.
- Room under Robolectric at API 36: a database file is written, closed and opened again in one test.
- Room's generated code is under `app/build`, so detekt, Spotless and the architecture rules, which
  read `src`, never see it. Kover counts it, so its `*_Impl` classes are left out by name; detekt's
  ClassNaming rule keeps underscores out of hand-written class names.
- The schemas in `app/schemas` are debug assets, which is where `MigrationTestHelper` finds them in a
  Robolectric test. The release APK does not have them. `mergeDebugAssets` is ordered after Room's
  `copyRoomSchemas`; without that, the first run with no schema file failed to find it.
- DataStore 1.3.0 (typed, not preferences) brings Okio, and takes `androidx.tracing` in the app from
  1.2.0 to 2.0.1. It writes only a value that differs from the one it read.
- The configuration cache stays on: it is stored, and reused by a second run, with KSP and the schema
  export.
