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
| Coverage | `koverVerify` | A module is under its floor |
| Dependency list | `dependencyGuard` | The release classpath differs from `app/dependencies/releaseRuntimeClasspath.txt`, or that file is missing |
| Unused dependencies | `buildHealth` | Any advice from the Dependency Analysis plugin |

detekt's plain task skips the rules that need type information. `detektMain`, which runs them, is
not used: it wrongly reports unreachable code in `Prediction.kt`, and `:app` has no such task.
A `detekt-baseline.xml` has no effect.

### Lint exceptions

`GradleDependency`, `AndroidGradlePluginVersion` and `NewerVersionAvailable` are informational
in both modules. All three fire when a newer version is published, with no change in the code.

## Coverage floors

- `:core`: 90% of lines.
- `:app`: 70% of lines, on the debug variant, the one with unit tests. A rule on Kover's total
  would also count release classes that no test runs.
- Left out of `:app`: composables (screenshot tests are to prove screens), `MainActivity` (only
  Android can start it), and generated code (`BuildConfig`, `R`, `ComposableSingletons`).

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
