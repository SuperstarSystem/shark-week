# Android constraints

The quality bar for the Android build. `mise run check` runs all of it and must pass before a
merge. GitHub Actions runs it again, on pushes to `main` and on pull requests; the release run does
not.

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
| Release pull request | `bash tools/release/release-pr-test.sh` | `release-pr` creates anything on a refusal, or on success does not create exactly one branch and one pull request (checked with a fake `gh` and a local bare repository) |
| Format | `spotlessCheck` | A `.kt` file under a module's `src/`, or a build or settings `.gradle.kts` file, is not formatted. `mise run format` fixes it |

The rest run in `./gradlew check`:

| Gate | Runs | Fails when |
|---|---|---|
| detekt, both modules | `detekt` | Any finding in any source set. Rules: detekt's defaults, the Compose rules and `config/detekt/detekt.yml`, without the rules that need type information |
| Android Lint, both modules | `lint`, and `lintRelease` and `lintPreview` in `:app` | Any warning or error, except the three below |
| Unit tests, both modules | `test` | A failing test, including the architecture rules, the permissions and the wording guard |
| Screenshots | `verifyRoborazziDebug` | A screenshot test draws a picture that differs from the committed one in any pixel, or there is no committed one |
| Coverage | `koverVerify` | A module is under its floor |
| Dependency list | `dependencyGuard` | The release classpath differs from `app/dependencies/releaseRuntimeClasspath.txt`, or that file is missing |
| Checksums of the libraries | every Gradle build | Gradle downloads or reads a library, plugin or tool whose SHA-256 is not in `gradle/verification-metadata.xml`, or differs from it |
| Preview's libraries | `previewShipsTheSame` | The preview's runtime classpath does not resolve to the same artifacts as the release one |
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

`ContrastTest` asks for 4.5 to 1 for text and 3 to 1 for `outline`, and it has no exceptions: every
pair of every set passes, Classic light included. Classic light's `--muted` and `--accent` are a
little darker than the web app's (`#5b6f7f` to `#586b7b`, `#1f7f86` to `#1c747b`) to get there; the
tightest pair is `--accent` on `--soft`, 4.51. The same accent is Classic dark's snackbar action
(`inversePrimary` on `inverseSurface`).

## Architecture rules

`ArchitectureTest` in `:app` reads the production sources of both modules.

1. `:core` uses nothing from `android.*` or `androidx.*`.
2. `:core` reads no clock and does no I/O. The date and the data are passed in.
3. A `ui` package never uses `data`, `keys`, `tips`, `remind`, `backup` or `lock`.
4. Only the `tips` package uses a network class. `android.net.http`, `android.webkit` and
   `DownloadManager` count as one.
5. Only the `remind` package uses notification classes.
6. Nothing writes to Logcat (`android.util.Log`, `print`, `println`, `System.out`, `System.err`,
   `printStackTrace`) except `SafeLog`, a wrapper that is not written yet. This covers the app's own
   code. Libraries write lines of their own. The release and preview builds drop every call to
   `android.util.Log` (`src/main/keepRules/system-log.keep`); what is left is `java.util.logging`,
   `System.out` and `System.err` in libraries. For WorkManager see "The reminder job".
7. No `Date` or `Calendar` anywhere, and no `Instant` in `:core`. Dates are `LocalDate`.
8. Only the `keys` package uses the Keystore (`android.security.keystore`,
   `java.security.KeyStore`).
9. Only the `backup` package uses `ContentResolver` (the `contentResolver` of a context too) and
   `DocumentsContract`.

The rules match names in the source text, comments left out, so a name inside a string counts
too: reword the string. They cannot see everything, for example a `typealias`
(`typealias Day = LocalDate`, then `Day.now()`, even in one file) or `with(LocalDate) { now() }`.
A comment mark in a string inside a string template can hide the code after it, if the template
also has braces, a line break or a string two levels deep.
They read Kotlin only, so production code must be Kotlin, not Java.

## Wording guard

No never-show word (`HANDOFF.md` section 2) may reach anything the app can show. The list is
`NEVER_SHOW`, in `:core`'s test fixtures: one for each language the app has words in. In the English
one only whole words count; another language's says whether its words also count inside a longer one.
Which words and topics the list holds is `DESIGN.md`'s "Wording guard".
A resource folder of a language (`values-de`) is read with that language's list and with the English
one, and fails with no list of its own. The guard reads:

