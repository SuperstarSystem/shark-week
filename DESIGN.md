# Tidal Watch for Android: design draft

Status: draft, 22 Dec 2026. Nothing is built yet. Items marked **OPEN** need a decision.

The app is called "Tidal Watch" (it was "Shark Week"). The days themselves are still called "shark week".

This replaces the single-file web app (`index.html` + `sw.js`) with a native Android app,
installed as an APK outside the Play Store. The web app stays in use until the new one is ready.

## 1. What stays the same

The purpose and the rules do not change. They come from `CLAUDE.md` and are the heart of the app.

- Built for one person, on one Pixel phone. Small and simple. A public launch may come someday,
  so nothing should be tied to one person's details.
- It is called "shark week" everywhere. Never "period".
- Log start and end, log flow and symptoms, get a heads-up a few days before the next one.
- Works from the first day with no history, and learns quietly from what is logged.
- Never shown, anywhere, including Claude tips: fertility, ovulation, "fertile window",
  pregnancy, anatomy, "female/women's health", articles or content tabs.
- Data stays on the phone. Only two requests ever leave it, each on the user's own action: the tips
  request (on a tap, or, if the user switches on an optional setting, at most once a day when the app
  is opened) and the list of models for the user's key, which sends the key only. See section 8.
  Backups also take the logs off the phone: a file or folder of the user's choosing, which may be
  with a cloud service, and the phone's own backup. So the "Your data" card says "Your logs stay on
  this phone, apart from backups and what is sent for tips.", not the web app's "Everything stays on
  this phone. Nothing is uploaded." (24 Dec 2026).
- The same four screens and the same wording as today. The styling follows Material Design.

## 2. What gets better

| Today (web app) | New app |
|---|---|
| Data lives in Chrome's storage and can be cleared with Chrome | Data lives in the app's own private storage |
| Reminders depend on Chrome choosing to wake the app | A daily check run by Android itself |
| API key stored as plain text, and included in backup files | Key protected by the phone's key store, never in backups |
| Backups only when remembered | Automatic backups to a folder of the user's choosing |
| One 720-line file, no tests | Separate parts, with tests for the logic and the screens |
| No lock | Optional PIN lock and/or fingerprint/face unlock (Android BiometricPrompt, proven by a key in the Android Keystore): a gate on opening the app, with no data key |

## 3. Building blocks

