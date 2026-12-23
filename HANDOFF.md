# Handoff: building Tidal Watch for Android

Written 22 Dec 2026 for the maintainer setting up the development machine, and for the
coding agents that will do the build. Nothing is built yet.

The maintainer's existing agent system ("Swarm") runs the development workflow: planning,
splitting work, branches, reviews and merging. This file does not replace any of that. It
supplies what is specific to this project: the product rules, the decisions, the shape of
the code, how to prove it matches the web app, and the traps. Where this file and Swarm's
own way of working differ on process, Swarm's way wins.

## Where everything is

- Repository: https://github.com/SuperstarSystem/shark-week
- Clone: `git clone git@github.com:SuperstarSystem/shark-week.git`
  (or `https://github.com/SuperstarSystem/shark-week.git`)
- Live web app, served from `main`: https://superstarsystem.github.io/shark-week/
- Collaborator invitations: https://github.com/SuperstarSystem/shark-week/invitations

The repository is still named `shark-week`; the app is now called Tidal Watch.

## 1. Read these first

| File | What it is | Authority |
|---|---|---|
| `DESIGN.md` | Every product and technical decision so far | Wins on **what to build** |
| `index.html`, `sw.js` | The working web app (version 12 at time of writing, 13 on the way) | Wins on **exact behaviour and wording** |
| `README.md` | Public description | Tone reference |
| This file | Project-specific rules, constraints and checks | Process is Swarm's; this adds the project's limits |

If `DESIGN.md` and the web app disagree in a way that matters, stop and ask the maintainer.
Do not pick one silently.

## 2. Product rules that are not negotiable

These come from private project notes that are not in this repository, so they are repeated here.

1. **Who it is for.** People who have periods, whatever their gender or body. The app never
   assumes who they are. Kind, neutral wording matters as much as features.
2. **The word is "shark week".** Never "period", in any text the app shows.
3. **Never show, anywhere**, including Claude tips, notifications, store text and screenshots:
   fertility, ovulation, "fertile window", pregnancy, anatomy, "female" or "women's health",
   articles or content tabs. These cause real distress to the people this is for.
4. **Private by default.** Data stays on the phone. No analytics, no crash reporting, no ads,
   no accounts, no third-party services. The only network call in the whole app is a Claude
   tips request. It is made when the user taps the button, or, only if the user has switched
   on the optional "get tips when I open the app" setting (off by default), at most once a
   day when the app is opened. Never in the background.
5. **No streaks, no guilt.** Missing days must never look or feel like failure. Predictions
   are always worded as guesses.
6. **Small and simple.** Do not add features that are not in `DESIGN.md` or the web app.
7. **No names or personal details** of real people in any file in this repository. Write
   "the user" and "the maintainer".

A change that touches any of these needs the maintainer's say-so first.

## 3. Decisions already made