- every text file under `res`, `resources` and `assets`, and the labels and descriptions in the
  manifests, of every source set that is not a test;
- every string literal in the Kotlin of those source sets, except the `TIPS_SYSTEM` declaration,
  which names words in order to forbid them. It must say "shark week" and hold exactly the words in
  `NEVER_SHOW_IN_TIPS_SYSTEM`;
- `:core`'s built-in lists, the keys of its enums, and what `buildSummary` writes;
- every node of every screen that a screenshot test draws.

There is no allow-list and no per-string escape. A failure names the word and the place.

A new text is covered like this:

- A resource string or a literal in the code is found by walking the folders.
- A new public `List<String>` at the top level of `:core` must be named in
  `CORE_TEXT_LISTS`, or a test fails. So does a public top-level property with no written type.
- A new screenshot test takes its pictures with `captureGuarded`. A test fails if anything else
  names Roborazzi.
- A folder added to `guardedTextRoots`, or a third module, must also be declared as an input of the
  test task, or a change there may not run the guard again.

`CaptureCallsTest` also reads the test sources of `:core`, which are not `:app`'s own: the build
file declares them (`coreTestSources`) as inputs of `:app`'s test tasks, so a change there alone
reruns it.

What it cannot see in texts and code:

- Text put together at run time from variables, calls, characters or templates. A template counts
  as a space.
- Text changed at run time: `replace`, `format`, `trimMargin`, `joinToString`, a change of case.
- Literals joined by anything but a bare `+`.
- Strings from the build files (`buildConfigField`, `resValue`) or from libraries.
- The `TIPS_SYSTEM` declaration, which is skipped.

A string that the reader of literals cannot follow fails the scan, with its file and line. A set,
map or array of texts in `:core`, or a list inside an object, is read only as literals in the code.

What it cannot see on screens:

- Text painted straight onto a canvas, or inside an image.
- List items that are never composed.
- A screen that no screenshot test draws.

`captureGuarded` takes the picture first and reads the screen after it, because reading first
changed one picture. A listed word fails the test all the same, also in a plain `./gradlew test`,
which takes no picture.

## Languages

`android/TRANSLATING.md` says how to add one. These hold for every language, English among them:

| Rule | Held by |
|---|---|
| The English words are those of the web app | `LabelsTest`, `FactsAndMessagesTest`, against `lists.json` |
| Every built-in key has a label, and a tap stores the key in any language | `LabelsTest`, `KeysAcrossLanguagesTest`, `OtherLanguageScreensTest` |
| No missing text, no missing plural form, no array of another length | Lint (`MissingTranslation`, `MissingQuantity`, `InconsistentArrays`), `ArrayLengthsTest` |
| A translation keeps the placeholders of the English in every string and plural form (a form may leave the number out), and every format parses | `PlaceholdersTest`; Lint compares strings only |
| Every folder of words names its language | `WordsLanguageTest` |
| Every text has a comment for translators | `TranslatorNotesTest` |
| Every language has a never-show list | the wording guard |
| No text on a pictured screen is written in the code or shown as a raw key | `AccentedTextTest`: in the accented made-up language, every text is accented |
| Nothing is cut short with longer words, the largest font and a 360dp screen | `LongWordsTest` |
| The screens mirror and the pictures in them do not | `RightToLeftTest`, the `rtl-` pictures |
| The layout goes in the direction of the words, not of the phone | `WordsDirectionTest`, `DirectionActivityTest` |
| The release and preview builds have no made-up language | `ManifestTest` |

- The second language of the tests is `app/src/test/resources/other-language/strings.xml`, made-up
  words that stand in for Polish. It is no source set's resource folder, so it cannot ship.
  `OtherLanguage.kt` compiles it with the SDK's `aapt2` and adds it to the running test app, partly
  through a hidden method, because Robolectric ignores Android's own way.
- Android's build does not accent string arrays, so the shark facts and the reminder messages stay
  English in the made-up languages, and `AccentedTextTest` leaves them out.
- Lint does not compare the places (`%1$d`) inside plurals with the English, nor see a broken one.

## Database schema

