# Installing Tidal Watch

There are two apps to install:

| | Preview | Real app |
|---|---|---|
| Name on the phone | Tidal Watch (preview) | Tidal Watch |
| ID | `dev.alinanova.tidalwatch.preview` | `dev.alinanova.tidalwatch` |
| Comes from | this development machine, over USB | a GitHub release |
| Signed with | this machine's debug key | the release key |
| Version in Settings | ends in `-preview` | the plain number |

The preview is the released app in every other way: shrunk, closed to a computer, and silent in the
system log. It has an ID of its own because the real ID belongs to the release key for ever. An app
with the real ID and another key could only be replaced by uninstalling it, which deletes the logs.

## Install the preview

The phone needs Android 16 or newer, with USB debugging switched on.

1. `mise run preview` builds it.
2. `adb devices` names the phone.
3. `ANDROID_SERIAL=<name> mise run install-preview` installs it, or updates the one that is there. The
   logs stay.

**Keep a copy of `~/.android/debug.keystore` from this machine**, outside the repository. Every update
must be signed with the same key. Without it the next preview cannot replace the last one, and only a
backup carries the logs over. For the same reason the APK that GitHub keeps with a run is a check that
the app builds, not something to install: GitHub makes a new debug key on every run.

The preview is for trying the app out. A person whose logs matter may prefer to wait for the first
real release.

## Move from the preview to the real app

To Android they are two apps, so the logs move by a backup.

1. In the preview: Settings, "Save a backup".
2. Install the real app and open it.
3. In the real app: Settings, "Load a backup", and pick the file.
4. Set again what a backup leaves out: the Claude key, the app lock and the folder for automatic
   backups. Phone reminders and check-ins show as off until the new app may send notifications: switch
   each one you want on again in Settings, and say yes when Android asks.
5. Look through History to see that everything is there. Then uninstall the preview: while both are
   installed, reminders come twice.

## For the maintainer: releasing

A release is a pull request. Merging it into the branch `release` is the release, and everything after
that is automatic. The first release is the 0.1.0 alpha. Two steps are still to do before it: Google's
developer verification, below, and the release itself.

### The release key

The key exists. It was made on 24 December 2026 at the maintainer's request and is kept by the
maintainer: no session of this project can read it. **A lost key means no more updates:** everyone has to
uninstall, and starts again from a backup.

