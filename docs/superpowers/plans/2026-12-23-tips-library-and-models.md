# Tips through Anthropic's Java library, and the list of models

**Linear:** ALI-6818
**Planner:** planner-tidalwatch-1
**Epic:** ALI-6697
**Blocked by:** ALI-6787, ALI-6826
**Model:** opus/high
**Files:**
- android/core/src/main/kotlin/dev/alinanova/tidalwatch/core/model/**
- android/core/src/main/kotlin/dev/alinanova/tidalwatch/core/tips/**
- android/core/src/main/kotlin/dev/alinanova/tidalwatch/core/backup/**
- android/core/src/test/**
- android/core/src/testFixtures/**
- android/app/src/main/kotlin/dev/alinanova/tidalwatch/tips/**
- android/app/src/main/kotlin/dev/alinanova/tidalwatch/ui/settings/**
- android/app/src/main/kotlin/dev/alinanova/tidalwatch/ui/home/**
- android/app/src/main/kotlin/dev/alinanova/tidalwatch/ui/common/**
- android/app/src/main/kotlin/dev/alinanova/tidalwatch/di/**
- android/app/src/main/kotlin/dev/alinanova/tidalwatch/data/**
- android/app/src/main/res/**
- android/app/src/test/**
- android/app/build.gradle.kts
- android/app/dependencies/**
- android/app/proguard-rules.pro
- android/gradle/libs.versions.toml
- android/tools/golden/**
- android/CONSTRAINTS.md
- DESIGN.md

The maintainer decided on 23 Dec 2026: use Anthropic's Java library for tips after all, and
use its model list request so the app offers the models that exist instead of three names
fixed in the code. This plan replaces the plain HTTPS client that ALI-6797 merged. Read
that plan (`docs/superpowers/plans/2026-12-23-tips-and-key.md`), its notes on the library
in the comments of ALI-6797 (headers seen, the shrinker rule, retries, redirects),
`android/CONSTRAINTS.md` ("Why these tools" on tips, and the table of headers), and the
merged `tips` package before the first task. For every fact about the library or the API,
read the current documentation (the `claude-api` skill or
https://platform.claude.com/docs, including "List Models" under the Java API reference);
never write one from memory. `CLAUDE.md`: the web app is a prototype and a reference.

## Goal

Tips are asked through `com.anthropic:anthropic-java`, with every promise ALI-6797 made
still kept and still tested. The model chooser in Settings shows the models Anthropic
lists for the user's key, by their own names, newest first. The app still talks only to
`api.anthropic.com`, and still only when the user does something: asks for tips (or has
switched on tips when opening), saves a key, or opens the model chooser.

## Decisions

| Topic | Decision | Why |
|---|---|---|
| The library | Anthropic's Java library, newest stable (3.27.0 on 23 Dec 2026): declare the parts used directly (its core, and OkHttp), as `buildHealth` will ask, not only the umbrella artifact. `HttpTipsClient` and its helpers are deleted, not kept beside it | The maintainer's decision. It ships about 25 more libraries and about 2.4 MB (ALI-6797's measurement); list them in `DONE` |
| Behind the same door | The new client implements `TipsClient` as it is; `Tips`, the screens and the stores do not change for the switch | ALI-6797 built it for this |
| The HTTP layer is ours | The library's ready-made OkHttp client cannot keep ALI-6797's promises: OkHttp itself sends again on a 503 with `Retry-After: 0` even with the library's retries at none, and nothing in it tells "could not connect" from "failed after sending". So the app supplies its own small implementation of the library's HTTP client interface over OkHttp, handed in through the library's client options. It has an event listener that notes when sending began, hides `Retry-After` from OkHttp so OkHttp never resends, follows no redirects, and limits an answer to 1 MB while reading the stream | Found by running the library (plan review, 23 Dec 2026). Check each point again against the version used |
| What must stay true | One user action, at most one request: the library's retries set to none, redirects not followed, nothing sent again by itself. `NotSent` only when nothing left the phone; a failure after sending is `Failed`. The overall deadline. `Declined` checked before the text is read. The key in no log, exception text or `toString`. `HttpTipsClientTest` and `HttpTipsClientTimingTest` stay, pointed at the new client, with their meaning unchanged. Only two things in them are rewritten: the expected headers (see the next row), and the body, which is compared as parsed JSON as now. The library's logging is set to off and its OpenTelemetry use to none where the client is built, and a test holds both | ALI-6797's promises |
| Headers that describe the phone | Removed in the app's HTTP layer, below everything the library adds: the `X-Stainless-` headers naming the system, its version, the processor and the runtime. The library's other headers (its language, package and Kotlin versions, retry count and timeouts) and OkHttp's two (`Accept-Encoding`, `Connection`) stay. The `User-Agent` is the constant ALI-6797 set. What remains is listed, header by header, in `android/CONSTRAINTS.md` and held by the header test | "Private by default". The maintainer accepted the library; nothing requires the phone's details to go with it, and ALI-6797 showed the interceptor works |
| Nothing else from the library | No telemetry, no tracing exporter, no logging of requests. If the library has a switch for any of these, it is off; say what was checked | It brings OpenTelemetry's API as a dependency |
| The model list | `ModelsClient` in `tips`: one request to the library's model list, with the user's key. It sends the key and nothing about the user. Asked for at two moments only: right after "Save key", and when the user opens the model chooser with a key saved (with no key the chooser makes no request). Never at start, never in the background. One request asking for the largest page the API allows; a further page only if the answer says there is more. "Remove key" and "Delete everything" abandon a list request under way and clear the kept list | The maintainer asked for it. `HANDOFF.md` section 2, point 4 allowed one kind of request; `DESIGN.md` section 8 now names two, both to the same host, both on the user's action |
| Saving a key checks it | The list request after "Save key" tells at once whether the key works: a refused key shows the wrong-key sentence under the field, and the key stays saved (the user may be offline or the service busy; only a clear refusal says "not working") | A free benefit of the list request |
| What the chooser shows | Each model's display name from the list, newest first as the API gives them. Only models that the list says support the low effort setting the tips request uses are shown (read the capability fields in the current documentation); a model that would refuse the request must not be offered. The last list fetched is kept in `TipsStore` (phone-bound, in no backup) and shown at once; opening the chooser refreshes it. With no list yet and no connection: the stored choice alone, and one sentence saying the list could not be loaded | The names are Anthropic's and are not translated |
| The stored choice | `Settings.tipsModel` becomes a model id as text (`TipsModel` the enum goes). The default for a new install is the id `:core` names in one constant, `DEFAULT_TIPS_MODEL`, and it stays `claude-opus-5-5` | The app must not move a user to a dearer model, or to one with different data-retention terms, by itself. The chooser is how a user moves. The planner has told the maintainer what the review found about newer models |
| A choice that is gone | If a tips request is refused because the model does not exist, the card says "That model is no longer available. Pick another in Settings." and nothing is changed by itself. If the stored choice is not in a fresh list, the chooser shows it at the top marked "(no longer listed)" | The app must never pick a model, and so a price, for the user |
| The cost sentences | Reworded so they name no model: "Each time you tap Get tips, a short summary of your recent logs is sent to Anthropic. It costs a few US cents per ask on the largest models and much less on the smallest." The tips-on-opening sentence likewise: "About the cost of one ask a day." Keep the rest of both texts, and add one sentence after "Nothing is sent automatically unless…": "Saving a key, or opening the list of models, asks Anthropic which models your key can use. Only the key is sent." | The old text priced three named models |
| Backups | The backup's `model` stays text. The reader takes any id of sane shape (lower-case letters, digits, dots and dashes, at most 100 characters); anything else gives the default and a note, as other bad settings do | A backup from another phone may name a model this build has never heard of |
| The shrinker rule | The one rule ALI-6797 found the library needs goes into `android/app/proguard-rules.pro` now, with its reason, for the release plan to use. This plan does not switch shrinking on | So the finding is not lost |

## Names other plans rely on

| Name | Where | Shape |
|---|---|---|
| `AnthropicTipsClient` | `...tidalwatch.tips` | Implements `TipsClient`; `ask(key, model: String, text)` |
| `ModelsClient` | `...tidalwatch.tips` | `suspend fun list(key): ModelsAnswer`; `Models(list of id and display name)`, `WrongKey`, `Busy`, `Failed`, `NotSent` |
| `ModelChoices` | `core.tips` | What the chooser shows (the choices, the stored one, whether it is listed, which sentence). In `:core`, like `TipsState`, because `ui` may not import `tips` |
| `SelectField`'s `onOpen` | `ui.common` | A callback when the list is opened; none today |
| `TipsAnswer.NoSuchModel` | `...tidalwatch.tips` | New answer kind |
| `DEFAULT_TIPS_MODEL` | `core.model` | A model id |
| `Settings.tipsModel: String` | `:core` | Replaces the enum everywhere, the settings file and backup included |

## Tests this plan must have

| Test | Proves |
|---|---|
| Every test of `HttpTipsClientTest`, now against the library client and the same fake server | Request shape field by field, each answer kind, one request on a redirect, a server error and a dropped connection, the deadline with a trickling server, `NotSent` on a closed port |
| Headers | Exactly the listed headers leave, for both kinds of request; none names the system, its version, the processor, the runtime, the phone's language or its model; the list in `android/CONSTRAINTS.md` matches |
| The key never leaks | ALI-6797's leak tests still pass with the library in place, including with the library's own logging switched on by its environment switch, if it has one |
| `ModelsClient` | The request (method, path, headers, no body); several pages are all read; each answer kind; one request per page and none repeated |
| When the list is asked for | After "Save key" and on opening the chooser, and at no other time: starting the app, opening Settings, opening Home, getting tips and the background job make no list request (count the fake server's requests) |
| Saving a key | A refused key shows the sentence and stays saved; offline shows nothing alarming; a good key fills the chooser |
| The chooser | Cached list shown at once and refreshed; a stored choice that is not listed is shown marked; no list and no connection; picking stores the id |
| A model that is gone | The tips card's sentence; the stored choice is not changed |
| Settings and backups | The settings file and a version 2 backup round-trip any sane id; the prototype's three ids still load; a bad id gives the default and a note; golden data regenerated where it names models |
| Screenshots, with `captureGuarded` | The Tips card in Settings with a list, with a stored choice no longer listed, with no list; the wrong-key sentence under the field; Home's card with the "no longer available" sentence |
| Gates | Architecture (only `tips` uses network classes, the library's included), the manifest (unchanged), the dependency list (changed on purpose: `mise run deps`), `buildHealth`, the wording guard |

## Known traps

- **No real key, ever.** As in ALI-6797.
- **The library's defaults are not this app's**: it retries, follows redirects, adds
  headers, and OkHttp under it resends by itself. Each is switched off or overridden where
  the client is built, in one place, and each has a test.
- **`TipsModel` is used in more places than the screens**: the wording guard's scan of
  `:core` enums and its test, `ChoiceKeysTest`, `TipsRequestTextGoldenTest`, the settings
  repository's contract cases, the test client, `TipsQuestions`. `tipsRequestBody` and
  `readTipsReply` go if the library now does their work; do not leave them unused. Stored
  values are already ids, so nobody's saved choice breaks.
- **The kept tips and the kept list** share `TipsStore`: clearing one must not drop the
  other by accident, and "Remove key" clears both on purpose.
- **Its timeouts** are per call; the overall deadline from ALI-6797 still wraps the call.
- **Pointing it at the fake server** for tests must not make the production client able to
  talk to another host: the base address stays a constant in the production constructor.
- **Android.** The library is written for the JVM. If anything in it needs a class Android
  does not have, stop and tell the planner with the stack trace; do not add a second
  library to patch it.
- **Kover and detekt** count the new code; the library's own classes are not ours to cover.
- **The ready-for-translation plan (ALI-6809) comes after this one.** Put every new
  sentence in `strings.xml` with a comment for translators. Model names are shown as
  Anthropic gives them.
- **`DEFAULT_TIPS_MODEL` will age.** Say in its comment where to look it up, and that a
  retired default only means the user is asked to pick.

## Build rules

Gradle through mise. **The emulator is one at a time:** ask the coordinator before Task 6.

## Tasks

### Task 1: Refresh against base

`git fetch origin`, merge `origin/main` if it moved, `mise trust`, `mise install`,
`mise run check` must pass. Read what the top of this plan names.

### Task 2: The library client

The dependency, `AnthropicTipsClient` with its interceptor and settings, the old client
deleted, every client test passing against the new one, the header list written down.

### Task 3: The model id

`Settings.tipsModel` as text, `DEFAULT_TIPS_MODEL`, the settings file, the backup reader
and writer, golden data, and their tests.

### Task 4: The model list

`ModelsClient`, the cached list in `TipsStore`, the two moments it is asked for, the check
on saving a key, `NoSuchModel`, and their tests.

### Task 5: Settings and Home

The chooser, the sentences, strings, tests and pictures. Done when `mise run check` passes.

### Task 6: On an emulator

On `tidalwatch-pixel10-api37`, then `tidalwatch-pixel6-api36`, with made-up logs and an
obvious fake key: saving it shows the wrong-key sentence (one list request reaches
Anthropic and is refused); "Get tips" gives the wrong-key sentence; aeroplane mode gives
the connection sentences; `adb logcat` holds neither the key nor the summary nor any
library request log. Screenshots on the issue.

### Task 7: Docs, review and merge

- `DESIGN.md` section 8: the library, the two kinds of request and when each is made, the
  chooser, the default. `CLAUDE.md` already says the same (the maintainer's decision of
  23 Dec 2026 amends `HANDOFF.md` section 2, point 4; leave `HANDOFF.md` itself alone). `android/CONSTRAINTS.md`: replace the note on why the library was
  not used with what is used and what is taken out of its requests; the header table.
- Run the `swarm:converge` agent, the merge review in `CLAUDE.md`, the security review
  (headers, retries, redirects, logs, the key, what the list request sends) and the
  screenshot review.
- `DONE` message: every library now shipped and the size; every header sent; the default
  model chosen and where it was looked up; "check by hand": a real key on a real phone
  (the real list, real tips).