- **Language:** Kotlin.
- **Screens:** Jetpack Compose with Material 3 (Android's current standard way to build screens).
- **Storage:** Room (Android's database layer over SQLite) for logs, DataStore for settings.
- **Background work:** WorkManager (Android's scheduler for jobs that must survive restarts).
- **Dates:** `java.time.LocalDate`. A date is a calendar day with no time zone, the same idea
  as the `YYYY-MM-DD` strings in the web app.
- **Minimum Android version (decided):** Android 16 (API 36). The user's phone is a Pixel 10
  and the test phone is a Pixel 6, which stops at Android 17. Both run the app. A high minimum
  means less code for old phones.
- **No** analytics, crash reporting, ads, accounts or third-party services of any kind.

### Two parts ("modules")

1. **`core`**: plain Kotlin with no Android in it. Holds the prediction maths, the symptom
   pattern finder, the data shapes, the backup file format, and the text that is sent for tips.
   Because it has no Android in it, it can be built and tested on any computer with Java,
   including this one, with no emulator.
2. **`app`**: the Android part. Screens, database, reminders, key storage, backup files.

The rule: anything that can be decided without touching the phone goes in `core`.

## 4. The data

### Tables (Room)

| Table | What one row is | Columns |
|---|---|---|
| `shark_week` | One logged shark week | `start` (date, the key), `end` (date, may be empty) |
| `day_log` | One logged day | `date` (key), `flow` (none / spotting / light / medium / heavy, may be empty), `note` |
| `day_symptom` | One symptom on one day | `date` and `symptom` (the key), `position` |
| `not_a_start` | A flow day where the user answered "Not yet" | `date` (key) |

Dates are stored as text, `YYYY-MM-DD`, and flow as its word, never as numbers. `position` keeps
a day's symptoms in the order they were given, so that they do not move about on the screen.
There is no table for the user's own symptoms or for gear: they are settings. Built-in symptoms
and gear suggestions stay as fixed lists in `core`, same as today.

A change to one part of a day reads and writes the day in one step (`updateDay`), so two quick
taps cannot lose one.

**The longest note is 10,000 characters** (the maintainer's decision, 23 Dec 2026): Android cannot
read back a row of about 2 MB. The web app has no limit. A character here is a UTF-16 unit, as
`String.length` counts, so an emoji is two or more; a cut never goes through one, also not a joined
one or a flag. `core` applies it to every day that is saved or loaded, and to what a backup file is
written with. The note field stops there: typing stops, and of a paste only what fits goes in. A
note stored longer, from before the limit, is shown whole and stays so until that day is changed;
any change to the day, also a tap on a chip, shortens it, and the first change in the field does so
in sight.

"Delete everything" also clears what the deleted rows left in the file: deleted rows are
overwritten, and the write-ahead log is emptied. Restoring a backup, which replaces everything,
does the same for what was there before.

**A damaged database is set aside, never deleted** (the maintainer's decision). Damaged means that
SQLite calls the file corrupt or not a database; a busy or locked database, one that cannot be
opened, a full disk and a failed read are not damage. Android's own handling would delete it, so the
app opens it with a handler of its own.

- **Where it goes:** `set-aside` in the no-backup folder, with its `-wal` and `-journal` files. One
  set at most: a newer one replaces the whole older one. `-shm` is deleted. When the file's header
  itself is damaged, SQLite may already have dropped the log before the app is told.
- **A move cut short** is finished before the database is opened again, so that a fresh database
  never finds an old log beside it.
- **Files that cannot be moved** stay where they are and no fresh database takes their place. The
  screens wait, with nothing on them, and the app tries again every half minute. The same when the
  note or the mark of the move cannot even be made, as on a full disk. Only the screens wait: what
  is read inside the queue of saves (a tap, a check, a backup, tips) is read once and fails, so
  that "Delete everything", which clears this state, never waits behind it.
- **While the app runs** it goes on with the fresh database. A save that met the damage is lost and
  not made again; a failed save never stops the app. It gets no message of its own: the sentence
  below says what happened, and "out of space" would not be true. A note under way stays in its
  field with the line under it. Loading a backup and "Delete everything" are
  repeated on the fresh database, as they replace everything anyway.
- **The sentence on Home,** above the other cards: "Your logs could not be opened. They have been set
  aside, and you can load a backup in Settings." It stays, also over restarts, until "OK" or until a
  backup has been loaded. Until then no automatic backup is written or removed, so that a history
  that started over does not push out the good ones.
- There is no way in the app to open a set-aside file. "Delete everything" removes it.

### When a save or a read fails

Decided on 23 and 24 Dec 2026 under the maintainer's "go with your recommendations" (open to review
later). The web app has no words for this. The app stays open and says so; nothing is tried in a
loop, and the error is never written anywhere.

- **A save the user asked for:** "That could not be saved. Your phone may be out of space." In a
  snackbar, above the bottom bar and above the keyboard. The screens show what is stored.
- **The note in Log:** the typed text stays in its field, and the same sentence stands under it,
  where "Saved on this phone as you go." was. It goes when a later save of that day's note works.
  It belongs to the day: another day does not show it. Typing on another day lets the unkept text
  go, and so does the process ending; the day then shows what is stored. "Delete everything" and a
  backup that has replaced the logs let it go too, kept or not: it was of the logs that are gone.
  What was typed and not yet saved goes the same way, and the note field, focused or not, takes
  the stored text then (the loaded note, or none after "Delete everything"); typing on starts from
  it, not from the old text, which would be written over the note just loaded.
  When the save fails and that line is not in sight, because the keyboard or the edge of the screen
  covers it, Log has been left, the field shows another day or the screen is gone, the sentence is
  said in the snackbar instead, never both, by the rules below. The snackbar says it once while the
  saves go on failing, not again at each try; after a save that works, another day, or the app
  having been away, it is new again. The page does not scroll by itself. The text still waits in its
  field, with the line, for coming back to that day, unless the screen is gone for good: the text
  has then gone with it.
- **A read of the logs:** "Your logs could not be read just now." A tap that was saved and then
  could not be read back says this, not the one above. The screens go on showing what they had, and
  read again after the next save and when they are next opened. **While there is nothing to show**
  (the logs have not been read since the app started, as with a note too big for one read of the
  database), the tabs are shown all the same, and Home, Log and History each show the sentence
  where their content would be, for as long as the read fails, not only for a few seconds as a
  snackbar (the sentence is not also said as a snackbar then: it would be twice on one screen).
  Settings opens as usual, so that "Load a backup" or "Delete everything" can mend it.
  Both are saves, and a save makes the logs be read again: the content then takes the sentence's
  place at once, with no restart. Opening the app again with the same damage gives the same
  screens and the sentence again, never an empty screen. The tide behind them is the one of an
  empty history until the logs have been read.
- **A damaged database that cannot be moved** is as before: the screens wait and try again, with no
  sentence.
- **One sentence at a time,** the newest. While a sheet or a dialog is in front, the snackbar would
  be hidden behind it, so it waits until that has gone. Nothing that fails while the app is away is
  kept, and nothing is said on the lock screen.
- **Nothing is said** for work nobody asked for (the daily check, the automatic backup). Saving and
  loading a backup, "Delete everything", the tips and the lock keep the words they have. Saving or
  removing the key is a save like any other, and says the sentence for a save.

### Settings (DataStore)

The settings that go in a backup are one JSON file, in the shape of the backup's `settings`
object, and each change is one atomic step. A file that cannot be read (as opposed to a damaged
one, below) is not replaced: see "A read of the settings" below. A damaged file falls back to the defaults, and a reset
writes over it. In it:

- heads-up days (1 to 7, default 3), reminders on/off, the guessed start last reminded about
- check-in mode and the day of the last check-in
- the gear in use, the user's own gear and the user's own symptoms
- the chosen Claude model, "include my notes", tips on open
- the colour theme, and whether the tide background is shown

Values bound to one phone (app lock, backup folder, last backup date, the API key) are not in
this file. Each has a store of its own, added by the plan that needs it. The backup folder's is a small
file in the no-backup folder with the folder's address and name, the day of the last automatic
backup, a mark of what was last written, the day of a write that has begun and not finished, and the
first day written since the folder was chosen. A damaged file reads as no folder.

**A read of the settings.** A file that cannot be read from the disk (an I/O error, not a damaged
file) is never read as the defaults and written back: the store writes nothing over it, so every
change of a setting fails and says the sentence for a save, until a read works. The screens meanwhile
show the usual settings and say once, in a snackbar, "Your settings could not be read just now."
(also when the small file of the automatic backups' folder cannot be read: the card then reads as
off, and is looked at again every second). The settings are read again after the next save and when a
screen next starts to watch them; nothing tries in a loop. Only the screens are given the defaults:
the automatic backup, the reminders' check and the tips request read the settings themselves and
fail rather than work from defaults, so a backup is never written with them in place of the user's.

**The lock and "Hide in recent apps" are not in this file** but in the lock's own (next section), so
a settings file that cannot be read never touches them: a lock that was on stays on, the app stays
locked, and "Hide in recent apps" stays as it was, also at a cold start with nothing yet read from
the settings. A failed read never unlocks or shows the app in recent apps; the lock's own unreadable
file keeps the app locked, as below.

Neither the database nor this file has encryption of its own (the maintainer's decision, 23 Dec 2026):
Android's storage encryption covers the app's files, and the app lock is a gate on opening the app.

### The app lock's store

One plain file, `app-lock`, in the no-backup folder, so it is in no backup and on no other phone. It
holds the PIN's salt, rounds and keyed hash (never the PIN), the two switches, "Hide in recent apps",
and the wrong tries with their wait. Each write goes to a second file that is then moved over the
first. No file means no lock. A file that cannot be read keeps the app locked: the lock screen says
so, nothing is written over the file, it is read again each time the app comes back, and the way out
is to start over.

Beside it are two empty files. `app-lock-was-on`, the mark, is among the files a backup of the phone
takes, and says only that a PIN or fingerprint or face was on: nothing of the PIN. It is written after
the file that sets a lock and removed before the file that switches the lock off, so that a process
that ends between leaves no mark without a lock. A start that finds a lock on and no mark writes it,
and one that finds the mark beside a lock that is off removes it. A mark that cannot be written stops
nothing. `app-lock-not-restored`, in the no-backup folder, is there while Home still has to say that
the logs came back without the lock (section 6).

### The API key

Stored encrypted (AES-GCM) with a key held in the Android Keystore (the phone's protected key store),
in one file in the app's no-backup folder, which Android leaves out of its backups and of moves to a
new phone. It is never written to a backup file and never shown again after saving. On a new phone the
user pastes it in again. If the file is damaged or the Keystore has lost its key, the app has no key and
asks for it again.

### Delete everything

It clears the logs, the settings, the API key with its Keystore key, today's tips and a set-aside
database. It forgets the
backup folder and gives the permission for it back; an automatic backup under way is stopped first,
and the half file of one that was cut short is removed (section 9), with a few seconds for both. The
backup files themselves stay: they are the user's, outside the app. A marker file in
the no-backup folder is there while it runs. If the app is stopped part way, the marker is found the
next time the app comes to the front, and the delete is run again before any screen is shown. A delete
in which a step failed leaves no marker: the question comes back, and the user may decide to keep
their logs.

The app lock goes last, the two empty files beside it, its file and then its two Keystore keys, and
only when every other step worked, also when a delete that was cut short is finished at the next start. If a step failed the lock
stays. From the lock screen the app then stays locked and "Are you sure?" comes again, as it does at
the next start after a cut-short delete that could not be finished.

## 5. Prediction (carried over exactly)

Version 1 predicts exactly as the web app does, so nothing changes for the user on switching.

- Gaps between starts shorter than 15 days or longer than 90 days are ignored as likely mistakes.
- The guess is the last start plus the median gap.
- The range comes from the last 6 gaps, and is always at least 2 days either side.
- Needs two starts before it guesses. Before that: "Not enough info yet."
- A start with no end counts as "active" for up to 10 days.
- Symptom pattern: a symptom logged 1 to 4 days before at least half of past starts, at least twice.
- Flow logged outside any shark week asks "Did shark week start?", offering the first day of
  that run of flow days. "Not yet" is remembered.
- Hints with equal counts go by name, A to Z, not in logging order as in the web app: the database does not keep the order in which days were logged.

**How we prove it matches:** run the existing JavaScript on a set of made-up histories, save
the answers, and make the Kotlin tests check against those same answers.

Improvements to the maths (for example, trusting recent gaps more) are a later, separate step.

## 6. Screens

Same four tabs along the bottom: **Home, Log, History, Settings**. Questions appear as a
sheet sliding up from the bottom, as now. A date field names the year when it is not this year, so
that a day picked in the wrong year does not look right (23 Dec 2026); the status line and the list
on History do not. "Add an earlier one" asks for the next one with "Add" in the same place, so for a
second the next sheet's "Add" does nothing: a double tap would save days nobody gave. Nothing looks
different, and the first sheet's "Add" counts at once (24 Dec 2026).

- **Home:** status line, heads-up banner, "Shark week started / ended", "Log today",
  "Add an earlier one", and the Tips card if a key is saved.
- **Log:** pick a day, flow chips, symptom chips, add your own, a note. Saves as you go.
- **History:** month calendar shaded by flow, with the dashed guess day, and the list of past
  shark weeks. Tap to edit. A day after today is shown but cannot be tapped, because Log cannot
  hold one; the web app lets the tap through. Weeks start on the day the region has, or the one
  chosen in Android's regional preferences, and the date picker agrees; the web app's always start
  on Monday.
- **Settings:** heads-up, a link to Android's notification settings, things I wear or use, Claude tips,
  app lock, backups, delete everything, version. There is no "App updates" card: the app makes no
  network call to look for one (section 10).

Also carried over from the web app (added there in versions 9 to 11, details in section 15):

- **Quick log on Home:** log flow and how it feels without leaving the first screen.
- **Fin splash:** a small animation when something is logged. Respects the phone's
  "reduce motion" setting.
- **Daily shark fact** on Home.
- **Tide background:** faint, calm waves far from shark week, taller and choppier as it gets
  closer, strongest during it. Can be switched off in Settings.
- **Colour themes** chosen in Settings (see Look and feel below).
- **Check-in reminders** (see section 7).
- **No streaks, ever.** Missing days must never feel like failure.

New, small additions:

- **App lock** (optional, off by default): the app's own PIN and/or fingerprint/face unlock (BiometricPrompt), as separate options that can be used alone or together. Changed 22 Dec 2026 from "PIN only" at the user's request.
- **Hide in recent apps** (optional): the app shows blank in the app switcher and blocks screenshots.
- **Home-screen widget:** later, not in version 1.

### App lock (built)

- **The PIN** is 4 to 8 digits, typed on the app's own number pad, twice to set it. Kept: a random
  16-byte salt and a PBKDF2-HMAC-SHA-256 hash of 600,000 rounds (OWASP's count; stored, so it can be
  raised), which is then keyed with an HMAC key in the Android Keystore. A copy of the file is thus no
  help in guessing the PIN elsewhere. That key needs neither authentication nor an unlocked phone.
- **Wrong tries:** 5 bring a wait of 30 seconds, and each further 5 double it, up to 15 minutes. A try
  is written down before the check, so closing the app gives no free one. There is one count for the
  lock screen and Settings. The wait is measured with the time since the phone started and its start
  count, so a changed clock does not shorten it, and after a restart the whole wait starts again. A
  right PIN, or a proven fingerprint or face, clears the count.
- **Could not be checked:** a Keystore failure, or a try that cannot be written down, uses no try and
  says so.
- **Fingerprint or face:** Android's own prompt, strong biometrics only. The prompt's word is not
  enough: a Keystore key that needs that authentication for each use has to work. The key also accepts
  the phone's screen lock, so that a new fingerprint does not make it invalid. The prompt offers the
  screen lock only when no PIN is set, and then has no "Cancel" button. It opens by itself once each
  time the locked app is shown.
- **When a key is gone:**
  - The phone has no screen lock any more: fingerprint or face is switched off with a sentence. A
    PIN still applies; with none, "OK" under the sentence opens the app.
  - The phone has a screen lock but the fingerprint key is invalid or missing: a new key is made and
    the prompt asked.
  - Any other failure: the app stays locked.
  - The PIN's own key is gone: the PIN cannot be checked. The way in is fingerprint or face, if on
    (Settings then takes it for setting a new PIN), or starting over.
- **After a restore** (decided 24 Dec 2026): when the mark of a lock is there and `app-lock` is not at
  all, the app starts locked, with "Your logs were restored. Unlock with your phone's screen lock,
  then set the app lock again in Settings.", a button "Unlock" and "Can't unlock?", and no number
  pad. The prompt is the one a lock of fingerprint or face alone shows: strong biometrics or the screen
  lock, proven by a new key of the Keystore. The prompt has worked with a `Mac` and the screen lock on
  Android 16 and 17 (`android/CONSTRAINTS.md`, "The app lock"), and in the platform's source a key that
  accepts both needs no enrolled fingerprint to be made, so the proof is kept rather than taking the
  prompt's word. It opens by itself; a prompt that fails or
  is closed leaves the app locked. The unlock removes the mark; if that fails, the app is open and
  asks again at its next start. A phone with no screen lock has nothing to ask for: the app opens, and
  Home says "Your logs were restored without the app lock. You can set it again in Settings." until
  "OK" or until a lock is set. So too when the screen lock is removed while it is being asked for.
- **When it locks:** on opening, also after the process was ended, and after more than 1 minute away
  (or when the phone has restarted in between). Time in a screen the app opened itself counts.
- **While locked** only the lock screen is there. Tips on opening, a tapped check-in and the answer of
  a file screen wait for the unlock: tips are not asked for if the app is left first (a stay under 700 ms, which Android does not report as leaving, does not count), and the picked
  file is kept in memory and dropped by "start over". A place to save to or a folder for automatic
  backups is also dropped if the app has locked since its file screen was opened, as it would be used
  without a question, whoever picked it. After the unlock the backup card says "The app locked before
  the backup was saved. Save it again." (until the next thing is done in the card, also if the card
  is only drawn after the answer came), and the file the phone made to save into is removed if it is
  still empty, and left if it holds anything. A backup
  to load is kept, as loading asks first. The daily reminder check and automatic backups
  do not wait.
- **The lock screen** has the default colour theme: the chosen one is in the settings, which are not
  read while the app is locked.
- **Changing** the PIN, or switching it or fingerprint or face off or on, asks for the current PIN or a
  fingerprint or face first, when a lock is on. Switching fingerprint or face on also shows the prompt,
  so that the key is known to work. "Hide in recent apps" asks for nothing. Once that was given for a
  new PIN, leaving the app, however briefly, closes the sheet, also while the PIN is still being
  checked: whoever comes back to it must not choose one. A sheet that nothing was given for stays,
  and starts from its first entry again.
- **What it does not cover:**
  - The app removed and installed again, or moved to a new phone, with the phone's own backup on:
    Android brings the logs back and not the lock. The app then asks for the phone's screen lock (see
    "After a restore"), which is not the app's PIN: whoever knows it gets in. A phone with no screen
    lock opens. The restore itself was not tried with a lock on.
  - Files the user saved, and automatic backups in the chosen folder: plain JSON that any file
    manager can open.

### Recent apps and screenshots

- "Hide in recent apps" or a lock: Android keeps no picture of the app for recent apps
  (`setRecentsScreenshotEnabled`).
- "Hide in recent apps", the lock screen and a PIN sheet in Settings also block screenshots and
  recordings (`FLAG_SECURE`). With a lock on and the switch off, the open app can be captured.
- Seen on Android 16 and 17: opening recent apps straight from the app still shows the running app,
  live, in its card, until the app is left. That is not a picture, and only blocking captures covers
  it: with the switch on, a capture or recording shows the card black.
- The app has no picture-in-picture. In split screen it counts as on the screen for as long as it is
  visible, so it does not lock beside another app. The card of the pair is blank for the app's half,
  and the app locks after more than a minute away, as always.
- With a lock on, the "Select" button of recent apps, which picks text out of a card, does nothing:
  neither on the live card nor on the stored one.

### Look and feel (decided: follow Material Design)

The app uses Android's own design system, Material 3, with its standard parts, not a copy
of the web app's look. The layout and wording stay; the styling becomes Android's.

- Standard parts throughout: bottom navigation bar, cards, filter chips for flow and
  symptoms, the standard bottom sheet, the standard date picker, switches, snackbars. Two touches
  follow the web app: the selected tab is in the accent colour, and cards have a thin line around
  them.
- **Colours:** The user chooses a theme in Settings, as in the web app (see section 15): the
  pride-flag themes and the base ones, each built as a proper Material colour set. "Match my
  wallpaper" (Material You) can be one more choice in the list, not the default. Light and
  dark follow the phone. The dark sets are the web app's own colours, and so is Classic's light
  set, except that its muted and accent colours are slightly darker for readability, so that
  every text pair reaches 4.5 to 1 (muted #5b6f7f to #586b7b, accent #1f7f86 to #1c747b; decided
  23 Dec 2026). Classic dark's snackbar action uses the same accent. The web app has no light look for the other six, so theirs are generated from each theme's
  accent with Material's tonal algorithm; Trans and Non-binary take a second flag colour (pink,
  purple) the same way. The values are constants in `ui.theme`, and a test generates them again.
  Nobody tunes one by hand.
- **Calendar flow shades** are the one exception: they stay fixed (pale to deep red, darker
  is heavier) so they always mean the same thing. Each shade is checked for readable contrast.
- **Shark-week fill on the calendar** is the theme's primary colour, unless that is within 30
  (CIE76 delta E) of a flow shade, as a red wallpaper's is, or under 3 to 1 against the day and
  card behind it. Then it, and the border it gives a shaded day, come from the first of tertiary,
  secondary, their containers and the inverse surface that is 30 or more from every shade and 3 to
  1 on the card; failing that the one with 3 to 1 that is farthest from the shades (dark red: the
  tertiary, 26 away). The border cannot be 3 to 1 against every shade, which run from pale to deep,
  so against them it has the colour distance. Each role's own "on" colour is used for the number.
  The shades stay fixed. Decided by the maintainer on 23 Dec 2026, written 24 Dec 2026
  (`sharkWeekColors` in `ui.theme`).
- Standard Material text sizes, which also respect the phone's font-size setting.
- Draws edge to edge and supports the back gesture preview, as current Android expects.
- No navigation library: the app's shell remembers the selected tab, and Log its day. Back goes to
  Home from another tab, and leaves the app from Home. Four tabs do not need more.
- The heads-up banner keeps one message for the whole day, chosen from the date. The web app picks a
  new one each time the screen is drawn.
- Touch targets stay large (at least 48dp), matching the web app's big buttons.
- In a right to left language the screens mirror. Pictures do not: the tide, the fin and its swim,
  the flag stripe and the theme cards' preview colours. The app's number pad keeps 1, 2, 3 from left
  to right, as Android's own lock screen does.
- Numbers the app writes are in the digits of the phone's locale, as its dates and plurals are:
  the calendar's days, the day and range on Home, the heads-up days and the number pad.
- Words longer than the English wrap rather than being cut short, also the hint in an empty field.

### Wording guard

Text shown to the user lives in the resource files. A test reads all of them, and also `core`'s
built-in lists, the strings written into the code, the manifest labels and every screen a
screenshot test draws, and fails the build if any word from the never-show list appears. The tips
instructions name words from that list in order to forbid them; a test checks the two against each
other. Each language has a list of its own: see "Languages".

The list (decided 23 Dec 2026) holds more than the words `HANDOFF.md` section 2 spells out, since
that section names topics too: the other words for the usual word, "PMS" among them; the words of
fertility, conceiving and conception among them; gendered words such as "girl" and "lady"; the words
of anatomy, "anatomy" itself among them; and the words of guilt, such as "streak" and "you forgot".
"Cycle" on its own is not on it: it is an ordinary word. Every form is in the list itself.

### Languages (decided 23 Dec 2026)

English is the only language shipped. The app is ready for more: a new one is a translated copy of
the words, its never-show list and a run of the checks, with no change to the code.
`android/TRANSLATING.md` has the steps and the rules a translator must keep.

- **Keys and labels.** The built-in symptoms, gear and flow words are stored in English, whatever the
  language: in the database, in backups and in the summary sent for tips. They are keys. The screens
  show a label for each, from the resources. So a backup loads on a phone in another language, and
  the patterns keep counting the same thing. The user's own words are kept and shown as typed. A typed
  word that is a built-in's label in the language of the moment, in any letter case, is that built-in.
- **Shark facts and reminder messages** are lists in the resources, chosen by place. A reminder is
  read in the language of the moment it is shown. The names of the two kinds of notification follow
  a change of language at the next start of the app.
- **What stays English:** the app's name, the instructions to Claude and the summary (section 8), and
  the keys.
- **Which language:** the app follows the phone, or the choice made for it in Android's own per-app
  setting. There is no chooser in the app.
- **Plurals** go by the language the words are in, not the phone's: a phone in a language that is not
  shipped shows English, and must not say "1 days". Each folder of words names its language.
- **Direction** follows the words, not the phone: a phone in a right to left language that is not
  shipped shows English, laid out left to right.
- **Dates, digits and the first day of the week** come from the phone's language and region. An app
  language with no region takes the phone's.
- **The date picker's words (decided 24 Dec 2026).** Its title, OK and Cancel are the app's own
  strings (`date_picker_title`, `button_ok`, `button_cancel`), not Android's or Material's, so they
  are in the words' language with the rest of the sheet. The dates in it stay in the phone's locale,
  as above. What Material draws inside the picker by itself (the text input mode and its errors, the
  empty headline, descriptions read by a screen reader) still follows the phone's language. The
  headline (the long date) stays Material's. In English at the largest font on a 360dp screen the
  widest date ("Mar 28, 2024") fits with room to spare. In the accented made-up language it is cut
  before the year, because that language's own month names carry padding words no real month has;
  that is not a reason to change the headline. A phone language with a much longer date may clip it
  at the largest font; that is accepted.
- **Never-show words, per language.** A language with no list of its own fails the build. Each folder
  is read with its own list and with the English one.
- **Proof without a translation.** The debug build has Android's two made-up languages: accented,
  lengthened English and right to left English. The screens are pictured in both. The release build
  has neither.

## 7. Reminders

- A check runs about once a day (Android picks the exact moment). It also runs when the app opens,
  for the heads-up only.
- **When it runs (decided 23 Dec 2026):** each run is aimed at 13:00, inside the hours of a check-in
  even if Android holds it back for some hours. WorkManager counts a day from the last run as it
  really happened, so a late run would move every later one, for good, and check-ins would stop once
  the job had moved out of their hours. So each run sets the next one to 13:00 again. The job exists
  only while phone reminders or check-ins are on. No exact alarms. After a change of time zone the
  first run may come at another hour, at night at worst; the one after it is at 13:00 again.
- If the guessed start is within the heads-up days, and no reminder was sent for that guess
  yet, it shows one of the playful messages ("🦈 Fin spotted on the horizon").
- One reminder per guessed date. None while a shark week is active.
- The messages live in one place (today they are copied in two files).
- Asks for notification permission when phone reminders or check-ins are switched on, never at the start.
- **The switches tell the truth (decided 23 Dec 2026):** a setting shows as off while its notifications
  cannot arrive, because the permission is missing or that kind is switched off in Android's settings.
  Looking changes nothing that is stored. Switching one on first stores the other as it is shown, so
  that allowing notifications does not quietly bring back something that looked off. The web app shows
  the stored value.
- A tap on a check-in opens Log on the day of the tap; a tap on a heads-up opens the app as it was.
- **Check-in reminders:** a gentle nudge to log during shark week, and optionally now and
  then outside it, to catch aches and moods before and after. Separate on/off switch, run by
  the same daily check.
- **Two notification kinds** (Android "channels"): "Heads-up" and "Check-ins". Each can be
  silenced, hidden on the lock screen or switched off in Android's own notification settings.
- **Lock screen (decided):** reminder text shows on the lock screen by default, since the
  messages are already discreet. There is no separate switch in the app: a row in Settings
  opens Android's notification settings for the app, which is the one place to change it.
  The app only sets the starting value; after that the phone's settings are in charge. Each
  reminder is itself marked private, so that a phone set to show sensitive content only when
  unlocked keeps its words back too.
  Seen on the emulators for Android 16 and 17: the page of each kind has a "Lock screen" row with
  "Show all notification content" (the start), "Show sensitive content only when unlocked" and "Don't
  show notifications at all". The last one hides the reminder. The row in Settings is called
  "Notification settings".
- **Paired watch (decided 23 Dec 2026):** the app does nothing about it. Android may show a reminder
  on a paired watch as it does for other apps, and the watch's own app has the switch for that.

## 8. Claude tips

- Off unless a key is saved. Sends when "Get tips" is tapped.
- **Tips on open** (optional, off by default): fetch tips automatically when the app is
  opened, at most once a day. Never from the background check.
- Sent: today's date, active or not, the guess and how sure, the last 8 days of flow and
  symptoms, the gear list, and notes only if "Include my notes" is ticked. When the language of the
  app's words is not English (only once a translation ships), one line under the summary asks for the
  answer in it, named in English: "Answer in German." It goes by the app's language, not the phone's.
  The instructions and the summary stay English.
- The instructions to Claude are carried over word for word (never-say list, binder safety,
  when to suggest a doctor).
- **Which model:** the user picks one in Settings from the list that Anthropic gives for their key, by
  Anthropic's own names, newest first. Only models that take the low effort setting of the tips request
  are offered, because another would refuse it.
  - What the list says is not taken on trust: a name is shown on one line and without control or
    formatting characters, and of more than 200 models the first 200 are kept.
  - The choice is kept as a model id. A new install starts with `claude-opus-5-5`
    (`DEFAULT_TIPS_MODEL`). The app never changes the choice by itself: another model can cost more, or
    keep data for longer.
  - The last list is kept in the tips file, which is in no backup, and shown at once; opening the chooser
    fetches a fresh one. A stored choice that is not in the list stays, at the top, marked "(no longer
    listed)". With no list the chooser has the stored choice alone, by its id, and says "The list of
    models could not be loaded." if it was opened and the list did not come.
  - If Anthropic answers that the model does not exist, the Tips card says "That model is no longer
    available. Pick another in Settings."
- **Two kinds of request, and when each is made (decided 23 Dec 2026):**
  - **The tips**: on "Get tips" or "More tips", and once a day on opening the app if that is on.
  - **The list of models**: right after "Save key", and when the model chooser is opened with a key saved.
    It sends the key and nothing about the user. Never at start and never in the background.
- **Saving a key checks it.** If the list is refused for the key, Settings says "That key is not working."
  under the field. The key stays saved, and an unreachable or busy service says nothing: only a clear
  refusal is told. The sentence is the first half of Home's; its other half, "Check it in Settings.", makes
  no sense in Settings.
- **How the requests are made (decided 23 Dec 2026):** through Anthropic's Java library, over a small HTTP
  layer of the app's own on OkHttp. The library's ready-made client can send a request twice and cannot
  say whether anything was sent, and the library adds headers that name the phone's system, processor and
  runtime; the app's layer prevents the first two and takes out those headers. Every header that is sent,
  and what the library adds to the app's size, is in `android/CONSTRAINTS.md`. This replaces the plain
  `HttpsURLConnection` request of the same day.
- The cost sentences in Settings name no model, because the list changes.
- The key goes in `Authorization: Bearer`, the header that Anthropic's documentation names. The web app
  sends `x-api-key`, which the documentation now calls a legacy header. A key for a whole organization,
  rather than one workspace, would also need the workspace named in a header; the app does not support
  those, and shows "Something went wrong. Try again later."
- One tap is one request: no retries, no redirects followed, and a body that cannot be sent again
  unseen. 15 seconds to connect, 90 for the whole answer. The request says "TidalWatch" and nothing
  about the phone.
- Handles: wrong key, busy, offline, and Claude declining to answer, each with a plain message.
- Today's tips are kept with their date and shown again until the day ends, in a small file of their
  own that is in no backup. "More tips" adds to them.
- Tips on open: the day is marked before the request is sent, so that a failure does not cause a
  second one. Only if connecting failed before anything was sent is the mark taken back; the card then
  says that today's tips will wait. If tips from a tap are already showing, the new ones go under them.
- "Remove key" also clears today's tips and switches tips on open off. It keeps the day of the last
  automatic request, so that saving a key again cannot cause a second one that day.
- Removing the key or deleting everything gives up a request under way, and an answer that still
  arrives is thrown away.
- "Remove key" and "Delete everything" also give up a list request under way and clear the kept list.
  Loading a backup leaves the list: it belongs to the key, not to the logs.
- These two are the app's only use of the internet. It talks to `api.anthropic.com` and nothing else.

## 9. Backups and moving over

- **Backup file:** one JSON file with a version number. Contains logs and settings. Never the API key.
- **Shape of the file (version 2):** `"format": "tidal-watch-backup"` and `"version": 2`, then
  `savedOn`, `sharkWeeks` (each `start`, `end`), `days` (each `date`, `flow`, `symptoms`, `note`, in
  date order), `notStart` (dates) and `settings`. Dates are `YYYY-MM-DD`; a missing end or flow is
  `null`. The settings are every one the app has, under the web app's names (`headsUp`, `notify`,
  `lastNotified`, `checkin`, `gear`, `customGear`, `customSymptoms`, `model`, `includeNotes`,
  `autoTips`, `theme`, `tide`) and `lastCheckin`.
- **Telling files apart:** a file with that `format` and a higher version is from a newer app and is
  refused as such. A file with a `starts` list and no `format` is the web app's (version 1). Anything
  else is not a backup: loading replaces everything, so a stray file must not read as an empty one.
- **Reading is forgiving, and says so:** what cannot be read (a date that is not on the calendar, an
  unknown flow word, a setting of the wrong kind) is dropped or set to its default, the rest is
  loaded, and the app is told what and how many. A date is never guessed. A note over the longest
  one (section 4) is shortened and counted.
  - **Counted** (decided 24 Dec 2026 under the maintainer's "go with your recommendations", open to
    review later), since loading replaces everything: a day without its flow word, without some or
    all of its symptoms, or without its note because it is no text; a date in `notStart` that is no
    date; and a day or a shark week listed more than once with entries that differ, of which the
    last is kept. A day of which nothing is left because of such damage counts as a day that was
    left out.
  - **Not counted,** as nothing the app keeps is lost: null or empty text where a value is not
    there; a day with nothing logged; a symptom, a date in `notStart` or an entry listed twice the
    same way; fields and settings the app does not know (the web app's key and lock among them); and
    a `savedOn` that is no date. A name written twice inside one JSON object cannot be seen: the
    parser keeps the last.
- **`model`** is a model id as text. Any id of a sane shape (lower-case letters, digits, dots and
  dashes, 1 to 100 characters) is taken as it is, whether or not this build has heard of it; anything
  else gives the default and is noted. The settings file is read the same way.
- **Automatic:** The user picks a folder once. The app writes a fresh backup there after changes,
  at most once a day, keeping the last few.
  - **Files:** `tidal-watch-auto-<date>.json`, a name of its own, so that a backup saved by hand
    into the same folder is never touched. Only files of exactly that name are written over or
    removed. The newest 5 are kept, counting only those dated from the first day written since the
    folder was chosen: an older file may be all that is left of an earlier install or another phone,
    and is never removed. Choosing the folder already chosen keeps that day; "Turn off", "Delete
    everything" and another folder forget it. A file dated after the day just written (the clock ran
    ahead) counts as the oldest. Nothing is removed when the history just written has no
    shark week and no logged day. Such an empty history is also never written over a file that is
    there: after "Delete everything" or "Turn off", choosing the same folder again the same day
    leaves that day's backup as it was, and nothing is recorded.
  - **Today's file from elsewhere:** unless this install began today's write itself, today's file is
    written over only when it is clearly not a whole backup. A whole one, also from a newer app, one
    that cannot be read and one too big to read are left as they are; nothing is recorded, and the
    next day writes its own.
  - **When:** as the whole app leaves the screen, in the app's own process: no background job and
    no new permission. Today's file is used again if it is there. A write that fails or is cut short
    records nothing and is tried the next time; a half file left by the end of the process is removed
    before it can count among the 5.
  - **A folder that never answers:** a call to a folder's provider cannot be stopped, so a run that
    has not ended after 2 minutes is given up, and the next time the app leaves the screen starts
    a new one instead of waiting for the process to end. The old call may still return later; its
    work is then cancelled, and it records nothing, removes nothing and puts nothing back, as the
    new run may be using the same files. If the provider then still completes the old write, that
    file may briefly hold the older copy of the same day; the next change writes it again. Saving
    by hand never waited on this.
  - **Before the folder is forgotten** ("Delete everything", "Turn off", another folder) that half
    file is looked for too, as its day is forgotten with the folder. Only the file of the day whose
    write did not finish is removed, and only if it is clearly not a whole backup. The app waits a
    few seconds at most; a folder that does not answer or cannot remove the file keeps it, and the
    rest goes on.
  - **What counts as a change:** anything in the logs or settings except the days of the last
    heads-up and check-in, which reminders move by themselves. Otherwise a quiet week would push out
    older backups with copies of the same logs.
  - **A load or "Delete everything"** stops a write under way. Neither waits on a slow provider
    for more than a few seconds, and saving what is logged never does.
  - **Folder gone:** when the permission is no longer held or the folder cannot be listed or named,
    Settings says so. The choice is kept, so that a folder that answers again is used again. No
    notification and no dialog.
  - **Folder refused:** when the permission for a picked folder cannot be kept, or the provider
    gives it no name, the choice before stays and the card says so.
  - **"Turn off" that cannot be kept** (the small file cannot be written) leaves the folder chosen,
    and says the sentence for a save that failed, like any other save.
- **Manual:** "Save a backup" and "Load a backup" as today. A file chosen to be replaced whose
  contents cannot be read is not written to, unless the provider says it is empty.
- **What loading does:** it replaces the logs, then the settings, as one step in the queue of
  saves. The key stays. A tips request under way is given up and the saved tips are removed, as
  both are about other data. If the logs cannot be replaced nothing is changed; if only the
  settings cannot be, the user is told, and nothing is rolled back. If only the saved tips cannot
  be removed, that is not reported: they are not shown or sent again while the app runs, and they
  were only ever for their own day. Of the days of the last heads-up and check-in, the later of the
  phone's and the file's is kept, so that an old file does not send a reminder twice.
- **Moving from the web app:** the new app reads the web app's backup file directly, and
  ignores the key inside it. The user taps "Save a backup" in the old app and "Load a backup" in the new one.
- **Size:** a file over 16 MB is refused, as a backup is held in memory several times over while it
  is read. Ten years with a 1,000-character note every day is under 4 MB. A history beyond the limit
  could still be saved, but not loaded back.
- **Phone backup (decided: on):** the app's data is included in the phone's own Google
  backup, so it survives a lost or replaced phone with no effort. The stored API key, the saved
  tips and the mark of a delete under way are in the no-backup folder, which Android never takes:
  the key cannot be unlocked on a different phone, and the app simply asks for it again. The app lock
  stays behind too, and only an empty mark that one was on goes along (section 6). Set in the
  app:
  - **To the cloud only when encrypted:** `disableIfNoEncryptionCapabilities` on the cloud backup in
    the data extraction rules. Android can encrypt it with the screen lock, so a phone with no screen
    lock has no cloud backup of the app.
  - **Transfer to a new phone stays on:** it goes from phone to phone and needs no encryption.
  - **The app is shut down while it is backed up or restored:** the manifest property
    `android.app.backup.PROPERTY_USE_RESTRICTED_BACKUP_MODE` is true, so that the database and its
    log are copied whole. Without it, from Android 16 the system decides. Google's documentation
    advises against setting it unless needed, and says it may be deprecated one day, when restricted
    mode is removed altogether; the copy must then be made safe in another way.
  - The process then has Android's plain `Application`, so nothing that may run in it counts on
    the app's own.
  - There is no `fullBackupContent`: Android 11 and lower read it, and the app runs on neither.

## 10. Building and installing

- **Where the code lives (decided):** this same GitHub project, SuperstarSystem/tidalwatch
  (renamed from shark-week on 24 Dec 2026), in its own `android/` folder. The web app's files stay at the top level, where GitHub Pages
  serves them, until the web app is retired. The project is public, so the code is public too;
  no data, keys or personal notes ever go in it.
- **The app's permanent ID (decided):** `dev.alinanova.tidalwatch`. It matches the developer
  account that signs and registers the app. It can never change after the first install
  without losing data. Users do not normally see it.
- **Three builds (decided 23 Dec 2026):** `debug` for building the app; `release`, the real app; and
  `preview`, the release build in every setting under its own ID (`dev.alinanova.tidalwatch.preview`)
  and name ("Tidal Watch (preview)"), signed with the development machine's debug key.
  The release key exists, but until the first release the preview is what goes on a phone. It cannot be in the way of the real
  app; the logs move over by a backup. `android/INSTALLING.md` has the steps.
- **Shrunk and silent:** `release` and `preview` are shrunk (about 6 MB instead of 78), cannot be
  debugged, and do not write to Android's system log: the calls to it are taken out of the libraries too.
  A library that writes by another way could still reach it; none was seen to.
  The list of libraries that Google Play reads is left out of the APK.
- **Version numbers:** MAJOR.MINOR.PATCH, set by hand in one place. Android's own number is worked out
  from it (major × 10,000 + minor × 100 + patch), so it only goes up. There is a 0.1.0 alpha before
  1.0 (decided 24 Dec 2026): it is the first release, with the real ID and the release key, so it
  updates in place to every later version and the logs stay. Below 1.0.0 a release is a GitHub
  pre-release titled "Tidal Watch 0.1.0 (alpha)"; from 1.0.0 on it is a normal release. There is no
  `-alpha` in the version or the tag. Obtainium needs "include pre-releases" to see an alpha.
- **A release is a pull request (decided 24 Dec 2026, the maintainer):** merging a pull request into
  the branch `release` is the release, and everything after it is automatic. It is sized to the real
  risks of a two-person project with a handful of phones: a release nobody asked for, a release of
  something that fails its checks, the key leaving GitHub, and a stranger's pull request reaching the
  key. The gate is the maintainer's merge.
  - The branch `release` has a ruleset: a pull request is required (merge commits, no approvals), its
    checks must pass, no force push, no deletion, nobody bypasses it. It is meant to require `check`
    and `preview`, the two jobs of `android.yml`; `preview` is still to be added to it. On a pull
    request into `release`, `check` also runs `:app:checkReleaseVersion`, so a version that was not
    raised is red before the merge.
  - **The checks and the builds are separate jobs (decided 24 Dec 2026, the maintainer):** `check` runs
    `mise run check`, and `preview`, beside it, builds the debug app and the preview. In one job the
    checks left Gradle's memory full, and the builds after them ran past the job's 30 minutes. Only
    `check` saves Gradle's downloads for later runs.
  - The environment `release` holds the four signing secrets and allows deployments only from the
    branch `release`. No reviewers, and administrators cannot bypass it. A stranger's pull request into
    `release` can be opened but not merged (that needs write access), and its runs get no secrets.
  - The release workflow has two jobs. `build` has no secrets and no cache: it checks the version and
    builds the unsigned APK. It runs no checks (decided 24 Dec 2026, the maintainer): the pull
    request's ran on the same code, as `release` only ever receives merges of branches cut from
    `main`. `sign`, in the environment, runs none of the project's
    code: it signs, verifies, refuses any certificate but the release key's (the workflow holds its
    SHA-256), and creates the tag and the GitHub release in one step.
  - The release notes are the text of the pull request, which the maintainer edits into plain words for
    users before merging.
  - `mise run release-pr <version>` opens the pull request, after the checks listed in
    `android/INSTALLING.md`. Sessions prepare the release; the maintainer releases. That sessions never
    merge it, push to `release` or a tag, or touch the secrets is a rule in `CLAUDE.md`, which GitHub
    does not enforce.
