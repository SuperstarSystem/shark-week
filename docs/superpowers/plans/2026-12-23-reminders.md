# Reminders: the heads-up and the check-ins

**Linear:** ALI-6787
**Planner:** planner-tidalwatch-1
**Epic:** ALI-6697
**Blocked by:** ALI-6776, ALI-6786
**Model:** opus/high
**Files:**
- android/app/src/main/kotlin/dev/alinanova/tidalwatch/remind/**
- android/app/src/main/kotlin/dev/alinanova/tidalwatch/ui/settings/**
- android/app/src/main/kotlin/dev/alinanova/tidalwatch/ui/shell/**
- android/app/src/main/kotlin/dev/alinanova/tidalwatch/di/**
- android/app/src/main/kotlin/dev/alinanova/tidalwatch/MainActivity.kt
- android/app/src/main/kotlin/dev/alinanova/tidalwatch/TidalWatchApp.kt
- android/app/src/main/AndroidManifest.xml
- android/app/src/main/res/**
- android/app/src/test/**
- android/app/build.gradle.kts
- android/app/dependencies/**
- android/gradle/libs.versions.toml
- android/CONSTRAINTS.md
- DESIGN.md

Spec: `docs/specs/2026-12-23-android-architecture-and-quality.md`; plan 10 of its section 6.
Rules: `DESIGN.md` section 7, `HANDOFF.md` sections 2, 3, 9 and 10, `android/CONSTRAINTS.md`
("Permissions" above all). Behaviour and words come from the web app: in `sw.js`,
`checkAndNotify`, `checkInMaybe`, `runChecks` and the `notificationclick` handler; in
`index.html`, `notifyIfNeeded`, `setNotify`, `setCheckin`, `CHECKINS` and the Heads-up card
of `renderSettings`. The decisions themselves are already in `:core` and tested:
`headsUpDue`, `checkinDue`, `HEADS_UP`, `CHECKIN_SHARK`, `CHECKIN_OTHER`, `pick`. Read them,
and the "Done notes" on ALI-6759 (how to fill a Settings slot and add a delete step), before
the first task. Never edit the web app files.

## Goal

The phone shows a heads-up before a guessed shark week and, if the user wants, a gentle
check-in, without the app being open. Settings gains the rest of the Heads-up card: the
"Phone reminders" switch, the check-in choice, and a row that opens Android's notification
settings for the app. Nothing is sent anywhere: a reminder is decided and shown on the
phone.

Not in this plan: tips on opening the app; anything about the lock (a reminder's words are
already discreet, `DESIGN.md` section 7).

## Decisions

| Topic | Decision | Why |
|---|---|---|
| The background check | One unique periodic WorkManager job, every 24 hours, with no constraints at all (no network, no charging), and a first delay that aims at the next 13:00 on the phone's clock. No exact alarms, no foreground service | `HANDOFF.md` section 3: one daily check. Aiming at early afternoon keeps the runs inside the check-in hours (9:00 to 20:59) as far as Android allows; it is best effort, runs drift, and a day can be missed. The delay also means switching a reminder on never fires one within moments |
| When the job exists | Exactly while phone reminders or check-ins are on. One `ReminderScheduler` watches the settings in the app's own scope and enqueues (keeping an existing job) or cancels. Nothing else schedules | One place, so a loaded backup, "Delete everything" and the switches all end up right |
| One check | `ReminderCheck.run()` is one block in the app's `Writes` queue (handed in from `di`), so it never overlaps another check, a save or "Delete everything". It reads the history and settings once, takes today and the hour from an injected clock and a number from an injected random source, asks `:core` (`headsUpDue` then `checkinDue`), shows what is due, then records it. The heads-up and the check-in are independent: a failure in one does not stop the other, and no failure leaves the block | `runChecks`. Without the queue, the check on opening and the job could both alert, and a check that read before a delete could write a date from deleted logs afterwards |
| Recording | After a heads-up is shown: `lastNotified` = the guessed start. After a check-in: `lastCheckin` = today. Only if the notification was really handed to the system: with the permission missing or the channel switched off, nothing is recorded | One reminder per guess; and a reminder that could not show must not use it up |
| On opening the app | The heads-up half of the check also runs when the app comes to the front (not the check-in half) | `notifyIfNeeded` and `DESIGN.md` section 7 |
| The words | Title and body from `pick` over the `:core` list, nothing else: no dates, no counts, no names. The same text shows on the lock screen | The lists are the product's wording |
| Two kinds | Channels "Heads-up" (`headsup`) and "Check-ins" (`checkins`), default importance, lock-screen visibility public as the starting value, made at app start. One fixed notification id per kind, so a new one replaces the old | `DESIGN.md` section 7; the web app's two tags |
| Tapping one | A heads-up brings the app to the front as it is, or starts it on Home. A check-in opens Log on today, also when the app is already open (`ShellState.openLog`). The notification goes away when tapped. The two pending intents differ in their action (extras alone do not make two intents different to Android). `MainActivity` is `singleTop`, takes the tap in `onNewIntent` too, and acts on the Log flag once: a rotation does not reopen Log | `notificationclick` |
| The small icon | A single-colour fin, drawn from the launcher icon's fin | Android needs one |
| Asking permission | Only when the user switches "Phone reminders" on or picks a check-in choice other than "Off". Never at start. If refused, the setting stays off and the web app's sentence is shown | `setNotify`, `setCheckin`, `DESIGN.md` |
| The switch tells the truth | A kind "may notify" when the permission is there and its channel is not switched off in Android's settings; this is read again each time Settings comes to the front. If a setting is on in the file but its kind may not notify (permission taken away, channel off, or a backup loaded on a new phone), the switch or the chips show off. The stored value is left alone until the user acts. When the user then switches one on, the other is first stored as it is shown, so allowing one never quietly revives the other. With the permission there and only the channel off, switching on cannot ask: it shows the "not allowed" sentence, and the row below leads to the place to change it | The user must be able to see why nothing arrives |
| Sentences shown after a change | The web app's, without the two that speak of "this browser" and without the "only when you open the app" ones, which cannot happen here: "Phone reminders are off.", "Notifications were not allowed. The banner on Home still works.", "Reminders are on. Your phone decides when to check, so they may not always arrive.", "Check-ins are off.", "Notifications were not allowed, so check-ins are off.", "Check-ins are on. Your phone decides when to check, so they may not always arrive." | Word for word |
| The row to Android's settings | Under the check-in text: a row that opens the app's page in Android's notification settings. Its words are new wording and come from the maintainer's answer on ALI-6786: use exactly what is decided there | `DESIGN.md` section 7 asks for the row and gives no words |
| Where the permission is asked | The launcher lives in the `ui.settings` composable. `ui` uses no notification classes and does not import `remind`: the view model gets plain functions from `di` ("may this kind notify", "open Android's settings"). The choice that is waiting for the permission answer is kept in saved state | Architecture rule 3 |
| How WorkManager starts | On demand, not at app start: remove only WorkManager's entry from the start-up provider (lifecycle uses the same provider), and make `TidalWatchApp` its configuration provider. The scheduler starts when the app first comes to the front, not in `onCreate` | Starting the app must open no file (`TidalWatchAppTest`), and WorkManager's own start-up touches the `databases/` folder |
| Delete everything | Registers one step: cancel the job and clear shown notifications | ALI-6759's notes. The step must not wait on the `Writes` queue |
| Permissions | `POST_NOTIFICATIONS`, and what WorkManager's own manifest brings. Add each to the allow-list in `ManifestTest` with one line on why, and list them all in `DONE`. Experiment 2 decides whether any of WorkManager's can be removed | `HANDOFF.md` section 9: "notifications ... and whatever WorkManager needs" |

## Names other plans rely on

| Name | Where | Shape |
|---|---|---|
| `ReminderCheck` | `...tidalwatch.remind` | `suspend fun run(parts: Set<Part> = all)`, `Part` being `HEADS_UP, CHECK_IN` |
| `Notifier` | `...tidalwatch.remind` | The one thing that touches Android's notifications: `canShow(kind)`, `show(kind, message): Boolean`, `clearAll()`. Tests use a fake |
| `ReminderScheduler` | `...tidalwatch.remind` | As in Decisions |
| `ReminderWorker` | `...tidalwatch.remind` | The WorkManager worker; gets `ReminderCheck` from `TidalWatchApp.container` |
| `RemindersCard` content | `ui.settings` | Fills `SettingsSlot.HEADS_UP`; `MainActivity` builds the slots map (the first plan to do so) |
| `MainActivity`'s "open Log" intent | `MainActivity` | An explicit intent with one flag extra and no data. The tips and lock plans must not break it: with a lock, Log opens after unlocking |

## Versions

Looked up on 23 Dec 2026; look up again and use the newest stable.

| What | Version | Shipped? |
|---|---|---|
| `androidx.work:work-runtime` (the `-ktx` one only if it still holds anything) | 2.12.0 | yes; named in `HANDOFF.md` section 3, so agreed |
| `androidx.work:work-testing` | 2.12.0 | no |

List in `DONE`, from the dependency list's diff, what WorkManager brings with it.

## Experiments to settle first (Task 2)

Write each finding into `android/CONSTRAINTS.md`.

1. **A periodic job of 24 hours with a first delay and no constraints** survives a restart
   of the app and a reboot of the emulator. Find a way to make it really run on the
   emulator: WorkManager skips a periodic run that is forced before its time, so forcing
   the job (`adb shell cmd jobscheduler run -f <package> <job id>`) is not enough alone;
   move the emulator's clock past the next run first, and confirm from the app's effects
   that the worker ran. Write the working recipe down for Task 7.
2. **WorkManager's permissions.** List what the merged manifest gains. For each one that
   this job does not use (the network state one, the foreground service one), try removing
   it in the manifest and run experiment 1 again. Keep a removal only if everything still
   works and WorkManager's documentation does not warn against it; otherwise keep the
   permission and say why.
3. **How WorkManager starts.** Confirm the on-demand start in Decisions: the job still runs
   after a reboot with the app never opened, and `starting the app opens no file` still
   passes under Robolectric.
4. **Lock screen.** On API 36 and 37, how a reminder looks on the lock screen with the
   starting value, and where Android's settings let the user hide it (`DESIGN.md` section 7
   asks for this to be checked). A screenshot of each on the issue.

## Tests this plan must have

| Test | Proves |
|---|---|
| `ReminderCheck`, with the fake repositories, a fake `Notifier`, a fixed clock and random | A heads-up once per guess and again for a new guess; none while a shark week is active, with reminders off, or outside the window; a check-in only in the hours, once a day, not on a day already logged, the right list in and out of shark week, "now and then" by the random number; both in one run; nothing recorded when `show` returns false; a failure in one half leaves the other working; the "on opening" run does not check in |
| `Notifier`, on Robolectric | The two channels with their names; title and body are exactly the message; the channel, the fixed id, the tap intents (explicit, immutable, different for the two kinds while both are showing, the Log flag only on check-ins), auto-cancel; nothing else in the notification's extras; `show` is false without the permission or with the channel off |
| `ReminderScheduler` | Off and off: no job. Either on: one job, 24 hours, no constraints, first delay to the next 13:00 (at 12:59, 13:00 and 13:01 by a test clock). Switching back and forth leaves one or none. A second start does not replace the job |
| `ReminderWorker`, with `work-testing` | Runs the check and waits for it; catches everything but cancellation and returns a result, so nothing is thrown out of it (WorkManager would write a thrown error and its stack trace to the system log); the next period still runs |
| No overlap | A check on opening and the job at the same moment show one heads-up; a check that started before "Delete everything" writes nothing after it |
| Taps | A check-in: Log on today with the app closed and with it open on another tab, in the same activity, and even if the notification is from yesterday; not again after a rotation. A heads-up: the app comes forward on the tab it was on |
| Settings | Switching on asks for the permission; granted and refused each give the right sentence and stored value; choosing "Off" never asks; the truth rule (on in the file and permission missing, or channel off: shown off; allowing one does not revive the other; channel off with the permission there shows the sentence and does not ask); the waiting choice survives the activity being recreated while the system's question is up; the row's intent opens the app's notification settings |
| Delete everything | The job is gone and shown notifications are cleared |
| Screenshots | The Heads-up card whole: all off; reminders on with the "on" sentence; refused with its sentence; each check-in choice; largest font; 360dp wide. Taken with `captureGuarded` |
| Manifest | The allow-list holds exactly what the merged manifests ask for, each with its reason |
| Wording guard, strings, architecture, dependency list | Pass. `remind` may use WorkManager and notifications; `ui` still sees neither `data` nor `di` |

## Known traps

- **Never put data in a notification**: no date, no flow, no symptom, no count. Never log
  what the check decided.
- **The worker must never use the network.** No constraint that mentions it, no library call
  that could. The architecture test's network rule applies to `remind`.
- **Today and the hour** are the phone's local ones at the moment the job runs.
- **Pending intents** are immutable and explicit. The activity must not trust extras beyond
  the one flag.
- **The permission can be refused for good.** After two refusals Android stops asking; the
  sentence and the row to Android's settings are then the way back. Do not build a
  rationale dialog: there are no words for one.
- **`lastNotified` and `lastCheckin` go through `SettingsRepository.update`**, which can
  throw `IOException`. The check must end quietly and try again next time.
- **Do not show a check-in over the open app's Log screen** is not a rule: the web app does
  not look, so neither does this.
- **No debug-only way to fire a reminder** in the app. Use the job scheduler command.
- **Every Robolectric test starts `TidalWatchApp`**, and that must open no file: see "How
  WorkManager starts".
- **WorkManager brings its own things:** the old Room line (`androidx.room`) beside the app's
  Room 3, `lifecycle-service`, and its own small database in the no-backup folder. Expect
  them in the dependency list's diff and note the database in `android/CONSTRAINTS.md`. It
  holds the job's schedule, no user data.

## Build rules

Gradle through mise. **The emulator is one at a time:** before Task 2's experiments 1, 2
and 4 and before Task 7, ask the coordinator
(`swarm send coordinator "worker-<ID> asks for the emulator"`), and tell it when it is free.

## Tasks

### Task 1: Refresh against base

`git fetch origin`, merge `origin/main` if it moved, `mise trust`, `mise install`,
`mise run check` must pass. Read what the top of this plan names.

### Task 2: Experiments

The four above, with a throwaway worker. Done when each has a written finding.

### Task 3: The check

`Notifier` as an interface with its fake, `ReminderCheck` and its tests. No Android yet
beyond what the test needs.

### Task 4: Notifications

The real `Notifier`, channels, icon, tap intents, `MainActivity`'s handling of the Log
intent, and their tests.

### Task 5: The job

`ReminderWorker`, `ReminderScheduler`, the check on coming to the front, the delete step,
the manifest and `ManifestTest`, and their tests.

### Task 6: Settings

The card's content in the `HEADS_UP` slot, its view model, the permission request, the row
to Android's settings, strings, tests and pictures. Done when `mise run check` passes.

### Task 7: On an emulator

On `tidalwatch-pixel10-api37`, then `tidalwatch-pixel6-api36` (headless, `ANDROID_SERIAL`
set): refuse the permission (sentence shown, switch off), allow it; with two earlier shark
weeks 56 and 28 days ago, and the on-opening check already past or the data put in so
that it has not used the guess, make the job run by Task 2's recipe: one heads-up, and
none on a second real run; check-ins
"During shark week" with a start today and nothing logged: one check-in inside the hours
(set the emulator's clock if needed), tap it with the app closed and with it open: Log on
today; reboot, and make it run again; switch both off: the job is gone
(`adb shell dumpsys jobscheduler`); lock-screen look; the row opens Android's settings.
Screenshots saved under `~/.local/state/swarm/screenshots/<plan ID>/` and posted on the
issue.

### Task 8: Docs, review and merge

- `DESIGN.md` section 7: the first run aims at early afternoon; the switch tells the truth; what was found about the
  lock screen. `android/CONSTRAINTS.md`: the permissions and the findings.
- Run the `swarm:converge` agent, the merge review in `CLAUDE.md`, the security review
  (what a notification holds, the intents, the permissions, that nothing uses the network)
  and the screenshot review.
- `DONE` message: every permission now asked for and why; what ships that is new; the new
  label awaiting the maintainer; differences from the web app; pictures; "check by hand"
  (a real phone over some days, since only a real phone shows when Android runs the job).
