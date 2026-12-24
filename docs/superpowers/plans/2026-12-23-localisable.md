# Ready for translation

**Linear:** ALI-6809
**Planner:** planner-tidalwatch-1
**Epic:** ALI-6697
**Blocked by:** ALI-6787, ALI-6818, ALI-6826, ALI-6838
**Model:** opus/high
**Files:**
- android/core/src/**
- android/app/src/main/kotlin/dev/alinanova/tidalwatch/ui/**
- android/app/src/main/kotlin/dev/alinanova/tidalwatch/remind/**
- android/app/src/main/kotlin/dev/alinanova/tidalwatch/tips/**
- android/app/src/main/kotlin/dev/alinanova/tidalwatch/di/**
- android/app/src/main/kotlin/dev/alinanova/tidalwatch/words/**
- android/app/src/main/kotlin/dev/alinanova/tidalwatch/TidalWatchApp.kt
- android/app/src/main/kotlin/dev/alinanova/tidalwatch/MainActivity.kt
- android/app/src/main/AndroidManifest.xml
- android/app/src/main/res/**
- android/app/src/debug/**
- android/app/src/test/**
- android/app/build.gradle.kts
- android/tools/golden/**
- android/TRANSLATING.md
- android/CONSTRAINTS.md
- DESIGN.md

The maintainer asked on 23 Dec 2026 that the app be easy to translate. Rules:
`HANDOFF.md` section 2, `android/CONSTRAINTS.md`, `CLAUDE.md` (the web app is a prototype
and a reference). Read the "Done notes" on ALI-6787 (reminders) and ALI-6797 (tips) and the
wording guard's files (`android/app/src/test/kotlin/dev/alinanova/tidalwatch/wording/`)
before the first task.

## Goal

Adding a language becomes: copy one resource folder, translate it, add that language's
never-show words, run the checks. Nothing in Kotlin has to change, nothing the user stored
changes meaning, and the screens hold up with longer words and right-to-left scripts. This
plan adds no translation; English stays the only language shipped.

## Where things stand

- Screen words are in `res/values/strings.xml` already.
- Not translatable today: the built-in symptom, gear and flow words, the shark facts, and
  the heads-up and check-in messages are Kotlin constants in `:core`, and the symptom,
  gear and flow words double as what is stored in the database and in backups.
- `ui/common/Plurals.kt` forces English plural rules, so that a phone set to a language the
  app does not ship still gets correct English. That need stays.
- `ThemeName` and `CheckinMode` carry English labels in `:core`.
- The calendar's week always starts on Monday with fixed letters.
- The wording guard knows English words only.

## Decisions

| Topic | Decision | Why |
|---|---|---|
| Stored words stay as they are | The built-in symptom, gear and flow words in `:core` become keys: what is stored, counted, put in backups and sent in the tips summary. They never change with the language. `:core`'s lists keep their values and are documented as keys | A backup must load on a phone in another language, and patterns must keep counting the same thing |
| Shown words come from resources | `:app` gets one small package, `words`, that turns a key into its text: `symptomLabel(key)`, `gearLabel(key)`, `flowLabel(level)`, `themeLabel(name)`, `checkinLabel(mode)` (the two `label` fields in `:core` go). A built-in key gives its string resource; anything else (the user's own words) is shown as typed. `ui` shows labels and keeps passing keys in events and state | One place, so no screen can show a raw key by mistake |
| A typed word that is a built-in | When the user adds their own symptom or gear and it equals a built-in's label in the current language (ignoring case), the built-in's key is stored, not a second word | Otherwise the same chip appears twice and its counts split |
| Texts with no stored meaning move out of `:core` | The shark facts and the heads-up and check-in messages become string arrays in `:app`'s resources (a message is a title array and a body array of the same length). `:core` keeps the choosing: `factOfDay` and `pick` work on a count and give an index | They are pure words |
| English stays word for word | A test holds the English resources equal to the golden texts made from the prototype, as `:core`'s golden tests did | Moving words must not change one |
| Plurals | The plural form is chosen by the rules of the language the words actually came from, not the phone's: each `values` folder carries a not-translatable string naming its language, and one helper (replacing `englishPlural`) uses that. Every count in a sentence is a plural resource, also where English needs only one form | On a Japanese phone the app shows English, and Android's own choice would give "About 1 days". Keep the existing tests for that case |
| No sentences built in code | A sentence is one resource with numbered places (`%1$s`), never pieces joined in Kotlin, and never a word slotted in that would need grammar ("You logged %1$s recently" stays, with the flow label as it stands; give translators a note on what goes in) | Word order differs |
| Dates and numbers | From the phone's language and region through the platform's formatters, as now. The calendar's first day of the week and its day letters come from the phone's region too; when the app's language has no region, take the region from the phone's own settings. Nothing in the grid's arithmetic may assume Monday (`HistoryStateOf.kt` does today). The read-aloud text for a day uses the platform's list formatter, not ", " | Monday-first was the prototype's habit, not a rule. The History pictures are taken as US English, so they will change to Sunday-first and are re-recorded |
| Right to left | `supportsRtl` on; start and end, not left and right, in every layout; the month arrows and the list's "›" are text characters that mirror by themselves, so no code flips them (the picture proves it); the tide, the fin and the flag stripes do not mirror | Flags and waves are pictures, not text |
| Longer words | Nothing clips or overlaps at 130% text length at the largest font on a 360dp screen: buttons wrap or stack, chips wrap | German and Finnish are longer than English |
| Proof without a translation | The debug build turns on Android's two pseudo-languages (accented and lengthened English; right-to-left English). Screenshot tests draw Home, Log, History, Settings, a sheet and a notification's text in both | Shows clipping, hard-coded text and mirroring with no translator |
| Choosing a language | The app follows the phone. Android's own per-app language setting is switched on by letting the build write the list of shipped languages (it needs `res/resources.properties` naming US English as the default); no language chooser inside the app | Small and simple |
| Notifications | Channel names are resources and are refreshed when the app starts, so they follow a language change. Reminder texts are read from resources when a reminder is shown | Channels keep the name they were made with otherwise |
| Tips | The instructions to Claude and the summary stay in English: they are for Claude. When the language the app's words came from is not English (so only once a translation ships), one line is added to the request asking for the answer in that language, named in English ("Answer in German."). The built-in keys in the summary stay English. Add this to `DESIGN.md` section 8's list of what is sent | Claude follows English instructions in any language; the answer is what the user reads. Going by the app's language, not the phone's, means nothing new about the user is sent today |
| The wording guard, per language | `NEVER_SHOW` becomes a list per language. Every `values-xx` folder must have a list for its language, or the build fails; each folder is scanned with its own list and with the English one. Each language's list says whether its words match as whole words or anywhere in a word, since some languages join words or use no spaces. The pseudo-languages are not scanned: they are made from the English, which is | A translation must not bring back what the English avoids |
| Nothing half translated | Lint already fails the build on a missing translation, a missing plural form and arrays of unequal length: keep those checks as errors and add none of our own. Symbols and the app's name are marked not translatable | A fallback to English mid-sentence is worse than English |
| Notes for translators | Every string has a comment above it: where it shows, what fills its places, and the tone. `android/TRANSLATING.md` says how to add a language and repeats the product rules a translator must keep: "shark week" is the name and is translated as a playful name, never as the usual word; the never-show topics; guesses stay guesses; no guilt | A translator will not read `HANDOFF.md` |

## Names other plans rely on

| Name | Where | Shape |
|---|---|---|
| `symptomLabel`, `gearLabel`, `flowLabel` | `...tidalwatch.words` | Composable and plain (`Context`) forms |
| `SharkFacts`, `ReminderTexts` | `...tidalwatch.words` | Read the arrays; give the count and the text at an index |
| `factOfDay(today, count): Int`, `pick(count, random): Int` | `:core` | Index forms; the list forms go |
| `NEVER_SHOW: Map<language, List<String>>` | `:core` test fixtures | `neverShowHits(text, language)` |
| `captureGuarded` | `:app` tests | Unchanged; pseudo-language pictures use it too |

## Tests this plan must have

| Test | Proves |
|---|---|
| English unchanged | Every built-in label, fact and message in the English resources equals the golden text; every existing picture is unchanged (the calendar may change only where the test's region changes the first day) |
| Keys are stable | A backup written in one language loads in another with the same days, symptoms and gear; counts and patterns are the same; what is stored for a tapped built-in symptom is its key in any language |
| Labels | Every built-in key has a label; a key with no label fails the build; the user's own word is shown as typed, also when it equals a built-in label in another language |
| No raw keys, no hard-coded text | In the accented pseudo-language every text on every pictured screen is accented, read through the semantics as the wording guard does. A word slotted into a sentence is checked by itself too (an accented sentence can hide a raw key inside it). Left out: the user's own words, dates, digits, arrows and other not-translatable strings, emoji, model names and Claude's tips |
| Plurals | With a language that has more forms (Polish or Arabic), 0, 1, 2, 5, 11 and 22 each pick the right form through the helper; and on a phone set to a language the app does not ship, the English forms are right |
| Right to left | Pictures of the four screens: text and rows mirrored, arrows mirrored, tide, fin and stripes not; the calendar runs right to left |
| Longer words | Pictures at the largest font and 360dp in the lengthened pseudo-language: nothing clipped (ask each text node for its layout result and require that it has no visual overflow) |
| Calendar | First day and letters for a Monday-first, a Sunday-first and a Saturday-first region |
| Tips | English phone: the request is as before, byte for byte. Another language: exactly one added line naming it |
| Wording guard | A planted `values-xx` folder with no list fails; with a list, a planted word of that language is caught, as a whole word or inside a word as its list says; the English list still applies to it. Planted in temporary folders, as the guard's own tests do |
| Notifications | Channel names follow a language change after a restart; a reminder shown after the change is in the new language |

## Known traps

- **Do not translate anything, and add no real language folder.** Android ignores resource
  folders under the test source sets, and one under `debug` would ship in the debug build:
  so tests that need another language plant temporary folders (the wording guard's tests
  show how) or load a small fixture kept outside `:app`'s source sets. Prove in Task 2
  that the fixture loads before building on it.
- **`:core` must not learn about resources.** It deals in keys, counts and indexes.
- **The tips summary and the backup hold keys**, never labels.
- **The golden generator** (`android/tools/golden`) still makes the texts; what compares
  them moves from `:core`'s tests to `:app`'s. `:app` cannot see `:core`'s test resources:
  move the golden file for the lists to `:core`'s test fixtures and point the generator
  there.
- **The wording guard's scan of `:core`** (`wording/CoreScan.kt`) names lists that are moving:
  move the scan with them, do not drop it.
- **A user's own symptom that equals a built-in key** is the built-in one (it already is,
  in storage); do not make two.
- **String arrays must keep their order and length** across languages: a fact's index is
  chosen by date. Say so in the translator notes, and test that every language's arrays
  have the English lengths.
- **Pseudo-languages are a debug-build thing.** The release build must not carry them; the
  debug build's language list will show both. Language splits stay off; rewrite the
  comment that explains why.
- **Per-app language** needs the list of languages in the manifest; with one language it
  lists only English, which is fine.
- **Emoji** in the messages stay where they are; mark them for translators as part of the
  text, free to move within the sentence.

## Build rules

Gradle through mise. **The emulator is one at a time:** ask the coordinator before Task 7.

## Tasks

### Task 1: Refresh against base

`git fetch origin`, merge `origin/main` if it moved, `mise trust`, `mise install`,
`mise run check` must pass. Read what the top of this plan names.

### Task 2: Keys and labels

`words`, the label resources, `ui` moved to labels, the stable-keys and label tests.

### Task 3: Facts and messages

The arrays, `:core`'s index forms, Home, reminders and the golden comparison moved.

### Task 4: Plurals, sentences, dates and the calendar

`englishPlural` gone; any joined sentence made one resource; the calendar from the region.

### Task 5: Right to left, longer words and the pseudo-languages

The manifest, the layouts, the debug build's pseudo-languages, the new pictures and tests.

### Task 6: The guard per language, missing translations, translator notes

The wording guard's change, the Lint setting, comments on every string,
`android/TRANSLATING.md`, channel names, the tips line.

### Task 7: On an emulator

On `tidalwatch-pixel10-api37`: switch the phone to each pseudo-language (debug build) and
walk the four screens, a sheet and a reminder; set the app's language from Android's
per-app setting; switch back. Screenshots on the issue.

### Task 8: Docs, review and merge

- `DESIGN.md`: a short "Languages" section (keys and labels, what stays English and why,
  how the guard works per language). `android/CONSTRAINTS.md`: the new gates.
- Run the `swarm:converge` agent, the merge review in `CLAUDE.md` and the screenshot review.
- `DONE` message: how to add a language in five lines; what later plans must do (every new
  word in resources with a translator note; new built-in lists as keys plus labels);
  anything found that could not be made translatable.