- **One JDK, and checksums (24 Dec 2026):** Gradle and every test run on Temurin 21, the one version
  that `mise.toml` installs (Robolectric needs 21 for Android 36); the code is still compiled for Java
  17. `android/gradle/verification-metadata.xml` holds the SHA-256 of every file Gradle downloads,
  plugins and test libraries included, and `mise run verification` rewrites it
  (`android/CONSTRAINTS.md`, "Dependencies").
- The user's phone gets it through Obtainium (an app that installs and updates straight from
  GitHub releases), or by downloading the APK.
- **Signing key:** it exists (made on 24 Dec 2026): RSA 4096, valid until 2054. The maintainer owns it
  and keeps copies, one offline; no session can read it. A copy is stored as a GitHub secret only so
  GitHub can build releases. Losing it means uninstalling to update, which is another reason for automatic backups.
- **Google's developer verification:** Google's page said on 24 Dec 2026 that it is to apply worldwide in
  2027, with no day given, and not to apps installed with `adb`, as the preview is. Plan:
  register a free "limited distribution" account and authorise the user's phone. Check Google's
  own page before the first release.

## 11. Testing

| What | How | Needs a phone or emulator? |
|---|---|---|
| Prediction, patterns, backup format, tips text | Ordinary tests in `core` | No |
| Never-show wording | The wording guard test | No |
| Database | Tests against a pretend Android (Robolectric) | No |
| Screens | Screenshot tests that draw each screen to a picture (Roborazzi) | No |
| Reminders, lock, real feel | By hand on the emulator on the development desktop, then on the Pixel | Yes |