The app opens the database with a driver of its own (`SetAsideDriver`): a file that SQLite calls
corrupt or not a database is moved into the no-backup folder, never deleted (`DESIGN.md` section 4).
Do not go back to `AndroidSQLiteDriver`, which has Android delete such a file. A driver that cannot
read a file has it taken for damaged, so never open an encrypted file with the driver as it is: ours
would set the whole file aside and start an empty one.

Schema version 1 may be on a phone once a build is handed out. From then on:

- A schema change raises the version of `AppDatabase`, adds a migration and adds a test of that
  migration with `MigrationTestHelper`, starting from the exported schema.
- Never use a destructive fallback (`fallbackToDestructiveMigration` and its kin): it deletes what
  the user logged.
- A released schema file in `app/schemas` is never edited. The build writes the current version's
  file again each time, so `SchemaTest` pins its identity hash: a changed entity fails there. Pin
  each new version's hash beside the old ones and do not replace them.

## Permissions

`ManifestTest` checks the merged manifests of the debug, release and preview builds against one
allow-list. Each entry has a comment saying which plan added it and why. An entry that no
manifest asks for fails too.

It also holds that the release and preview builds are neither debuggable nor profileable by the
shell, that each build has its own application ID, and that only the preview has another name.

`INTERNET` is there for the tips request and the list of models alone. `usesCleartextTraffic` is off, and the client refuses
any address but `https://api.anthropic.com`.

`USE_BIOMETRIC` is there for the app lock's fingerprint or face, through Android's own prompt. It is a
normal permission: the user is never asked for it.

WorkManager's own manifest asks for four permissions. `RECEIVE_BOOT_COMPLETED` stays: WorkManager does
not have Android keep its jobs over a restart of the phone, but schedules them again when told of one.
The other three are removed in the app's manifest, because the one job here does not use them:

| Removed | What WorkManager 2.12.0 uses it for |
|---|---|
| `ACCESS_NETWORK_STATE` | Jobs that wait for a network, and Android before 9 |
| `FOREGROUND_SERVICE` | Work shown as a running service (`setForeground`) |
| `WAKE_LOCK` | The same; its documentation names only Android before 6 |

Its documentation does not warn against removing them. A job that needs one of these must bring the
permission back first.

## Versions, keep rules and workflows

- **Versions.** `appVersion` in `app/build.gradle.kts` is the one place a version is set, as
  MAJOR.MINOR.PATCH; `versionCode` is major × 10,000 + minor × 100 + patch. Another form, a leading
  zero, a minor or patch over 99, or 0.0.0 fails the build. `:app:checkReleaseVersion` fails unless the
  version is above every `v*` tag and its own tag does not exist. Below 1.0.0 a release is a
  pre-release titled "Tidal Watch X.Y.Z (alpha)". `-PreleaseOutput=<file>` appends the version, the
  tag, whether it is a pre-release and the title, for the workflow. It runs in the release workflow and
  on every pull request into `release`. `VersionTest` holds both.
- **Keep rules.** `KeepRulesTest` reads every `src/*/keepRules`: each rule has a comment directly
  above it, none keeps every class, and none switches off shrinking or silences every warning.
- **Workflows.** `WorkflowsTest` reads `.github/workflows`: every action is pinned to a commit with
  its version; in the release workflow only the `sign` job reads secrets (only into environment
  variables), may write and uses the `release` environment; no step prints a secret or traces its
  shell; the job that builds restores no cache; no other workflow reads secrets. The release workflow
  starts only on a push to `release`, and its concurrency never cancels a run that has started. The
  `sign` job compares the signing certificate's SHA-256 with a constant. The notes reach `gh` as a file
  (`--notes-file`, never `--notes`), and no `run:` script holds a `${{ }}` expression. Only the `sign`
  job has `pull-requests`, and only to read. `android.yml` has no `paths` filter on `pull_request`, so
  its check reports on every pull request, and it runs the version check, after `setup-gradle`, on a
  pull request into `release`. Its jobs are `check`, which runs `mise run check`, and `preview`, which
  builds the debug app and the preview and uploads the preview only from a push to `main`; neither
  waits for the other or has a condition. Only `check` saves Gradle's cache, and only on `main`. The
  release workflow's build runs no checks: the release pull request's ran on the same code.

## The shrunk build

