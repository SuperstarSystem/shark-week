# Tidal Watch

A small, calm tracker for "shark week". This repository holds the working web app at the top
level (`index.html`, `sw.js`; GitHub Pages serves it from `main`) and the native Android
app being built under `android/`. The repository is `SuperstarSystem/tidalwatch` (renamed from `shark-week` on 24 Dec 2026; older
documents may still use the old name, and the web app now lives at
`https://superstarsystem.github.io/tidalwatch/`).

Read before any work:

- `HANDOFF.md`: the product rules (section 2), the decisions, the shape of the code, how to
  prove the Android app matches the web app, and the traps.
- `DESIGN.md`: every product and technical decision. It wins on what to build.
- `index.html`, `sw.js`: the web app is a prototype. It shows what the app is meant to do and
  the wording used so far; it is a reference, not a source of truth (the maintainer,
  23 Dec 2026). Where Android's conventions, current documentation or good sense point
  elsewhere, do the better thing and note the difference in `DESIGN.md`. This replaces what
  `HANDOFF.md` says about the web app winning on exact behaviour.

Where `HANDOFF.md` and this file differ on process (planning, branches, reviews, merging,
which files swarm keeps at the top level), this file wins. On the product, `HANDOFF.md`
section 2 and `DESIGN.md` win, always.

## Rules that are not negotiable

`HANDOFF.md` section 2 in full. In short:

- The word is "shark week", never the usual word for it, in any text the app shows.
- The never-show list in section 2.3 applies to every screen, notification, tip, store text
  and screenshot.
- Private by default: no analytics, crash reporting, ads, accounts or third-party services.
  The only network calls go to `api.anthropic.com`, on the user's own action: the tips
  request, and the list of models for the user's key (the key only, nothing about the
  user). The maintainer added the second on 23 Dec 2026; it amends `HANDOFF.md` section 2,
  point 4.
- No streaks and no guilt. Predictions are worded as guesses.
- Small and simple: nothing that is not in `DESIGN.md` or the web app.
- No names or personal details of real people in any file, plan, commit message or issue.
  Write "the user" and "the maintainer".

A change that touches any of these, the wording, or a decision in `HANDOFF.md` section 3
needs the maintainer's say-so first: file it with the `Needs decision` label and stop.

## This repository is public

Everything committed is published, and GitHub Pages serves the top level of `main`. Never
commit keystores, passwords, API keys, `local.properties`, real log data or backup files.

- Android work goes under `android/`. Outside it, only these may be added or changed:
  `.github/workflows/`, `.gitignore`, and swarm's own files (`.swarm.toml`, `CLAUDE.md`,
  `mise.toml`, `docs/superpowers/plans/`, `docs/specs/`).
- Do not edit the web app files (`index.html`, `sw.js`, `manifest.webmanifest`, the icons,
  `README.md`). Another session maintains them and pushes to `main`.
- Update `DESIGN.md` in the same change when a decision changes or a new one is made.

## Git

- A release is a pull request into the protected branch `release`, and merging it is the
  release (`android/INSTALLING.md`). When the maintainer asks for a release, a session may
  raise the version on `main` and run `mise run release-pr <version>`, which creates the
  branch `release-candidate/<version>` on GitHub and opens the pull request. A session
  never merges or approves that pull request, never pushes to `release`, never pushes a
  tag, and never reads or sets the secrets of the `release` environment. GitHub does not
  stop a session that acts as the maintainer from merging, so this rule is what does.
- Otherwise sessions do not push. swarmd pushes `main` to `origin` after each merge
  (`[forge]` in `.swarm.toml`), and a push to `main` goes live on the Pages site at once.
  Worker branches are never pushed. The maintainer owns everything else on GitHub.
- `origin/main` moves underneath the Android work. Run `git fetch origin` before starting a
  job and before merging, and bring `origin/main` in with a merge. Never rebase or rewrite
  `main`.

## Tools and checks

- Tools come from `mise.toml`, with exact versions. Library versions are pinned in
  `android/gradle/libs.versions.toml`. Look versions up when adding them; never write one
  from memory.
- The Android SDK is the machine's shared one at `~/Android/Sdk` (`ANDROID_HOME`). It has
  the platforms, build-tools and system images for API 36 and 37. The app compiles against
  platform 37.1.
- Emulators: `tidalwatch-pixel6-api36`, `tidalwatch-pixel6-api37`, `tidalwatch-pixel10-api36`
  and `tidalwatch-pixel10-api37`. Start one with `emulator -avd <name>`.
- `mise run check` runs every check: gitleaks, actionlint, formatting, detekt, Android Lint,
  the unit tests of both modules (architecture rules and permissions among them), coverage
  floors, the dependency list and unused dependencies. It must pass before a merge.
- `mise run format` formats the Kotlin sources and build files. `mise run deps` rewrites the
  release dependency list, only for a change that means to alter it. `mise run verification`
  rewrites `android/gradle/verification-metadata.xml` (checksums of every library and plugin) in
  the same kind of change (`android/CONSTRAINTS.md`, "Dependencies").
- `android/CONSTRAINTS.md` is the quality bar. It is never lowered to get to green.
- `mise run build` builds the debug app. `mise run emulator` starts the emulator named by
  `AVD` (default `tidalwatch-pixel10-api37`). `mise run install` installs the debug app on
  the device named by `ANDROID_SERIAL`, and refuses to run without it.
- Acceptance checks particular to this project are in `HANDOFF.md` section 9.

## Parallel work

Sessions work here in three roles: coordinator, planners, and one-job workers started by
`swarm spawn`. Use the skills `swarm:coordinator`, `swarm:planner`, `swarm:worker` and
`swarm:linear`. Settings are in `.swarm.toml`.

- The project is managed: the machine-wide `coordinator` session answers for it, and it
  picks each worker's model and effort to fit the plan. Planners are
  `planner-tidalwatch-<N>`. The Linear project is `tidalwatch` in team `ALI`.
- Plans live in `docs/superpowers/plans/` (the only place `swarm plan submit` looks) and
  specs in `docs/specs/`. `HANDOFF.md` section 8 is raw material for planning, not a plan.
- Build slots: none for Gradle builds and JVM tests. At most one emulator runs at a time;
  a worker that needs it asks the coordinator first.
- Plan review: before filing a plan, the planner has it reviewed by an Opus subagent
  (Agent tool, `model: "opus"`) against `DESIGN.md`, `HANDOFF.md` and the web app: gaps,
  placeholders, mismatched names between tasks, and file overlaps with other open plans.
- Convergence: once a plan's tasks are done, the worker runs the `swarm:converge` agent
  until the branch delivers everything the plan, spec and issue ask for.
- Merge review: before merging a plan, the worker has its branch reviewed by an Opus
  subagent over `git diff <base>...HEAD`: correctness, tests, the rules above, and
  `HANDOFF.md` sections 5, 9 and 10. Fix every blocking finding and re-run the checks. File
  non-blocking findings as `Follow-up` issues and list them in the `DONE` message.
- Screens: screenshot tests are the record. Post the final screenshots on the plan's Linear
  issue, and list anything that needs a device under "check by hand" in the `DONE` message.