Most checking needs no phone, so work can be verified wherever it happens.

## 12. Where the work happens

- **This machine:** has Java, but no Android tools. Good for the design and for `core`.
- **The development desktop:** has the Android tools and emulators. The `app` part is built there.

## 13. Order of work

1. Fix the web app's backup so it stops including the API key. (Small, independent.)
2. `core`: data shapes, prediction, patterns, backup format, with tests matched to the web app.
3. Project skeleton, database, settings.
4. The four screens, with screenshot tests and the wording guard. Includes themes, quick
   log, the tide background, the fin splash and the daily shark fact.
5. Reminders: heads-up and check-in.
6. Tips and key storage.
7. Backups: manual, automatic, and loading the web app's file.
8. Release pipeline, signing, Obtainium.
9. The user moves over. The web app is retired once the new one has been trusted for a while.

## 14. Open decisions, in one place

1. Anything the user wants added or dropped while everything is being rebuilt anyway.

Decided so far: Kotlin + Compose; follow Material Design; code lives in this GitHub project;
minimum Android 16; phone backup on; app ID `dev.alinanova.tidalwatch`; lock-screen reminder text on, controlled through Android's own notification settings;
app lock optional, PIN and/or biometric (changed from PIN only on 22 Dec 2026), a gate with no
encryption of its own; a forgotten PIN cannot be recovered, and the way back is to delete everything
and start over, then load a backup; optional tips on open, once a day; the name is "Tidal Watch"
(before any public launch, check app stores for another tracker using the name).