`ManifestTest` fails when `release` or `preview` is not shrunk: without it no rule here has any effect.

Seen with the preview build on 24 December 2026, on the emulators for Android 17 (API 37,
`tidalwatch-pixel10-api37`) and 16 (API 36, `tidalwatch-pixel6-api36`), with made-up logs.

- **No keep rule was needed for the app to work.** Logging, editing, a restart of the phone, both kinds of
  reminder, backups saved, loaded and automatic, a web app's backup, the lock with PIN and fingerprint,
  the tips and the model list with a fake key all went as in the debug build. The rules there are
  silence one warning and take out the lines of the system log.
- **On Android 17 only:** every theme in light and dark, the largest font, and all of that with the
  animations of Android switched off (that the waves stand still was not looked at). With no network
  "Get tips" said that Claude could not be reached, and nothing was sent. The model list with no network
  was not tried, nor a second run of the job on the same day.
- **What it sends.** The app's own traffic, picked out by its user id (`iptables -m owner --uid-owner`
  into `NFLOG`, read with `tcpdump`, as root), went to one address, which the DNS answers name as
  `api.anthropic.com`. One connection each for "Save key", opening the model list, "Get tips", and
  the first opening of the day with tips on opening switched on. Nothing else sent anything.
- **What it writes to the system log.** No line with a `WM-` tag and none of the app's or its libraries'
  own, also from a process that the reminder job itself started. The lines left under the app's user id
  are Android's.
- **Closed to a computer.** `run-as` answers "package not debuggable".
- **The same bytes.** Two clean builds of one commit on one machine, without the build cache, gave the
  same preview APK.

Do this again after a new version of the Android Gradle Plugin, WorkManager, Room or Anthropic's library:
no unit test runs the shrunk code.

## The reminder job

Tried with a throwaway worker on 23 December 2026, on the emulators for Android 16 (API 36) and 17
(API 37), with WorkManager 2.12.0, all three permissions above removed.

- A periodic job of 24 hours with a first delay and no constraints is still there after the app is
  ended and started, and after the phone restarts with the app never opened. Android must first have
  saved that the app was opened once: a restart a few seconds after the first start after
  installing loses the job until the app is opened again.
- **On-demand start.** `WorkManagerInitializer` is taken out of the start-up provider and
  `TidalWatchApp` is the `Configuration.Provider`. The entry's name is
  `androidx.work.WorkManagerInitializer`, as in the library's manifest. The release notes give
  another one (`androidx.work.impl...`), which would remove nothing. The job still runs after a
  restart of the phone, and starting the app still opens no file.
- WorkManager keeps its schedule in a small database of its own, `androidx.work.workdb` in the
  no-backup folder. It holds the job's name and times, and nothing the user logged.
- **Making the job run on an emulator.** WorkManager skips a run that is forced before its time, and
  its jobs are in a namespace. As root (`adb root`), with the automatic time switched off
  (`settings put global auto_time 0`):
  1. `adb shell dumpsys jobscheduler | grep "TIME=" | grep <package>` gives the job's number, after
     `u0a<n>/`. It changes with each run.
  2. `adb shell cmd alarm set-time <milliseconds>` moves the clock past 13:00 of the next day, and
     more than 24 hours past the last run.
  3. `adb shell cmd jobscheduler run -f -n androidx.work.systemjobscheduler <package> <number>`

  If nothing happens, not even a new process, Android may hold the app back because it was not opened
  since installing or a restart: `adb shell am set-standby-bucket <package> active`, then step 3 again.
- **Lock screen.** With the channel's starting value (public) the title and text show in full on a
  phone locked with a PIN. Android's page for each kind has a "Lock screen" row; on Android 16 and 17
  its choices are "Show all notification content", "Show sensitive content only when unlocked" and
  "Don't show notifications at all", and the last one hides it. The notification itself is private:
  a public one showed in full on both emulators although the whole phone was set to hide sensitive
  content; a private one shows only the app's name then, and in full on a phone that shows all. Android's page for the app hides a kind that has not shown anything
  yet behind "Show unused categories".

Seen with the finished app on the same two emulators, with the system log watched:

- **The next run.** After a run at 13:05, 16:40 and 22:40, the next one was set to 13:00 of the next
  day (`setNextScheduleTimeOverride` and `updateWork` on the running job).
