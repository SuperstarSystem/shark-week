# Release build: shrunk, checked, and installable as a preview

**Linear:** ALI-6847
**Planner:** planner-tidalwatch-1
**Epic:** ALI-6697
**Blocked by:** ALI-6809
**Model:** opus/high
**Files:**
- android/app/build.gradle.kts
- android/app/proguard-rules.pro
- android/app/src/main/keepRules/**
- android/app/dependencies/**
- android/app/src/main/AndroidManifest.xml
- android/app/src/preview/**
- android/app/src/release/**
- android/app/src/test/**
- android/app/src/main/kotlin/dev/alinanova/tidalwatch/TidalWatchApp.kt
- android/gradle/libs.versions.toml
- android/gradle.properties
- android/CONSTRAINTS.md
- android/INSTALLING.md
- .github/workflows/android.yml
- .github/workflows/android-release.yml
- mise.toml
- DESIGN.md

Read first: `DESIGN.md` section 10, `HANDOFF.md` sections 2, 8 (row J), 9 and 10,
`android/CONSTRAINTS.md` (the notes on the shrunk build, on WorkManager's log lines and on
what `ManifestTest` checks), the issues ALI-6837 and ALI-6774, and the `DONE` notes of
ALI-6818 (the shrinker rule its library needs). For every fact about the Android Gradle
Plugin, R8 and GitHub Actions read the current documentation; write none from memory.

## Goal

The app as it will be released: shrunk, not debuggable, with nothing in the system log
about the user, proven by the same checks as the debug build and by a look at what it
really sends. Because the maintainer has decided that the signing key comes later
(23 Dec 2026), this plan ends at a **preview** build that can be installed and used on a
real phone today, and leaves a release workflow that needs only the key to be switched on.

## Decisions

| Topic | Decision | Why |
|---|---|---|
| Three build types | `debug` as now (`…tidalwatch.debug`). `release`: the real app, `dev.alinanova.tidalwatch`, shrunk, never built signed in this plan. `preview`: the release build in every setting, with the ID `dev.alinanova.tidalwatch.preview`, the name "Tidal Watch (preview)", signed with the machine's debug key | The real ID and its signing key are for ever: a build with the real ID and a throwaway key, once on the user's phone, could only be replaced by uninstalling, which deletes the data. A preview under its own ID can never be in the way |
| Moving from the preview to the real app | By a backup: "Save a backup" in the preview, "Load a backup" in the real app. `android/INSTALLING.md` says so, and also: the key, the lock and the backup folder are not in a backup and are set again; with both apps installed reminders arrive twice, so check the data and then uninstall the preview; and the preview is for trying the app, so the person whose logs matter may prefer to wait for the signed release | They are two apps to Android |
| Previews come from one machine | A preview is installed from this machine only (`mise run install-preview`), because an update must be signed with the same key and GitHub's runners make a new debug key on every run. `android/INSTALLING.md` tells the maintainer to keep a copy of this machine's debug keystore: losing it means the next preview cannot update the last, and only a backup carries the data over | Found in plan review, 24 Dec 2026 |
| Shrinking | Code and resource shrinking on for `release` and `preview`, with the settings the current Android Gradle Plugin documents (for 9.3 and later that is the `optimization` block, with rules under `src/main/keepRules`; check, and say whether the rule file ALI-6818 added moves there or is wired in). The plugin's full mode is strict: keeping a class no longer keeps its constructor. Set up `release` first and make `preview` from it. The dependency list Google Play reads is left out of the APK (`dependenciesInfo`), since there is no Play Store here. Every keep rule has a comment saying what broke without it. The library rule ALI-6818 recorded goes in. No rule wider than a class or package that needs it | `android/CONSTRAINTS.md` |
| The checks run on the shrunk app too | The unit tests stay on debug. Added: Lint for the preview build, the manifest test over all three merged manifests (it names debug and release today, and its allowed list needs the preview's own receiver permission), `lintPreview` beside `lintRelease` in `mise run check`, the dependency list for release (as now) and a check that the preview's is the same, and a smoke test on the emulator of the preview build (Task 5) | Shrinking breaks things no unit test sees |
| The system log | The app's own code writes nothing to the system log (an architecture rule already holds that). WorkManager's lines cannot be switched off through its configuration: `TidalWatchApp` already sets the level, and `android/CONSTRAINTS.md` records that 2.12.0 ignores it. So in the shrunk builds the calls are removed by a shrinker rule that tells R8 WorkManager's logger has no side effects (ALI-6837); find the exact class and methods in the version in use. The proof is `logcat` on the preview, also from a process that the job itself started | Private by default: job times and ids say when the app was used |
| Not debuggable, no backup of a debug kind | `release` and `preview` are not debuggable and not profileable by shell; the phone-backup rules are the same as debug | A debuggable build lets a computer read the app's files |
| Version numbers | `versionName` is `MAJOR.MINOR.PATCH`, set by hand in one place. `versionCode` is worked out from it (major × 10,000 + minor × 100 + patch; a minor or patch over 99 fails the build). A unit test proves the formula. The release workflow, which has the whole history, requires the tag to be `v` + `versionName` and the code to be above the previous tag's (passing when there is none). The first release is 1.0.0; previews are 0.x | `HANDOFF.md` section 10: `versionCode` only ever goes up |
| What Settings shows | The preview's version name ends in `-preview`; the version card already shows the installed name, so no screen changes | So a screenshot tells which build it was |
| Commands | `mise run preview` builds the preview APK; `mise run install-preview` installs it on `ANDROID_SERIAL`, refusing without it, as `install` does | The same habits as the debug build |
| On GitHub: every push | The existing workflow also builds the preview APK, as a check that the shrunk app builds on a clean machine. On pushes to `main` it is kept as a build artifact for 14 days, named as a build check and not as something to install. Gradle's downloads are cached with Gradle's own setup action, pinned by commit, saving only from `main` (ALI-6774), since a refused download from Maven Central has failed two runs | The shrunk build is proven on every push |
| On GitHub: releases | A second workflow, `android-release.yml`, started by a `v*` tag or by hand for an existing tag. Two jobs: the first has no secrets, restores no cache, runs every check and builds the unsigned `release` APK; the second runs in a protected `release` environment, is the only one that may write a release, takes that APK, writes the keystore to the runner's temporary folder, signs with `apksigner`, verifies the signature, and attaches the APK and its SHA-256 to a GitHub release. It stops with a plain message when the secrets are not there. It is committed but cannot succeed until the maintainer adds the key and makes the environment | The maintainer adds the key later; nothing else then has to be written |
| The signing key | Not made, not asked for, not in any file. The workflow reads four secrets by name (keystore as base64, its password, the key's alias and password) and `android/INSTALLING.md` says, for the maintainer, how to make the key and where the copies belong | `CLAUDE.md`: never commit a keystore; the maintainer owns it |
| Google's developer verification | Not done here. `android/INSTALLING.md` names it as a step for the maintainer before the first real release, with the address of Google's own page, and says the worker looked at that page on what date and what it then said | `DESIGN.md` section 10 |
| Reproducible enough | The same commit gives the same preview APK bytes on this machine twice, or the plan says what differs and why | A cheap check that nothing odd gets in |

## Names other plans rely on

| Name | Where |
|---|---|
| `preview` build type, `mise run preview`, `mise run install-preview` | `android/app/build.gradle.kts`, `mise.toml` |
| `android/INSTALLING.md` | How to install a preview, move to the real app, and (for the maintainer) the key and the first release |
| `android-release.yml` | The release workflow |

## Tests this plan must have

| Test | Proves |
|---|---|
| Manifest | The three merged manifests: the same permissions as allowed; `release` and `preview` not debuggable; the IDs and labels as decided |
| Version | `versionCode` from `versionName` for a table of versions; higher than the last tag's |
| Keep rules | Each rule has its comment; none keeps everything |
| Workflow files | actionlint passes; in the release workflow secrets exist only in the signing job, no step prints one, every action is pinned by commit, and only the signing job may write |
| Gates | `mise run check` passes, now including Lint on the preview build |

## Known traps

- **Shrinking and reflection.** Room, kotlinx-serialization, DataStore's serializers,
  WorkManager's worker class, Anthropic's library and Compose each have their own needs,
  mostly met by rules their libraries bring. Add a rule only for a failure seen, and say
  which.
- **The pseudo-languages** added by ALI-6809 are a debug-build thing and must not be in
  `release` or `preview`.
- **Roborazzi, Robolectric and the test-only libraries** must not reach the release
  classpath: the dependency list shows it.
- **Never commit a keystore**, not even a throwaway one for previews: `CLAUDE.md` forbids
  it. Previews are signed with this machine's debug key and installed from here.
- **Google's developer verification** may also apply to a preview installed by hand: look
  at Google's own page and say in `android/INSTALLING.md` what it says on that date.
- **No real key, no real data**, on the emulator or anywhere.
- **Tags and releases are the maintainer's.** Do not push a tag or make a release.

## Build rules

Gradle through mise. **The emulator is one at a time:** ask the coordinator before Task 5 and again before Task 6.

## Tasks

### Task 1: Refresh against base

`git fetch origin`, merge `origin/main` if it moved, `mise trust`, `mise install`,
`mise run check` must pass. Read what the top of this plan names.

### Task 2: The three build types and shrinking

Build types, R8, rules, the manifest test, the mise tasks. The preview builds and starts.

### Task 3: Logs and versions

WorkManager's logging, the no-log rule, the version scheme, the version card, their tests.
Close ALI-6837.

### Task 4: The workflows

The preview artifact and the Gradle cache in `android.yml` (close ALI-6774), and
`android-release.yml`.

### Task 5: The preview on an emulator

Install the preview on `tidalwatch-pixel10-api37`, then `tidalwatch-pixel6-api36`, with
made-up logs, and go through `HANDOFF.md` section 9's by-hand list as far as an emulator
can: every screen, a log and an edit, a restart, a reminder (move the clock), the
notification permission, a backup saved and loaded, automatic backup, the lock with PIN
and fingerprint, tips with an obvious fake key (the wrong-key sentence), the model list,
every theme, large font. Screenshots on the issue.

### Task 6: What the preview sends and writes

On one emulator, with the preview installed:
- what it sends: record the traffic of the app's own user id only (the emulator carries
  Google's traffic too; these images allow `adb root`, as `android/CONSTRAINTS.md` already
  uses), and match addresses with the DNS answers. Only `api.anthropic.com` is contacted,
  and only on the four actions that should: "Get tips", tips on opening when switched on,
  "Save key", and opening the model list;
- `adb logcat` for a whole run, the job's own process included: no line with a `WM-` tag
  and none from the app;
- `run-as` is refused, since the build is not debuggable.

### Task 7: Docs, review and merge

- `android/INSTALLING.md`, `DESIGN.md` section 10 (the preview, the version scheme, what
  waits for the key), `android/CONSTRAINTS.md` (the shrunk build's checks).
- Run the `swarm:converge` agent, the merge review in `CLAUDE.md`, and a security review
  of both workflow files and the keep rules.
- `DONE` message: the preview APK's size and SHA-256; every keep rule and why; what
  differs from the plan; "check by hand": the maintainer installs the preview on the
  Pixel 6 and goes through the by-hand list on the real phone; the first run of the
  changed workflow on GitHub; a copy of this machine's debug keystore kept safe; and,
  when the key exists, the `release` environment and the first run of the release
  workflow.