## 15. Look and feel preferences from the app's user (from the web-app chat, 22 Dec 2026)

Things the user has said or chosen. These should shape the Android look, and may override the
wallpaper-colour proposal in section 6.

- Wants it a bit fancy and fun, to encourage using it. Asked for colour theme choices.
- Themes asked for: pride-flag themes (transgender, non-binary, agender, each with a thin flag
  stripe under the title) plus base ones (blue/ocean, purple, and a couple of others: classic
  navy-teal and kelp green were added). Web app values are in index.html `html[data-theme=...]`.
- Flow shading: likes Clue's "darker red = heavier flow" calendar at a glance. Keep fixed
  pale-to-deep reds in every theme.
- Likes playful shark/sea wording: heads-up messages like "🦈 Sharks are in the water",
  "🌊 The tide is turning".
- Being added (web app v9): quick log on Home, a small fin-splash animation when logging,
  a daily shark fact, and check-in reminders (during shark week, and optionally now and then
  outside it, to catch aches and moods before/after). No streaks: missing days must never feel
  like failure.
- Not yet seen on a real screen: the themes. Ask the user which one they actually use.
- Asked for a "tidal wave" background: calm, faint waves far from shark week, taller and
  choppier as it gets closer, strongest during it (web app v10, `tideLevel` in index.html).
  Can be switched off in Settings.