| Topic | Decision |
|---|---|
| Name | "Tidal Watch". The days are still called "shark week". |
| App ID | `dev.alinanova.tidalwatch` (permanent, never change it) |
| Language and UI | Kotlin, Jetpack Compose, Material 3 |
| Minimum Android | Android 16 (API 36). Target and compile against the current stable release. |
| Devices | A Pixel 6 (stops at Android 17) for testing; the user's phone is a Pixel 10 |
| Storage | Room for logs, DataStore for settings, Android Keystore for the API key |
| Background | WorkManager, one daily check. No exact alarms. |
| Phone backup | On (Android's own backup), with the stored API key excluded |
| App lock | Optional, off by default. The app's own PIN and/or fingerprint/face unlock (BiometricPrompt), as separate options. Changed 22 Dec 2026 from "PIN only" at the user's request. |
| Tips | On a tap; plus an optional once-a-day fetch when the app opens, off by default |
| Lock screen | Reminder text visible by default; controlled in Android's notification settings |
| Distribution | Signed APK on GitHub releases, installed directly (for example with Obtainium). No Play Store. |
| Code location | This repository, everything under `android/` |

Details and reasons are in `DESIGN.md`.

## 4. Setting up the development machine (maintainer)

- [ ] Accept the collaborator invitation to `SuperstarSystem/shark-week` (write access), and
      check `gh auth status` and `git push` work from the machine.
- [ ] JDK: the version the current stable Android Gradle Plugin asks for. Not simply the
      newest JDK; a too-new one breaks the build.
- [ ] Android SDK: command-line tools, platform-tools, platforms and build-tools for API 36
      and the current stable API.
- [ ] Emulator images for API 36 and API 37, with Pixel 6 and Pixel 10 device profiles.
- [ ] Node, any current version. Only used to produce test data from the web app (section 7).
- [ ] The Gradle wrapper is committed, so no global Gradle is needed.
- [ ] `local.properties` and any keystore stay out of git (add to `.gitignore` in the first change).

Versions: at setup, look up the current stable versions of the Android Gradle Plugin, Kotlin,
the Compose BOM, Room, DataStore, WorkManager, Robolectric and Roborazzi, and pin them in
`android/gradle/libs.versions.toml`. Do not write version numbers from memory.

Setup is done when, from `android/`, `./gradlew :core:test` and `./gradlew :app:assembleDebug`
both pass, and the debug app opens on an emulator.

## 5. Repository constraints

Branching, reviews and merging follow Swarm's usual workflow. These are the limits that are
particular to this repository:

- All new work goes under `android/`. The only allowed additions outside it are
  `.github/workflows/` files and a `.gitignore`.
- **Do not edit the web app files at the top level** (`index.html`, `sw.js`,
  `manifest.webmanifest`, icons, `README.md`). Another session maintains them and pushes to
  `main`. GitHub Pages serves the top level of `main` as the live web app.
- The repository is public. Everything committed is published, including on the Pages site.
- `main` changes often underneath the Android work, because the web app is pushed there
  directly. Pick up those changes regularly, and never rewrite `main`'s history.
- Never commit: keystores, passwords, API keys, `local.properties`, real log data, backup
  files, or anything naming a real person.
- Update `DESIGN.md` in the same change when a decision changes or a new one is made.

## 6. Shape of the code

Two Gradle modules inside `android/`:

- **`:core`**: pure Kotlin on the JVM, no Android imports. Data shapes, prediction, symptom
  patterns, tide level, heads-up window, "did shark week start?" logic, the tips summary
  text, the tips instructions, the built-in symptom and gear lists, the heads-up messages,
  and the backup file format (read web-app version 1, read and write version 2).
- **`:app`**: Android. Compose screens, theme, Room, DataStore, WorkManager, notifications,
  key storage, file access for backups, the tips network call.

Rule: if it can be decided without a phone, it lives in `:core` and has plain unit tests.

`:core` also defines the interfaces the screens depend on (for example a log repository and a
settings repository). `:app` implements them. This lets screens be built against fakes while
the database is still being written.

Functions in the web app that must have an equivalent in `:core` (line numbers are for web
app version 12 and will drift):

| Web app | Where | Notes |
|---|---|---|
| `predict`, `symptomHints`, `symptomHintsAfter`, date helpers | between `// <predict>` and `// </predict>` | Pure. Use for golden test data (section 7). |
| `activeStart`, `sharkDays`, `inWindow` | "Derived info" | Depend on "today"; pass the date in |
| `uncoveredFlowDay`, `runStart`, `recentUncovered` | "did shark week start?" | |
| `tideLevel` | near line 345 | Drives the tide background |
| `normalise`, `freshState` | "Storage" | Defines the version 1 backup shape and defaults |
| `buildSummary`, `TIPS_SYSTEM` | "Tips from Claude" | Copy the instructions word for word |
| `HEADSUP`, check-in messages, shark facts | constants | Copy the text exactly |
| `THEMES` and the `html[data-theme=...]` styles | top of the file | classic, ocean, purple, kelp, trans, nonbinary, agender |

Every function that uses "today" takes the date as a parameter. Nothing in `:core` reads the clock.

## 7. Proving the new app matches the old one

Version 1 must predict exactly as the web app does.

1. Write a small Node script in `android/tools/` that reads `index.html`, takes the text
   between the `// <predict>` markers, and runs it on a few hundred made-up histories: empty,
   one start, regular, irregular, duplicated dates, gaps under 15 and over 90 days, and logs
   with symptoms before and after starts.
2. Save inputs and outputs as JSON in `android/core/src/test/resources/`, with the web app
   version and git commit they came from.
3. Kotlin tests load those files and must reproduce every answer.
4. Re-run the script when the web app's predict block changes, and review the difference.

For the functions outside the markers, port them by reading the code and write tests from the
rules listed in `DESIGN.md` section 5.

The web app is still gaining features. Before starting each workstream, re-read the relevant
part of `index.html` and section 15 of `DESIGN.md`.

## 8. Work breakdown (input for Swarm's planning)

A map of the pieces, what each depends on, and what "done" means for it. Use it as raw
material; split, merge or reorder it however Swarm normally plans work.

| # | Workstream | Depends on | Delivers | Done when |
|---|---|---|---|---|
| A | **Skeleton and checks** | nothing | `android/` project, both modules, version catalog, `.gitignore`, a GitHub workflow that builds and tests on pull requests touching `android/**` | Section 4's "setup is done" check passes in CI |
| B | **Core logic** | A | Everything listed for `:core` in section 6, golden test data, repository interfaces | All golden tests pass; no Android imports in `:core` |
| C | **Data layer** | B's data shapes and interfaces | Room tables from `DESIGN.md` section 4, DataStore settings, repository implementations, migrations folder | Robolectric tests cover each table and a restart |
| D | **Theme** | A | The seven themes as Material 3 colour sets (light and dark), a "match my wallpaper" choice, fixed flow shades, type and shape | Screenshot of a sample screen in every theme, light and dark; contrast checked |
| E | **Screens** | B interfaces, D; real data from C | Home (with quick log, shark fact, tide background, fin splash), Log, History, Settings (including the PIN app lock), bottom sheets | Screenshot tests for each screen: empty, typical and busy data; large font; dark |
| F | **Reminders** | C | Daily WorkManager check, "Heads-up" and "Check-ins" channels, permission request, link to Android's notification settings | Unit tests for "should we notify today"; manual check on emulator |
| G | **Tips and key** | B, C | Keystore-backed key storage, the tips request (on a tap, and the optional once-a-day on open), error and refusal messages | Tests with a fake server; key never appears in logs, backups or screenshots |
| H | **Backups** | B, C | Manual save and load, automatic backup to a chosen folder, import of web-app backups, Android backup rules that exclude the key | Round-trip tests; a real web-app backup file loads correctly |
| I | **Wording guard** | E started | All user-facing text in string resources; a test that fails on any never-show word | Guard runs in CI and covers strings, notification text and the tips instructions |
| J | **Release** | everything | Release build settings, signed-APK workflow, version numbering, install notes | Maintainer installs a signed build on the Pixel 6 |

Dependencies in short: A comes first. B and D need only A. C, E and I follow B and D (E can
start against fakes). F, G and H need C. J is last.

Workstream J needs the maintainer for the signing key and for Google's developer
verification account. Agents prepare everything else and leave clearly named placeholders
for the secrets.

## 9. Project-specific acceptance checks

On top of whatever Swarm already requires:

- New logic in `:core` has unit tests. New screens have screenshot tests.
- No never-show word anywhere. The wording guard passes once it exists.
- No new permission, dependency or network call without it being called out for the
  maintainer. The permission list should stay at: internet (tips only), notifications,
  biometric (for the optional fingerprint/face unlock), and whatever WorkManager needs.
- Things that cannot be tested without a device are listed as "check by hand".
- `DESIGN.md` still tells the truth.

Checks by hand before a release: reminders arrive, survive a restart, and do not repeat; the
notification permission flow; app lock; backup to a folder and restore; loading a web-app
backup; behaviour with no network; large font; each theme; "reduce motion" switched on.

## 10. Known traps

- **Dates.** A logged day is a calendar day with no time zone (`LocalDate`). Never store
  timestamps for days, and never do day arithmetic through milliseconds.
- **App ID and signing key are forever.** Changing either means uninstalling, which deletes
  the user's data. `versionCode` only ever goes up.
- **Notification channels.** The lock-screen setting and importance can only be set by the
  app when a channel is first created. After that the phone's settings own them.
- **Key storage.** `EncryptedSharedPreferences` is deprecated. Use an Android Keystore key
  directly. A key stored this way cannot be restored on another phone: exclude it from
  Android backup and ask the user to paste it again.
- **Backups never contain the API key.** The web app's older backups may contain one: ignore
  it on import.
- **Claude API.** Models offered: `claude-opus-5-5` (default), `claude-sonnet-5-5`,
  `claude-haiku-5-5`. API version `2026-10-21`. Do not send `temperature`, `top_p` or `top_k`,
  and do not try to switch thinking off; set a low effort level instead. Always check the stop
  reason before reading the reply, and show a plain message if Claude declined. Prefer
  Anthropic's official Java library; if it does not run cleanly on Android, use a plain HTTP
  request and say why. Check the current API documentation; do not rely on memory.
- **App lock: PIN and/or biometric, both optional.** Biometric unlock uses BiometricPrompt tied to an
  Android Keystore key that needs user authentication, so the data stays encrypted (confirm the design with
  the maintainer). For the PIN, store only a salted, slow hash of the PIN, never the PIN itself, and add a delay
  after wrong tries. What happens when the PIN is forgotten is an open decision in
  `DESIGN.md`: follow the web app's behaviour (version 13 on) and ask the maintainer.
- **Tips on open** must be off by default, run at most once a day, and only while the app is
  in front of the user. It must never run from the daily background check.
- **Never log user data**, in debug builds either: no dates, symptoms, notes or keys in Logcat.
- **Motion.** The tide background and fin splash respect the system "remove animations" setting.
- **Screens draw edge to edge** and support the back-gesture preview.

## 11. What only the maintainer can do

- Accept the repository invitation.
- Create and safeguard the signing key; add it to GitHub secrets.
- Register for Google's developer verification (expected to apply worldwide from January
  2027; check Google's official page) and authorise the test and user phones.
- Test on the real Pixel 6, and hand the first build to the user.
- Approve anything that changes section 2, the wording, or a decision in section 3.

## 12. Not in version 1

Home-screen widget, improvements to the prediction maths, iOS, Play Store listing, sync
between devices, any account or server.
