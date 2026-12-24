# Tips from Claude and the stored key

**Linear:** ALI-6797
**Planner:** planner-tidalwatch-1
**Epic:** ALI-6697
**Blocked by:** none
**Model:** opus/high
**Files:**
- android/core/src/main/kotlin/dev/alinanova/tidalwatch/core/tips/**
- android/core/src/main/kotlin/dev/alinanova/tidalwatch/core/repo/**
- android/core/src/test/**
- android/core/src/testFixtures/**
- android/app/src/main/kotlin/dev/alinanova/tidalwatch/tips/**
- android/app/src/main/kotlin/dev/alinanova/tidalwatch/keys/**
- android/app/src/main/kotlin/dev/alinanova/tidalwatch/ui/home/**
- android/app/src/main/kotlin/dev/alinanova/tidalwatch/ui/settings/**
- android/app/src/main/kotlin/dev/alinanova/tidalwatch/ui/shell/**
- android/app/src/main/kotlin/dev/alinanova/tidalwatch/ui/common/**
- android/app/src/main/kotlin/dev/alinanova/tidalwatch/TidalWatchApp.kt
- android/tools/golden/**
- android/app/src/main/kotlin/dev/alinanova/tidalwatch/di/**
- android/app/src/main/kotlin/dev/alinanova/tidalwatch/MainActivity.kt
- android/app/src/main/AndroidManifest.xml
- android/app/src/main/res/**
- android/app/src/test/**
- android/app/build.gradle.kts
- android/app/dependencies/**
- android/gradle/libs.versions.toml
- android/CONSTRAINTS.md
- DESIGN.md

Spec: `docs/specs/2026-12-23-android-architecture-and-quality.md`; plan 11 of its section 6.
Rules: `DESIGN.md` sections 8 and 9, `HANDOFF.md` sections 2 (point 4 above all), 3, 9 and
10 ("Key storage", "Claude API"), `android/CONSTRAINTS.md`. Behaviour and words come from
`index.html`: `requestTips`, `getTips`, `shownTips`, `maybeAutoTips`, the Tips card in
`renderHome`, and the "Tips from Claude (optional)" card, `akSave`, `akDel`, `at` and `md` in
`renderSettings`. `TIPS_SYSTEM` and `buildSummary` are already in `:core` under golden tests.
Read the "Done notes" on ALI-6759 (Settings slots, delete steps) and ALI-6783 first. For
anything about Anthropic's API, read the current documentation (the `claude-api` skill or
https://platform.claude.com/docs); never write an API detail from memory. Never edit the
web app files.

## Goal

A user who saves an Anthropic API key gets the Tips card on Home: "Get tips", "More tips",
"Include my notes", and, if switched on, tips once a day when the app is opened. Settings
gains the "Tips from Claude (optional)" card. The key is kept encrypted with a key that
never leaves the phone, is never shown again, and is in no backup. This is the only place
the app uses the internet, and it talks to `api.anthropic.com` and nothing else.

Not in this plan: anything that needs the lock (with a lock, tips on opening wait for the
unlock: the lock plan wires that). No real Anthropic key is used anywhere in this plan.

## Decisions

| Topic | Decision | Why |
|---|---|---|
| What is sent | Exactly what `requestTips` sends: the model the user chose, the same token limit and low effort setting, `TIPS_SYSTEM` as the system text, and one user message: `buildSummary`, plus, for "More tips", the web app's "Tips already given today…" lines and the tips shown. Not the web app's browser-only header. Check each field against the current documentation and `HANDOFF.md` section 10; if the documentation says a field has changed, stop and tell the planner | Word for word; and the handoff says not to trust memory |
| The message text | `:core` gains `tipsRequestText(summary, alreadyGiven)`, with a golden case from the web app's own code: the generator in `android/tools/golden` runs the web app's `requestTips` with a stand-in for `fetch` and records the body it would send | ALI-6722's note: the suffix was left for this plan |
| The library | Experiment 1 decides between Anthropic's Java library and a plain HTTPS request, by the written test below. Either way one small interface, `TipsClient`, hides it | `DESIGN.md` section 8 and `HANDOFF.md` section 10 already agree to the library "if it runs well on Android" |
| Answers | As `requestTips`: a wrong key, busy, any other error status, Claude declining (check the stop reason before reading), an empty answer, and a failed connection each give the web app's sentence. Text parts are joined and trimmed; shown as plain text, never as markup | `HANDOFF.md` section 10 |
| "More tips" | New tips are added under the ones showing, with an empty line between; a failure leaves the earlier tips showing with the sentence under them | `getTips` |
| Today's tips | Kept with their date and shown again until the day ends. Kept in their own small file, not in the settings and not in any backup | `shownTips`; the web app leaves saved tips out of backups |
| Tips on opening | When the app comes to the front (and is not locked): if the switch is on, a key is saved and there was no automatic attempt today (tips fetched by a tap do not count), mark today first, then ask once. On failure: "Today's tips could not be fetched. You can tap Get tips to try again." Only if connecting failed before any byte was sent (`NotSent`) is today unmarked and "Today's tips will wait until you are online." shown. A connection that drops or times out after sending is `Failed`, and today stays marked. Never from the background job | `maybeAutoTips`. Failing to connect needs no network-state permission and sends nothing; after anything was sent, a second automatic request the same day would break `HANDOFF.md` section 2, point 4 |
| One tap, one request, one host | No retries of any kind (a library's own retries set to none), redirects not followed, and the body sent in a way that cannot be silently sent again. The `User-Agent` is a constant that names the app and nothing about the phone | A redirect could carry the key to another host; Android's default `User-Agent` names the phone model |
| The key | `ApiKeyStore` (interface in `:core`'s `repo`): `hasKey: Flow<Boolean>`, `save(text)`, `remove()`. Reading is a separate interface, `ApiKeyReader`, that `ui` is never given. Real one in `keys`: AES-GCM with a key made in the Android Keystore (not exportable, no user authentication here), the result in a file in the app's no-backup folder | `HANDOFF.md` sections 3 and 10. The no-backup folder is left out of the phone's backup by Android itself |
| Saving and removing | "Save key" trims and ignores an empty field; after saving the field is empty and its hint says "Key saved (hidden)". "Remove key" also clears today's tips and their sentence, and switches tips on opening off. It keeps the day of the last automatic attempt, so re-adding a key cannot cause a second one that day | `akSave`, `akDel` |
| A request under way | "Remove key" and "Delete everything" cancel it, and an answer that arrives afterwards is thrown away. Saves of the key and of tips go through the `Writes` queue; delete steps call the stores directly | A request can take over a minute; its late answer must not bring tips back after a delete |
| The key is never seen again | Not in any state object, saved state, log, exception text, `toString`, screenshot, backup or crash. The field is Compose's secure text field with state held by a plain `remember` (not the saveable kind, which would put the text in saved state), takes no autofill, asks the keyboard not to learn from it, and its text is not kept across rotation. The typed key goes to the view model through a function call, never inside an event object, whose `toString` would print it | `HANDOFF.md` row G |
| Phone-bound state | `TipsStore` in `tips`: today's tips with their date, and the day tips on opening last ran. In the no-backup folder. `tipsModel`, `includeNotes` and `tipsOnOpen` stay in `Settings` | ALI-6759: phone-bound values get their own store |
| Home | `HomeScreen` gains one slot between the quick card and the shark fact. The Tips card is there only while a key is saved | `renderHome` |
| Settings | The card fills `SettingsSlot.TIPS`: the web app's explanation, key field, two buttons ("Remove key" disabled without a key), the tips-on-opening switch and its text only while a key is saved, and the model choice with the web app's three labels | `renderSettings` |
| Delete everything | Registers steps: remove the key (and the Keystore key), clear `TipsStore` | The question already promises "your key" |
| A delete cut short (ALI-6783) | Inside the delete's own block in the `Writes` queue, a marker file is written in the no-backup folder before the first step and removed when the run ends, whether every step worked or not: only the process dying leaves it. If it is there when the app first comes to the front, with every step registered and before any reminder job or screen, the delete is run again. Not checked in `onCreate`: starting the app opens no file | A step that merely failed shows the question again, and the user may choose to keep their logs; a marker left then would delete them at the next start | The lock plan will add steps too; settle it once here |
| Where the request may go | The manifest gains the internet permission. Clear-text traffic is off. The host is a constant, and the production constructor refuses anything but https to it; only tests can point the client elsewhere, through a constructor that production code does not use | `HANDOFF.md` section 2, point 4 |
| Time limits | 15 seconds to connect and 90 for the whole answer (an overall deadline that closes the connection, since a read limit only bounds each read and cancelling a coroutine does not interrupt one); a request is not cancelled by leaving Home, and two cannot run at once | The web app has none; a phone needs an end |

## Experiment 1: the library (Task 2)

Try Anthropic's Java library (look up the current version; 3.27.0 on 23 Dec 2026). It is
chosen only if all of these hold; otherwise use `HttpsURLConnection` and write down which
line failed:

1. It builds and runs on the emulator with this project's settings, and so does a build
   shrunk with R8, without keep rules beyond what its documentation gives. The project has
   no release settings yet: use a throwaway shrunk build signed with the debug key, and
   commit none of it (the release plan owns those settings and repeats this check).
2. It adds no permission, no start-up provider and no service to the merged manifest.
3. A request captured from the emulator carries nothing beyond what the web app sends
   except headers that describe the library itself, none of which describes the phone, its
   system or its language; list every header for the maintainer.
   It can be set to no retries, and it tells "could not connect" apart from a failure
   after sending.
4. It contacts no host but the one given.
5. The shrunk APK grows by less than 3 MB over a shrunk build without it.
6. `buildHealth`, the dependency list and Lint stay clean without suppressions.

Write the finding, the header list and the size into `android/CONSTRAINTS.md`.

## Names other plans rely on

| Name | Where | Shape |
|---|---|---|
| `ApiKeyStore`, `ApiKeyReader` | `core.repo`, fakes in test fixtures | As in Decisions |
| `TipsClient` | `...tidalwatch.tips` | `suspend fun ask(key, model, text): TipsAnswer`; `TipsAnswer` is `Tips(text)`, `WrongKey`, `Busy`, `Failed`, `Declined`, `NotSent` |
| `TipsState`, `TipsSentence` | `core.tips` | What the card shows: has key, busy, tips, and which sentence (an enum; the words are string resources). In `:core` because `ui` may not import `tips` |
| `TipsStore` | `...tidalwatch.tips` | As in Decisions |
| `Tips` (the use case) | `...tidalwatch.tips` | `state: Flow<TipsState>`, `get()`, `onOpened()`, handed to `ui` as plain functions and the flow by `di`. The lock plan calls `onOpened()` after unlocking instead of at start |
| `HomeScreen`'s `tips` slot | `ui.home` | `@Composable (() -> Unit)?`, null by default |
| `AppContainer`'s finishing of a cut-short delete | `di` | Runs before the first frame |

## Tests this plan must have

| Test | Proves |
|---|---|
| `tipsRequestText`, golden | Equal to the web app's text, with and without tips already given |
| `TipsClient` against a fake server on the test machine | The request: method, path, each header, the body field by field against a golden file made from the web app's values. Each answer kind from its status or body, including a declined answer with text in it (still `Declined`), several text parts, an answer with no text, a server that trickles bytes past the overall deadline, a closed port (`NotSent`), a connection dropped after the request was read (`Failed`), a body that is not JSON. A redirect, a server error and a dropped connection each produce exactly one request, and the redirect is not followed. The fake is a plain socket server in the test (or a test-only library); nothing of it ships |
| The key never leaks | With a marker key: it is in no log line, no exception message, no `toString` of any state, no saved-state bundle, no file but the encrypted one (and not readable there), not in the backup the backup rules would take |
| `ApiKeyStore`, real | The Android Keystore is not there under Robolectric: the store takes its secret key from a small provider, and the unit tests give it a software key. Save, read, replace, remove; survives a restart; a damaged file or a key the provider no longer has reads as "no key" and does not crash; `hasKey` follows. The real Keystore, with a restart and a deleted Keystore key, is checked on the emulator in Task 7 |
| `Tips` | Get, more (the already-given text is sent), a failure keeps earlier tips; one request at a time; today's tips survive a restart and are gone the next day; tips on opening: once a day, marked first, unmarked only on `NotSent`, still marked after a failure once sent, not counted by tapped tips, not without a key, not when off; removing the key clears the tips and keeps the day; removing the key or deleting everything during a request, in both orders, leaves no tips behind; "Include my notes" changes what is sent |
| Delete everything | The key, the Keystore key, the tips and the day are gone; a delete cut short by the process dying after each step is finished at the next coming to the front, before any screen; a delete whose step merely failed leaves no marker, and logs added afterwards are still there after a restart |
| Home and Settings view models and screens | The card only with a key; button words for the three states; the web app's sentences; the field empties after saving; the model choice is stored |
| Screenshots, with `captureGuarded` | Home with the Tips card: before asking, busy, with tips, with tips and a failure sentence; Settings' card with and without a key; largest font; 360dp. The made-up tips in pictures are plain comfort lines with no never-show word |
| Manifest | The internet permission is on the allow-list with its reason; nothing else is new unless experiment 1 says so |
| Architecture | Only `tips` uses a network class; `ui` sees `ApiKeyStore` and plain functions, never `tips` or `keys` |

## Known traps

- **No real key, ever**: not in a test, a fixture, a commit or the emulator. The made-up key
  is an obvious fake. gitleaks runs on every check.
- **Nothing but the request leaves the phone**: no metrics, no retries in the background, no
  second host. One tap, one request.
- **The summary holds the user's logs.** It is never logged, not even in debug builds, and
  the fake server's recordings stay in memory.
- **Claude's words are shown as plain text.** No links, no markup, no selection actions that
  send text elsewhere.
- **The Keystore can lose a key** (a restored phone, a cleared lock screen on some phones).
  Then the app simply has no key and asks again; it must not crash or loop.
- **The shared entry field** in `ui.common` capitalises sentences and has no secure mode: do
  not reuse it for the key. With a password manager switched on in the emulator, the key
  field must not be offered for saving or filling.
- **The delete marker** must not itself be something a backup carries to a new phone.
- **`Writes`**: a delete step must not wait for a save of its own in that queue (ALI-6783).
- **Wording.** Every sentence is the web app's. The cost text in Settings is copied as it
  is, prices included; the planner has asked the maintainer whether it still holds.

## Build rules

Gradle through mise. **The emulator is one at a time:** before Tasks 2 and 7, ask the
coordinator (`swarm send coordinator "worker-<ID> asks for the emulator"`), and tell it when
it is free.

## Tasks

### Task 1: Refresh against base

`git fetch origin`, merge `origin/main` if it moved, `mise trust`, `mise install`,
`mise run check` must pass. Read what the top of this plan names. If `MainActivity` has no
Settings slots map yet, this plan builds it.

### Task 2: The library experiment

As above, on a throwaway branch of the work. Done when the finding is written.

### Task 3: `:core`

`tipsRequestText` with its golden case, `ApiKeyStore` and its fake.

### Task 4: The key

The real `ApiKeyStore`, the backup rules checked, the leak tests.

### Task 5: The client and the use case

`TipsClient`, `TipsStore`, `Tips`, the manifest, and their tests.

### Task 6: Screens and deleting

The Home slot and card, the Settings card, the delete steps and the cut-short marker,
strings, tests, pictures. Done when `mise run check` passes.

### Task 7: On an emulator

On `tidalwatch-pixel10-api37`, then `tidalwatch-pixel6-api36`, the debug build,
with made-up logs and an obvious fake key: save it (card appears on Home, field empties),
"Get tips" gives "That key is not working. Check it in Settings." (this one request does
reach Anthropic, with made-up data and a key that is refused); in aeroplane mode it gives
the connection sentence; tips on opening shows its waiting sentence offline; rotate while
busy; remove the key (card gone); save again, restart the app (still saved), delete the Keystore
entry or clear it by the recipe found, restart (no key, no crash); with `adb shell run-as` on the debug build, the fake key
is in no file in readable form; `adb logcat` holds neither the key nor the summary.
Screenshots under `~/.local/state/swarm/screenshots/<plan ID>/` and on the issue.

### Task 8: Docs, review and merge

- `DESIGN.md` section 8: which way the request is made and why; where the key and today's
  tips live. `android/CONSTRAINTS.md`: the findings and the new permission.
- Run the `swarm:converge` agent, the merge review in `CLAUDE.md`, the security review
  (the key's whole life, what leaves the phone, logs, backups, the manifest) and the
  screenshot review.
- `DONE` message: the library decision with its evidence; every header sent; what ships
  that is new; the permission; differences from the web app; pictures; and "check by hand":
  a real key on a real phone (real tips, "More tips", a declined answer if it ever
  happens), which no worker can do.