- Renamed (web app v11): the name people see is "Tidal Watch", and the project/GitHub name is "Tidalwatch".
  Days are still called "shark week". The repository was renamed to SuperstarSystem/tidalwatch on 24 Dec 2026, and the web app is now at
  https://superstarsystem.github.io/tidalwatch/.
  They may want to launch it publicly someday. Check the name against TIDAL (the music app) first.
- App lock: wants it optional (off by default). Earlier the user chose PIN only, with no biometrics. **Changed (22 Dec 2026):**
  after the maintainer pointed out that Android's biometric lock keeps data encrypted, the user wants **fingerprint/face unlock as a
  separate option** too (on its own or together with the PIN). Web app v15 adds it with WebAuthn. That version only opens the app and does not encrypt the data.
  The web app has it from v13.
- Tips on open: wants an optional (off by default) setting to fetch Claude tips automatically when
  the app opens, at most once a day. The web app has it from v13. Everything else is still sent only on a tap.
- How the web app (v13) handles the lock, for the Android app to match:
  - The PIN is 4 to 8 digits. Only a random 16-byte salt and a PBKDF2-SHA-256 hash (150,000 rounds) are stored, never the PIN itself.
  - The app locks on open and after more than 1 minute in the background.
  - After 5 wrong tries there is a 30-second wait, and reopening the app does not skip it.
  - Forgotten PIN: it cannot be recovered. "Forgot PIN?" explains this and offers "Delete everything and start over" (confirmed twice). The app then opens empty, and the user can load a backup.
  - Backups never contain the lock settings, the API key or saved tips. Loading a backup keeps the phone's current lock.
  - The lock does not encrypt the data, and the app says so.
  - Android differs: 600,000 rounds, the hash keyed with a key of the phone, and a wait that grows
    (section 6).
- Sentences of the lock that its plan did not give, in the app's words (the maintainer may reword
  them): "Change PIN"; "Enter your current PIN" / "It is asked for before the lock is changed.";
  "Choose a PIN" / "Type 4 to 8 digits, then tap OK."; "Type it again" / "The same digits once more,
  then tap OK."; "The app shows blank in recent apps, and screenshots are blocked."; "With the lock
  on, the app already shows blank in recent apps. This also blocks screenshots."; "The lock could not
  be read, so the app stays locked."; "You can also open the app with your fingerprint or face and
  set a new PIN in Settings."; read aloud, "3 digits typed".
