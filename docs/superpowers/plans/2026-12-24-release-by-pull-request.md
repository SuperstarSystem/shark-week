# Releases by pull request

**Linear:** ALI-6937
**Planner:** planner-tidalwatch-1
**Epic:** ALI-6697
**Blocked by:** ALI-6888
**Model:** opus/high
**Files:**
- .github/workflows/android-release.yml
- .github/workflows/android.yml
- android/tools/release/**
- android/app/build.gradle.kts
- android/app/src/test/**
- android/INSTALLING.md
- android/CONSTRAINTS.md
- mise.toml
- DESIGN.md

The maintainer decided on 24 Dec 2026: the gate for a release is a pull request, and
everything after the gate is automatic. Also decided that day: there is a 0.1.0 alpha before
1.0, and the repository is now `SuperstarSystem/tidalwatch`. This plan includes ALI-6936.

Read first: `.github/workflows/android-release.yml` and `android/INSTALLING.md` as merged
by ALI-6847, the comments on ALI-6936 (what is set on GitHub today: the `release`
environment, its reviewers, its four secrets, no tag ruleset; and the key's certificate
SHA-256), `CLAUDE.md` ("Git"), and GitHub's current documentation on branch protection,
environments and their deployment branch rules, `pull_request` and `push` triggers, and
`gh pr` and `gh release`. Write no fact about GitHub from memory.

## Goal

A release is asked for in one command, reviewed as one pull request, and published by
GitHub with no further step: approve and merge the pull request, and the signed APK is on
a GitHub release a few minutes later. The key is reachable only from the `release` branch.

## Decisions

The risks this is sized for (the maintainer, 24 Dec 2026: do not over-secure it). This is
a two-person project and the app goes to a handful of phones. The sessions that work here
already write everything that lands on `main`, so a gate against those same sessions
would guard little. What is worth guarding against: a release nobody asked for, a release
of something that does not pass its checks, the key leaving GitHub, and a stranger's pull
request reaching the key. The maintainer merging the pull request is the gate; that
sessions do not merge it is a rule in `CLAUDE.md`, not something GitHub enforces, and
that is accepted.

| Topic | Decision | Why |
|---|---|---|
| The gate | A branch `release`. A release is a pull request into it from `release-candidate/<version>`, a branch cut from `origin/main`. The maintainer merges it; that is the release | The maintainer's decision. A candidate branch, not `main` itself, because swarmd keeps pushing `main` and the pull request would keep changing under the reader |
| The branch's rules | One ruleset on `release`: changes only by pull request, the check `check` must pass, merge commits only, no forced push, no deletion. No required approval: the maintainer opens (through a session) and merges with the same login | Stops accidents and unchecked code. More than this would be ceremony |
| Who can release | Only the two collaborators (the maintainer and the repository's owner). On a public repository anyone can open a pull request into any branch, and GitHub has no rule to forbid that for one branch, but only an account with write access can merge one, and those two are the only ones: so a stranger's pull request into `release` can sit there and do nothing. Check this against GitHub's current documentation, and if a ruleset can also restrict who may merge into `release` on a user-owned repository, add it. The guide has the admin read back the list of collaborators and close any stray pull request into `release`; `release-pr` refuses if another pull request into `release` is open | The maintainer, 24 Dec 2026: only the two of them release |
| The key follows the branch | The `release` environment allows deployments from the branch `release` only (today: tags `v*`), and its required reviewers are removed | One gate. A stranger's pull request, or any other branch or tag, cannot reach the secrets |
| What starts the workflow | A push to `release`. The tag trigger and the run-by-hand trigger go. One run at a time, never cancelled | A merged release pull request is the only way to start signing |
| What the workflow does | Job 1, no secrets, no cache: the version check, `mise run check`, the unsigned release APK. Job 2, in the `release` environment, the only one that may write: sign with `apksigner`, verify, fail unless the certificate's SHA-256 is the one written in the workflow (it is on ALI-6936), write the SHA-256 file, then create the tag `v` + version at the built commit and the GitHub release with both files in one `gh release create`. If signing fails before publishing, running the failed job again is safe; after publishing, a second run fails on the existing tag | As ALI-6847 built it, with the tag made by the workflow. The certificate check is one line and catches a wrong or replaced key |
| The version check | The version in `app/build.gradle.kts` must be above every existing `v*` tag's, and its tag must not exist. It runs on the pull request too, so a release that forgot to raise the version is red before it can be merged | `versionCode` only ever goes up |
| Below 1.0 | A version whose major number is 0 is published as a GitHub pre-release titled "Tidal Watch 0.1.0 (alpha)"; from 1.0.0 on, a normal release. No `-alpha` in the version name or the tag | ALI-6936 |
| Release notes | The pull request's text, copied into the GitHub release, followed by the line on how to install. Passed to `gh` as a file, never through `${{ }}` in a command | The maintainer reads what users will read; text must not be able to run anything |
| Asking for a release | `mise run release-pr 0.1.0` (a script under `android/tools/release/`, tested with `git` and `gh` faked, run by `mise run check`): fetches; stops if the version on `origin/main` is not the one asked for (the bump is a commit on `main`, pushed by swarmd like any other) or not above the last tag's; creates `release-candidate/0.1.0` at `origin/main` through GitHub's API; opens the pull request into `release` with the plans merged since the last release as its text; prints the address | One command |
| The first time: already done | The settings were made on 24 Dec 2026 with the admin login, on the maintainer's say-so, and read back: the branch `release` at `936deeb` (the last commit with no `android/` folder; not an empty branch, since GitHub opens no pull request between unrelated histories, and not `main`, since creating the branch would have started a run); ruleset 30422127 "release branch" on `refs/heads/release`, active, no bypass, with pull request required (no approvals, merge commits only), the check `check` from GitHub Actions, no forced push, no deletion; the environment `release` allowing only the branch `release`, with no reviewers and no bypass for administrators; the four secrets. In the ruleset `require_extra_approval_for_unattributed_changes` is **false** on purpose: GitHub sets it to true by itself on a new pull request rule, it demands an approval when a pull request holds commits it cannot tie to an account, and with one maintainer that pull request could never merge. `android/INSTALLING.md` describes these as what is set (not as steps to do), gives the `gh api` lines that read each one back, and says how to set them again if the repository were ever made anew | So the guide tells the truth, and the next person does not trip over the flag |
| What sessions may do | `CLAUDE.md` changes when this merges (the planner does it): when the maintainer asks for a release, a session may raise the version on `main` and run `mise run release-pr`, which creates the candidate branch. A session never merges that pull request, never pushes to `release` or pushes a tag, and never reads or sets the environment's secrets | Agents prepare, the maintainer releases |

## Names other plans rely on

| Name | Where |
|---|---|
| `mise run release-pr <version>` | `mise.toml` |
| Branch `release`, environment `release` | GitHub; described in `android/INSTALLING.md` |
| `:app:checkReleaseVersion` (replaces `checkReleaseTag`) | `android/app/build.gradle.kts` |

## Tests this plan must have

| Test | Proves |
|---|---|
| The version rule | Above every tag passes; equal or below fails; an existing tag fails; no tags passes; major 0 gives "pre-release" and the "(alpha)" title, 1.0.0 does not |
| The workflow file | actionlint; triggers are exactly a push to `release`; secrets appear only in the signing job; only that job may write; every action pinned by commit; no step prints a secret; the certificate check is there; the notes reach `gh` as a file |
| `release-pr` | Each refusal (the version on `origin/main` is not the one asked for, not above the last tag, the candidate branch or the tag exists already), with `gh` and `git` faked; nothing is created on a refusal; another pull request into `release` already open is a refusal; on success exactly one branch and one pull request |
| A dry run of signing | The signing steps run locally with a throwaway key made for the test and deleted after, as ALI-6847 did |
| Gates | `mise run check` |

## Known traps

- **Do not create any branch on GitHub, change any setting there, open a pull request
  into `release`, or push a tag.** This plan changes files. The settings are the maintainer's,
  applied after the merge from `android/INSTALLING.md`; they are already made (see "The first time"). Read them back with `gh api`
  and say in `DONE` if anything differs from what this plan describes.
- **Until this plan merges, nothing can release**: the workflow on `main` still starts
  from a tag, and a tag run can no longer reach the environment. That is expected.
- **A workflow run on `release` uses the workflow file as it is on `release`**, which is
  the merged pull request's. So a change to the release workflow is itself reviewed in the
  pull request that first uses it: say that in the guide, as the thing to look at first.
- **The required check is the job's name, `check`**, not the workflow's. Take the `paths`
  filter off the `pull_request` trigger of `android.yml`: a required check that is skipped
  stays pending and blocks the merge.
- **`github.token` creating a tag** does not start other workflows; nothing depends on
  that here, but do not add a tag trigger back.
- **No person and no account is named** in any file. "The maintainer", "the other
  collaborator".
- **The repository's name** is `SuperstarSystem/tidalwatch`; replace the old one in
  `android/INSTALLING.md` and `DESIGN.md` (not in `HANDOFF.md`, `README.md` or the web
  app's files).

## Build rules

Gradle through mise. No emulator.

## Tasks

### Task 1: Refresh against base

`git fetch origin`, merge `origin/main` if it moved, `mise trust`, `mise install`,
`mise run check` must pass. Read what the top of this plan names.

### Task 2: The version rule

`checkReleaseVersion`, the pre-release rule, and their tests.

### Task 3: The workflow

`android-release.yml` as decided, the pull-request trigger of `android.yml` if it needs
changing, the dry run of signing.

### Task 4: Asking for a release

`mise run release-pr` and its tests.

### Task 5: The guide and the design

`android/INSTALLING.md`: the release key exists (its certificate's SHA-256 is on
ALI-6936), what is set on GitHub today, the steps still to do in order, how to ask for a
release, what the reviewer looks at, and the first release being the 0.1.0 alpha (Obtainium
needs "include pre-releases"). `DESIGN.md` section 10. `android/CONSTRAINTS.md` if a rule
was added. Close ALI-6936.

### Task 6: Review and merge

- Run the `swarm:converge` agent, the merge review in `CLAUDE.md`, and a security review
  of the workflow and of `release-pr` (what can reach the key, and by which path).
- `DONE` message: whether the settings on GitHub are as described; what differs from the
  plan; "check by hand": the first pull request into `release` and the run it starts.