- **No `WAKE_LOCK`.** WorkManager 2.12.0 takes a wake lock in one place, `Processor.startForeground`,
  which only work in a foreground service reaches. No `SecurityException` came from installing an
  update over the app with the job scheduled, a restart of the phone, a worker that threw (Android 17
  only) or asked for a retry, or setting the next run. The job was still there after each. Look again
  before giving a job `setForeground` or expedited work.
- **WorkManager writes to the system log**: the job's id, its times and the name `ReminderWorker`,
  and what a worker throws. Nothing the user logged is in it, and `ReminderWorker` lets nothing be
  thrown. `setMinimumLoggingLevel` does not stop it in 2.12.0: the first logger stays, and a
  scheduler logs before the setting is read.
- **The release and preview builds drop those lines.** `src/main/keepRules/workmanager-log.keep`
  tells R8 that the methods of `androidx.work.Logger` do nothing (`-assumenosideeffects`), and it
  removes the calls; in the preview APK no call to `android.util.Log` comes from `androidx.work`.
  The debug build still writes them. After a WorkManager upgrade, check the methods and the APK
  again. The rule does not reach the one `printStackTrace` in `WorkTypeConverters`, which reads the
  content triggers of a job; this app's job has none.

## The phone's own backup

Tried with the finished app on 23 December 2026, on the emulators for Android 16 (API 36) and 17
(API 37), with Android's local transport and made-up logs.

- **How:** `bmgr enable true`; note the current one in `bmgr list transports`;
  `bmgr transport com.android.localtransport/.LocalTransport`;
  `settings put secure backup_local_transport_parameters 'is_encrypted=true'`;
  `bmgr backupnow <package>`; uninstall and install again, which restores. Put the transport and the
  setting back afterwards.
- **With encryption** the logs and the settings came back, the key did not, and the first opening
  went well.
