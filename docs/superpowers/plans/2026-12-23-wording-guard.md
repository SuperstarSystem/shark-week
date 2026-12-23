# Wording guard

**Linear:** ALI-6776
**Planner:** planner-tidalwatch-1
**Epic:** ALI-6697
**Blocked by:** ALI-6759
**Model:** sonnet/high
**Files:**
- android/core/src/testFixtures/kotlin/dev/alinanova/tidalwatch/core/wording/**
- android/core/src/test/kotlin/dev/alinanova/tidalwatch/core/wording/**
- android/app/src/test/kotlin/dev/alinanova/tidalwatch/arch/**
- android/app/src/test/kotlin/dev/alinanova/tidalwatch/wording/**
- android/app/src/test/kotlin/dev/alinanova/tidalwatch/ui/**
- android/CONSTRAINTS.md
- DESIGN.md
- docs/specs/2026-12-23-android-architecture-and-quality.md

Spec: `docs/specs/2026-12-23-android-architecture-and-quality.md` section 4, the "Wording"
row; plan 9 of its section 6. Rules: `HANDOFF.md` section 2 (points 2, 3 and 5) and
section 9, `DESIGN.md` "Wording guard". Read `TIPS_SYSTEM` in `:core` too: it names the same
words on purpose.

## Goal

A build fails when a never-show word reaches anything the app can show: a string resource,
a built-in list in `:core`, a notification text, a string written straight into the code,
or the text on any screen that a screenshot test draws. The list of words lives in one
place, and later plans (reminders, tips, release) get their texts covered by adding one
line, not by writing another guard.

Not in this plan: checking what Claude answers at run time (the tips plan decides that,
and can use the same checker); store text (the release plan adds its folder to the guard).

## Decisions

| Topic | Decision | Why |
|---|---|---|
| Where the list lives | `core.wording`, in `:core`'s test fixtures (which `:app`'s tests already use): `NEVER_SHOW` and `neverShowHits(text): List<String>` | One list for tests in both modules, not shipped, and not itself a text the guard has to skip. If the tips plan wants it at run time, it moves it to main code then |
| How a word matches | Whole words, any letter case, after folding accents and look-alike quote marks; a phrase matches across any run of spaces or line breaks. "periodic" does not match "period". Every form is written out in the list ("pregnancies" is its own entry): no rule adds endings | No false alarms from longer words; no escape by capital letters |
| The list | The table below: only the words that `HANDOFF.md` section 2 and `TIPS_SYSTEM` themselves name, with their plain grammatical forms. Wider words (other words for the same things, more of anatomy, words of guilt) are a product decision: the planner has put them to the maintainer in a `Needs decision` issue, named on this plan's Linear issue. Do not add any here | Section 2 names topics ("anatomy"); which further words stand for them is the maintainer's call, and adding one later is a one-line change |
| The one exemption | `TIPS_SYSTEM` is not scanned, because it must name the words to forbid them. Instead a test requires that it still tells Claude to say "shark week" and holds exactly the words in the table's third column, spelled as there | `DESIGN.md`: "The tips instructions carry the same list" |
| No other exemption | No allow-list, no per-string escape. If a real need appears, stop and ask the planner | An escape hatch is how a guard dies |
| What is scanned | (1) every value in every `res/values*/strings.xml` and any other resource file with text (arrays, plurals, each quantity); (2) every built-in text in `:core`: `DEFAULT_SYMPTOMS`, `GEAR_SUGGESTIONS`, `SHARK_FACTS`, `HEADS_UP`, `CHECKIN_SHARK`, `CHECKIN_OTHER`, the flow words, and whatever `buildSummary` writes itself (not the user's own words in it); (3) every string literal in the Kotlin sources of both modules that are not tests (every source set, a future `debug` or `release` one too), except the `TIPS_SYSTEM` declaration itself; (4) the text of every node on every screen a screenshot test draws; (5) the labels in every Android manifest that is not a test's. Scans 1 and 5 likewise cover every source set |
| Escapes | Before matching, text from XML and Kotlin is decoded (`\n`, `\t`, `\uXXXX`, XML entities), and string literals joined with `+` are read as one text | In raw text "\nword" reads as "nword" and would slip past a whole-word match | Notifications, sheets and screens all get their words from 1 to 3; 4 catches what is put together at run time |
| New texts are covered by default | 1 and 3 find files by walking the source folders, not from a list of names. 2 is a Konsist test in `:app`: every public top-level property in `:core`'s main code typed `List<String>` or `List<Message>` must be named in the scan, and a public top-level property with no written type fails (so a new list cannot hide behind an inferred type). Scan 2 also reads any label text on `:core`'s enums (`FlowLevel`, `ThemeName`, `CheckinMode`, `TipsModel`) | A guard that must be told about each new text will be forgotten |
| The user's own words | Never scanned, never blocked: custom symptoms, gear and notes are the user's | The rule is about what the app says |
| Screens | One helper on the compose test rule, `captureGuarded(name, node = null)`, replaces the direct capture call in every screenshot test. It reads every semantics root through the rule (dialogs and sheets are their own roots), merged and unmerged: text, editable text, content description, state description, pane title, error, and the labels of click and custom actions. It runs the guard, then captures `node ?: onRoot()` exactly as the test did before, so no picture changes. A test fails the build if anything but the helper calls Roborazzi's capture functions (`captureToImage`, which other tests use, is not one of them) | So no screen can be drawn without being read |
| The message on failure | Names the word, the place (file and string name, or list and index, or screenshot name) and the rule (`HANDOFF.md` section 2). It never suggests a softer word | The fix is the maintainer's wording, not the worker's |

## The list

| Group | Words, every form written out | Third column: in `TIPS_SYSTEM` |
|---|---|---|
| The usual word | period, periods, period's | none ("shark week" is required instead) |
| Fertility | fertility, fertile, fertile window, ovulation, ovulate, ovulates, ovulated, ovulating | fertility, ovulation |
| Pregnancy | pregnancy, pregnancies, pregnant | pregnancy |
| Gendered | female, females, woman, women, woman's, women's, women's health | women, female |
| Anatomy | uterus, uteruses, vagina, vaginas, breast, breasts | uterus, vagina, breasts |

"chest" is not listed: `TIPS_SYSTEM` tells Claude to use it.

## Names other plans rely on

| Name | Where | Shape |
|---|---|---|
| `NEVER_SHOW`, `neverShowHits(text)` | `core.wording` | Returns the listed words found, empty when clean |
| `captureGuarded(name, node)` | `:app` tests, beside `SCREENSHOT_OPTIONS` | As in Decisions. Every later screenshot test uses it |
| `guardedTextRoots` | `:app` test `wording` | The folders of plain text files the guard also walks (empty now; the release plan adds the store text folder, and must declare it as an input of the test task so a change there reruns the test) |

## Tests this plan must have

| Test | Proves |
|---|---|
| The checker | Each listed word is found alone, capitalised, in upper case, with punctuation around it, with a curly apostrophe, and split over a line break for phrases; longer words that merely contain a listed one ("periodic") are not found; an empty text is clean |
| The guard is alive | For each scan (1 to 5), a planted bad text is caught: feed the scanner a made-up resource file, list, source file, manifest and composable holding a listed word, and require a failure naming it. Also planted: a word behind `\n`, behind a `\u` escape, split over two literals joined with `+`, in a state description and in an action label. A guard that cannot fail is not a guard |
| The real texts | All five scans pass on the code as it is |
| `TIPS_SYSTEM` | Holds "shark week" and every word marked "in the instructions"; is skipped by scan 3 by its name, and nothing else is |
| Coverage of `:core` lists | A new public text list in `:core` that the test does not name fails |
| Screenshot tests | None calls the capture function directly |

## Known traps

- **This plan's own files hold the words**, in one source file and its test. That is the
  point, and the repository's `HANDOFF.md` already lists them. Keep them out of everything
  else: plan text, commit messages, issue comments and test names say "a never-show word".
- **Scan 3 skips one thing:** the `TIPS_SYSTEM` declaration, not the rest of its file. Tests
  and test fixtures are not scanned: they hold the list and the planted words.
- **String templates and raw strings.** Konsist does not hand over string literals. Reuse the
  reader of comments and literals that the architecture test in `arch` already has (make
  it shareable; do not write a second one), and write down what this scan cannot see, as
  `android/CONSTRAINTS.md` does for the architecture rules.
- **Do not reword anything.** If the guard finds a hit in the app as it is, stop and tell
  the planner: it is a product finding.
- **Semantics text** can hold the user's made-up data in pictures (custom symptoms in test
  data). Test data must itself be clean; that is already the rule for pictures.

## Build rules

No emulator. Gradle through mise.

## Tasks

### Task 1: Refresh against base

`git fetch origin`, merge `origin/main` if it moved, `mise trust`, `mise install`,
`mise run check` must pass.

### Task 2: The list and the checker

`core.wording` and its tests.

### Task 3: Scans of resources, lists, sources and the manifest

Scans 1, 2, 3 and 5, each with its planted-text test, and the `TIPS_SYSTEM` test.

### Task 4: Screens

`captureGuarded`, every screenshot test moved to it, the test that none bypasses it. No
picture may change: `mise run check` verifies them.

### Task 5: Docs, review and merge

- `android/CONSTRAINTS.md`: the wording guard as a gate, how a new text gets covered, and
  what it cannot see. `DESIGN.md` "Wording guard": texts live in the resource file and in
  `:core`'s lists, and all are read; the guard's list and the one in the tips instructions
  are checked against each other. The spec's gates table: the row as built.
- Run the `swarm:converge` agent and the merge review in `CLAUDE.md`.
- `DONE` message: the list as built; what later plans
  must do (use `captureGuarded`, add roots); anything found.