- RSA 4096, `CN=Tidal Watch` (what stands after `CN=` can be read by anyone with the APK, so it is not
  a person's name), alias `tidalwatch`, valid until 2054-05-11.
- Certificate SHA-256, which is not secret:
  `38:E0:7C:57:9D:B4:E8:AA:BA:62:24:A2:4A:2C:64:80:3D:DA:3B:BA:BA:B2:7A:D3:AF:C9:88:47:D5:E5:F2:44`
- The release workflow holds the same value, lowercase and without colons, and publishes no APK that is
  signed with any other certificate.
- It was made like this, once, outside any repository:

```sh
keytool -genkeypair -keystore tidalwatch-release.keystore -storetype PKCS12 \
  -alias tidalwatch -keyalg RSA -keysize 4096 -validity 10000 -dname "CN=Tidal Watch"
```

### What is set on GitHub

The repository is `SuperstarSystem/tidalwatch`. These are set, by the account that administers it, on
24 December 2026. The risks they are sized to: a release nobody asked for, a release of something that
does not pass its checks, the key leaving GitHub, and a stranger's pull request reaching the key. This is
a project of two people and a handful of phones, so no more than that.

- **The branch `release`**, made at `936deeb`, the last commit with no `android/` folder. It is not an
  empty branch, because GitHub opens no pull request between histories that share nothing. It is not
  `main`, because making it at `main` would have started a release run.
- **The ruleset "release branch"** (30422127) on `refs/heads/release`, active, with nobody allowed to
  bypass it: a pull request is required (no approvals, merge commits only), checks from GitHub Actions
  must pass, and the branch cannot be force-pushed or deleted. It is meant to require two checks, `check`
  and `preview`. It requires `check` now; the maintainer's side is to add `preview`. Its flag
  `require_extra_approval_for_unattributed_changes` is off on purpose. GitHub turns it on by itself for a
  new pull request rule. It asks for an approval when a pull request holds commits that GitHub cannot
  tie to an account, and with one maintainer such a pull request could never be merged.
- **The environment `release`**: deployments only from the branch `release`, no required reviewers,
  administrators cannot bypass it, and the four secrets below. There is no tag ruleset.

| Secret | What it is |
|---|---|
| `RELEASE_KEYSTORE_BASE64` | The keystore file as base64 |
| `RELEASE_KEYSTORE_PASSWORD` | Its password |
| `RELEASE_KEY_ALIAS` | `tidalwatch` |
| `RELEASE_KEY_PASSWORD` | The key's password, the same as the keystore's |

Read it back, with read-only commands:

```sh
gh api repos/SuperstarSystem/tidalwatch/branches/release --jq '{sha: .commit.sha, protected}'
gh api repos/SuperstarSystem/tidalwatch/rulesets/30422127 --jq '{enforcement, conditions, bypass_actors, rules}'
gh api repos/SuperstarSystem/tidalwatch/environments/release --jq '{protection_rules, deployment_branch_policy, can_admins_bypass}'
gh api repos/SuperstarSystem/tidalwatch/environments/release/deployment-branch-policies --jq '.branch_policies[] | {name, type}'
gh api repos/SuperstarSystem/tidalwatch/collaborators --jq '.[].login'
gh pr list --repo SuperstarSystem/tidalwatch --base release --state open
```

The secrets are for the administrator to look at: `gh secret list --env release --repo
SuperstarSystem/tidalwatch` shows their names, never their values.

That sessions never merge the pull request, never push to `release`, never push a tag and never read or
set the environment's secrets is a rule in `CLAUDE.md`. GitHub does not enforce it, and that is accepted:
the maintainer's own merge is the gate.

### Who can release

Only the two collaborators. On a public repository anyone can open a pull request into any branch, and
no rule can forbid that for one branch. But merging needs write access, which only the two collaborators
have, so a stranger's pull request into `release` can only sit there. It gets no secrets, for three
reasons: GitHub gives runs of pull requests from forks no secrets; `android.yml` names no environment;
and the environment `release` admits only the branch `release`, which a pull request's merge ref is not.

GitHub's ruleset documentation (read on 24 December 2026) lets a bypass list name roles, teams and apps,
not people, and "Restrict updates" limits pushes, not who merges. So on a repository owned by a user,
nothing narrows who may merge beyond write access. The administrator reads the collaborator list back now
and then, and closes any stray pull request into `release`. `mise run release-pr` refuses while another
pull request into `release` is open.

### Asking for a release

1. Raise `appVersion` at the top of `android/app/build.gradle.kts` on `main`, as an ordinary commit. It
   must be above every earlier `v*` tag. `versionCode` follows from it.
2. Run `mise run release-pr 0.1.0`, with that version. It refuses unless `origin/main` has that version,
   the version is above every tag, neither its tag nor the branch `release-candidate/0.1.0` exists, and
   no other pull request into `release` is open. Then it makes `release-candidate/0.1.0` at `origin/main`
   through GitHub's API, opens the pull request into `release` with the plans merged since the last
   release in its text, and prints the address. A session may do steps 1 and 2 when the maintainer asks
   for a release.
3. The pull request runs the two jobs of `android.yml`, side by side: `check` runs `mise run check`,
   and `preview` builds the debug app and the preview. On a pull request into `release`, `check` also
   runs `:app:checkReleaseVersion`, so a version that was not raised is red before the pull request can
   be merged.
4. The maintainer reviews and merges it, with a merge commit. What to look at, in this order:
   1. Any change under `.github/`, and to `WorkflowsTest.kt`, the test that guards it. A run on `release`
      uses the workflow files as they are on `release`, which are the merged pull request's own copies,
      and any workflow can name the environment `release` and reach the key on a push to `release`, not
      only `android-release.yml`. So a workflow change is reviewed in the pull request that first uses
      it. The pull request's text lists the `.github` files changed since the last release.
   2. That `check` and `preview` are green.
   3. The version.
   4. The pull request's text. Its visible part becomes the release notes that users read, so edit it
      into plain words for users. The wording rules in `HANDOFF.md` section 2 apply: "shark week", and
      nothing from the never-show list. What is only for the reviewer is in an HTML comment at the end,
      which the workflow removes from the release notes.
5. The merge pushes to `release` and starts "Android release". The job `build` has no secrets and no
   cache: it checks the version and builds the unsigned APK. It runs no checks, as the pull request's
   ran on the same code: `release` only ever receives merges of branches cut from `main`, so the merge
   has the candidate's tree. The job `sign` runs
   in the `release` environment and none of the project's code. It signs with `apksigner`, verifies the
   signature, refuses unless the certificate is the release key's, writes the SHA-256 file, and copies
   the pull request's text into the release notes, followed by a line on how to install. It then makes
   the tag `v0.1.0` at the built commit and the GitHub release in one `gh release create`, and then
   reads the tag back: the run fails unless the tag points at the commit it built. Below 1.0.0
   the release is a pre-release titled "Tidal Watch 0.1.0 (alpha)"; from 1.0.0 it is a normal release.
   The version and the tag never carry `-alpha`. A few minutes after the merge, the signed APK is on the
   release.

The workflow's own token makes the tag, and a token's pushes start no other workflow. Do not add a tag
trigger back.

### When a run fails

If it fails before it publishes, run the failed jobs again from the run's page: that is safe. After it
has published, a run again fails on the tag that exists, as it should. A new release needs a higher
version, so go back to step 1.

To abandon a release that failed, delete its run (`gh run delete <id>`), so nobody can run it again
later. That version then needs a new pull request, or is skipped.

After it publishes, the workflow reads the tag back. If it does not point at the commit that was built
(someone made the tag between the check and the release), the run fails with an error and the release
sits on another commit: delete the release and the tag, and look into how that came about.

### Google's developer verification

Still to do before the first release. Google's page: <https://developer.android.com/developer-verification>.
Read on 24 December 2026, it and its guide and questions said:

- The check began on 30 September 2026 in Brazil, Indonesia, Singapore and Thailand, for apps from the
  app stores that take part. It is to cover all apps on certified Android phones worldwide in 2027; no
  day is given.
- An app installed with `adb` needs no verification. That is how the preview is installed.
- Where the check applies, an app that is not registered installs or updates only through `adb` or
  Android's "advanced flow", which the phone's owner sets up once and which takes a day.
- A "limited distribution" account is free, asks for no identity document and covers up to 50 devices.
  The full account costs $25 and checks identity.

Look at the page again before the first release. Then register the real ID with the release key and
invite the phones that will use the app.

### The first release: the 0.1.0 alpha

The first release is 0.1.0, an alpha, made by the steps above. It has the real ID and the release key, so
it updates in place to every later version, and the logs stay. An alpha is for trying out. On GitHub it
is a pre-release, so Obtainium needs "include pre-releases" switched on to see it. The phone gets it
through Obtainium, pointed at this repository, or by downloading the APK.

### If the repository were made anew

Set the same things again:

1. Make the branch `release` at a commit that shares history with `main` but holds no workflow that would
   run, for example with `gh api --method POST repos/<repo>/git/refs -f ref=refs/heads/release -f sha=<commit>`.
2. Add the ruleset as described above, with the unattributed-changes flag off.
3. Make the environment `release` with a single deployment branch rule, `release`, no required reviewers,
   and administrators unable to bypass it. Do this before the first run: a run that names an environment
   which does not exist makes it, with no protection at all.
4. Add the four secrets to the environment, not to the repository, with the keystore as base64:

```sh
base64 -w0 tidalwatch-release.keystore |
  gh secret set RELEASE_KEYSTORE_BASE64 --env release --repo SuperstarSystem/tidalwatch
gh secret set RELEASE_KEYSTORE_PASSWORD --env release --repo SuperstarSystem/tidalwatch
```

The second form asks for the value. Use it for the last two as well.