- **Without it** Android refused the backup ("Transport rejected package because it wasn't able to
  process it at the time") and nothing came back after installing again.

## The app lock

Seen on 24 December 2026 with the debug build, on the emulators for Android 16 (API 36,
`tidalwatch-pixel6-api36`) and 17 (API 37, `tidalwatch-pixel10-api37`). Unit tests have no Keystore
and no biometrics, so this is checked by hand.

- **How:** `adb shell locksettings set-pin <PIN>` gives the emulator a screen lock, and
  `adb shell locksettings clear --old <PIN>` takes it away. For a fingerprint,
  `adb shell am start -a android.settings.BIOMETRIC_ENROLL`, then `adb emu finger touch 1` until it is
  taken; the same command answers a prompt, and another number is a wrong finger. Remove the screen
  lock afterwards.
- **Prompt:** it works with a `Mac` as its `CryptoObject`, with strong biometrics alone and with the
  screen lock as well, asked with the application context. The screen lock is shown inside the
  prompt's own window, and the app's activity stays in front.
- **Screen lock removed and set again** with the app closed: a new key, a new prompt, no lockout.
- **PIN:** five wrong tries, the wait, a restart during it (the whole wait again) and the right PIN
  went as `DESIGN.md` says. The system log held no PIN.
- **One PIN check** took 2.9 s on Android 17 and 2.7 s on Android 16, with the computer under heavy
  load. That says little about a phone: time it on a real Pixel 6.
- **Recent apps:** with a lock on and "Hide in recent apps" off, the stored card is blank, and the
  running app still shows live in its card until it is left (`DESIGN.md` section 6). Coming back after
  66 seconds, recorded: a blank stand-in, then the lock screen, and no frame of the app's content.
- **TalkBack** (Android 17): the sentences and the number of digits typed are spoken; a countdown as
  it starts and ends, not in between.
- **The phone's start count** (`Settings.Global.BOOT_COUNT`) is read in the `backup` package, because
  rule 9 lets only that package use the content resolver.

## The tips request

One POST for one tap, through Anthropic's Java library (anthropic-java-core 3.27.0) over the app's own
HTTP layer on OkHttp (`tips/OkHttpTransport.kt`). These are all the headers it sends, as a server on the
development machine received them in the unit tests. A value in code type is exactly what is sent.
`SettingsOfTheLibraryTest` reads this table and fails when what leaves differs from it.

| Header | Value | Set by |
|---|---|---|
| `Content-Type` | `application/json` | the library |
| `Authorization` | `Bearer` and the user's key | the library, from its `authToken` |
| `anthropic-version` | `2026-10-21` | the app, in place of the library's |
| `User-Agent` | `TidalWatch` | the app; the library's and OkHttp's name themselves |
| `Accept` | `application/json` | the app |
| `Connection` | `close` | the app: no connection is kept |
| `Accept-Encoding` | `gzip` | OkHttp |
| `Content-Length` | the length of the body | OkHttp |
| `Host` | the server's name | OkHttp |
| `X-Stainless-Lang` | `java` | the library |
| `X-Stainless-Package-Version` | the library's version, or `unknown` | the library |
| `X-Stainless-Kotlin-Version` | the Kotlin version the app is built with | the library |
| `X-Stainless-Retry-Count` | `0` | the library |

- **Taken out**: `X-Stainless-OS`, `X-Stainless-OS-Version`, `X-Stainless-Arch`, `X-Stainless-Runtime` and
  `X-Stainless-Runtime-Version`, which name the phone's system, processor and runtime. The layer lets
  only the headers above through, so one that a newer version of the library adds does not leave
  unnoticed. No `Accept-Language` is sent.
- **One action, one request**: the library's retries are none and OkHttp follows no redirect. An
  attempt may begin sending only once, whatever OkHttp tries. It is also kept from trying: every answer
  reaches it with `Retry-After: 1` (it would send again after a 408, and after a 503 that says `0`),
  and the body cannot be sent twice.
- **Nothing sent, or failed**: a network interceptor runs when the server is reached and before any byte
  of the request. A failure before that means nothing left the phone. No connection is kept and only
  HTTP/1.1 is spoken, so no request rides on a connection that may have gone stale.
- **Several addresses**: OkHttp's retrying of a failed connection is on, which is what moves it to a
  name's next address when one cannot be reached. `AddressesTest` holds that this sends nothing twice.
  All the addresses share the 15 seconds to connect, so an address that never answers can use up all
  of them, and the next one is then not tried.
- **Behind a proxy**: if the phone uses an HTTP proxy, OkHttp first sends the proxy a `CONNECT` with
  `Host`, `Proxy-Connection` and its own `User-Agent` (`okhttp/4.12.1`), which holds nothing of the key,
  the user or the phone.
- **Logs and tracing**: the library's logging is set to `OFF` (its default is read from
  `ANTHROPIC_LOG`) and its OpenTelemetry to none. The unit tests run with `ANTHROPIC_LOG=debug`.
- **Limits**: 15 seconds to connect and 90 for the whole answer, around the call; an answer over a
  megabyte is not read.

## The list of models

A GET to `/v1/models`, asked after "Save key" and when the model chooser is opened with a key saved, and
at no other time. It goes through the same library and the same HTTP layer as the tips request, so what
"The tips request" says of one action and one request, of limits, logs and what is taken out holds for it
too. There is one request for each page: the pages are of 1000, the largest the API allows, and a further
one is asked for only when the answer says there is more. The time limit of 90 seconds is for the whole
list. It has no body, so no `Content-Type` and no `Content-Length`, and it sends the key and nothing about
the user. `SettingsOfTheLibraryTest` holds this table too.

| Header | Value | Set by |
|---|---|---|
| `Authorization` | `Bearer` and the user's key | the library, from its `authToken` |
| `anthropic-version` | `2026-10-21` | the app, in place of the library's |
| `User-Agent` | `TidalWatch` | the app |
| `Accept` | `application/json` | the app |
| `Connection` | `close` | the app |
| `Accept-Encoding` | `gzip` | OkHttp |
| `Host` | the server's name | OkHttp |
| `X-Stainless-Lang` | `java` | the library |
| `X-Stainless-Package-Version` | the library's version, or `unknown` | the library |
| `X-Stainless-Kotlin-Version` | the Kotlin version the app is built with | the library |
| `X-Stainless-Retry-Count` | `0` | the library |

## Dependencies

- Declare every library the code uses directly, even one that another library already brings
  in. `buildHealth` asks for this.
- `mise run deps` rewrites the dependency list. Run it only for a change that means to alter it.
  Nothing else creates the file.
