# Installing Tidal Watch

There are two apps to install:

| | Preview | Real app |
|---|---|---|
| Name on the phone | Tidal Watch (preview) | Tidal Watch |
| ID | `dev.alinanova.tidalwatch.preview` | `dev.alinanova.tidalwatch` |
| Comes from | this development machine, over USB | a GitHub release |
| Signed with | this machine's debug key | the release key, which does not exist yet |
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

## For the maintainer: before the first real release

Nothing here has been done yet. The release workflow, `.github/workflows/android-release.yml`, is ready
and stops with a message until the four secrets of steps 1 and 2 are there. It does not check whether the
environment is protected, nor step 3: that is for you to do.

### 1. Make the release key

Once, on a machine you trust, outside any repository:

```sh
keytool -genkeypair -keystore tidalwatch-release.keystore -storetype PKCS12 \
  -alias tidalwatch -keyalg RSA -keysize 4096 -validity 10000 -dname "CN=Tidal Watch"
```

- It asks for a password. In this kind of file the key has the same password as the keystore.
- What stands after `CN=` can be read by anyone with the APK, so it is not a person's name.
- Keep two copies of the file and the password, one of them offline. **A lost key means no more updates:**
  everyone has to uninstall, and starts again from a backup.
- Never put it in this repository, an issue or a chat.
- Write down the certificate's SHA-256, which is not secret:
  `keytool -list -v -keystore tidalwatch-release.keystore`. Step 4 compares it.

### 2. Make the `release` environment on GitHub

Do this before the first tag, with the account that administers the repository. A run that names an
environment which does not exist makes it, with no protection at all. In the repository's settings, under
Environments, make or open the one called `release`:

- **Required reviewers:** you. A run then waits for your yes before it can read the key.
- **Allow administrators to bypass configured protection rules:** off.
- **Deployment branches and tags:** selected ones only, with one rule for the tags `v*`.

Under Rules, add a tag ruleset for `v*` that lets only you create, change or delete such a tag.

Then look at what is really set. Go on only if this shows `required_reviewers` and the tag rule `v*`:

```sh
gh api repos/SuperstarSystem/shark-week/environments/release --jq .protection_rules
gh api repos/SuperstarSystem/shark-week/environments/release/deployment-branch-policies
```

Your yes is what stands between the key and anyone else who can push to the repository. So do not keep a
login of the reviewer's account on a machine where agents work.

Then add four secrets to that environment, not to the repository:

| Secret | What it is |
|---|---|
| `RELEASE_KEYSTORE_BASE64` | The keystore file as base64 |
| `RELEASE_KEYSTORE_PASSWORD` | Its password |
| `RELEASE_KEY_ALIAS` | `tidalwatch` |
| `RELEASE_KEY_PASSWORD` | The key's password, the same as the keystore's |

```sh
base64 -w0 tidalwatch-release.keystore |
  gh secret set RELEASE_KEYSTORE_BASE64 --env release --repo SuperstarSystem/shark-week
gh secret set RELEASE_KEYSTORE_PASSWORD --env release --repo SuperstarSystem/shark-week
```

The second form asks for the value. Use it for the last two as well.

### 3. Google's developer verification

Google's page: <https://developer.android.com/developer-verification>. Read on 24 December 2026, it and
its guide and questions said:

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

### 4. Release

1. Set `appVersion` at the top of `app/build.gradle.kts`. The first release is 1.0.0. `versionCode` follows
   from it and must be above every earlier tag's.
2. When that is on `main` and its checks have passed, push the tag, "v" and the version: `v1.0.0`.
3. GitHub runs every check and builds the app without the key. The `sign` job then waits for you. Say yes
   only to a tag you pushed yourself, whose commit is the one you mean on `main`: a tag brings its own copy
   of the workflow, and your yes hands that copy the key. The job signs the APK and attaches it to a
   GitHub release with its SHA-256.
4. Before anyone installs it, compare the certificate's SHA-256 that the job prints under "Verify the
   signature" with the one from step 1. If it differs, delete the release.
5. To run it again for the newest tag: Actions, "Android release", "Run workflow", and choose the tag in
   place of the branch. An older tag is refused, because the version only goes up.

The phone gets it through Obtainium, pointed at this repository, or by downloading the APK.