- `gradle/verification-metadata.xml` holds the SHA-256 of every file Gradle downloads: libraries,
  Gradle plugins, annotation processors and test libraries, which the dependency list above does
  not cover (it names versions only). A build fails on a file that is missing from it or differs.
  `mise run verification` rewrites it, from an empty Gradle home so that every file is downloaded,
  with every task that the checks and the workflows run; it stops at the first failure and leaves
  the old file as it was. Run it, and commit the result, in the same
  change that adds, removes or upgrades a library or plugin, or the Android Gradle Plugin, Gradle
  or Kotlin; read the diff, as each new line is a file the build will now run. Do not edit the file
  by hand, and do not add trusted artifacts, `ignored-keys` or a switch to turn checks off to get to
  green. If the build lists a missing checksum with no change of this kind, find out why first.
  Robolectric's `android-all` jars (the Android 36 framework for the screenshot tests) are
  downloaded by Robolectric itself into `~/.m2`, outside Gradle, and are not covered. The checksums
  cover Linux x86_64 builds only (for one, `aapt2` comes as the Linux jar): that is what the build
  machines are, and another platform's jar would fail the check.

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
  stops with "Android SDK 36 requires Java 21 (have Java 17)", so the whole build runs on one JDK,
  Temurin 21 (`java` in `mise.toml`, which also sets `JAVA_HOME`; decided by the maintainer on
  24 Dec 2026, replacing a JDK 17 for Gradle plus a second JDK 21 launcher for the tests). The code
  is still compiled for Java 17 (`jvmTarget` and `compileOptions`), which the Android Gradle Plugin
  and the minimum Android version allow. Gradle never downloads a JDK. `:app` gets the Java 17 API
  from the Android Gradle Plugin (`android.jar`); `:core` has no toolchain, so its build file sets
  `options.release = 17` for Java and `-Xjdk-release=17` for Kotlin: a call that exists only in JDK
  18 to 21 (such as `Math.clamp`) does not compile there.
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
- Gradle's 2 GB heap was enough for this build alone. Since 24 Dec 2026 it is 3 GB, as a clean debug
  build comes within 60 MB of 2 GB, and on GitHub the builds after the checks crawled.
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
- WorkManager 2.12.0: Android's documented way to run a job that must outlive the app and a restart.
  It brings its own Room 2.7.0 (`androidx.room`, beside the app's `androidx.room3`) and some lifecycle
  libraries. `work-runtime-ktx` is empty now, so only `work-runtime` is declared.
- Tips go through Anthropic's Java library (anthropic-java-core 3.27.0, the newest on 23 December 2026)
  over OkHttp 4.12.1, on the maintainer's say of that day. Only the library's core is taken: its ready-made
  OkHttp client cannot say whether anything was sent and lets OkHttp send again by itself, so the app
  gives the library an HTTP layer of its own. OkHttp is 4.x because 5.5.1 adds a start-up entry to the
  merged manifest; with 4.12.1 the debug and release manifests are unchanged.
  - **Taken out of its requests**: the five headers that describe the phone (see "The tips request").
    The builder's `removeHeaders` and `replaceHeaders` do not take them out; the HTTP layer does.
  - **Measured**, release APK, unsigned: shrunk by R8 (tried in a scratch copy) 3,530,293 bytes before
    and 5,889,546 with the library and OkHttp. Unshrunk, as the app was built then, 29,246,958 before
    and 78,121,024 with them. 23 entries join the dependency list. The manifest is unchanged.
  - **A newer OpenTelemetry than it asks for**: the library brings `io.opentelemetry` 1.62.0, which has
    GHSA-ccrj-gw8r-854m (CVE-2026-118259, moderate, fixed in 1.67.0): slow parsing of a crafted
    `tracestate` header. The app does not run that code, and does not ship it either: version
    constraints raise the api, common and context artifacts to 1.69.1, the newest on 24 December 2026,
    when no newer anthropic-java-core was out. `ShippedOpenTelemetryTest` holds the dependency list
    to 1.67.0 or newer. Drop the constraints once the library asks for that itself.
  - **For a shrunk build**: one `-dontwarn` in `app/src/main/keepRules/anthropic-library.keep`, found
    when the library was first tried. The release and preview builds are shrunk.
