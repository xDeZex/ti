# Dev environment

Builds and tests run in CI, or on a desktop with a JDK through `./gradlew`. Emulator proofs run on the GitHub runner's emulator, in the release and play workflows, with screenshots uploaded as artifacts. No phone or tablet needed.

## Use

From the Gradle project's root:

```sh
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest          # JVM and Robolectric tests
```

How to look at the screenshot tests' pictures, and why local ones are never committed: [Screenshots](#screenshots).

Two checks need no Gradle. CI runs both:

```sh
tools/dev/ktlint.sh        # check all Kotlin; -F formats
tools/ci/arch.sh           # the module rules that grep can see (CLAUDE.md, rules 1 to 3 and 5)
```

`ktlint.sh` downloads the pinned ktlint CLI once, checks its SHA-256 and keeps it in `~/.cache/orrery-tools`.

The seeded tests of games and battles play many more, much longer ones with `-Psoak`, which also prints how long reading and saving a long game takes: `./gradlew :game:test :combat:test :store:test :app:testDebugUnitTest --tests '*GameSessionTest' -Psoak`, some minutes in all. An ordinary run skips the timings.

What only real devices can show is in [on-real-devices.md](on-real-devices.md).

## Setup from scratch

Only for building on a desktop (Linux x86_64 commands).

1. JDK 21 (Robolectric on API 36+ needs 21). The system default `java` is left as it is.
   ```sh
   sudo apt-get install openjdk-21-jdk-headless
   ```
2. Command-line tools 20.0, downloaded into a new empty directory. The checksum is the SHA-1 published in <https://dl.google.com/android/repository/repository2-3.xml>.
   ```sh
   d=$(mktemp -d); cd "$d"
   curl -fsSLO https://dl.google.com/android/repository/commandlinetools-linux-14742923_latest.zip
   echo "48833c34b761c10cb20bcd16582129395d121b27  commandlinetools-linux-14742923_latest.zip" | sha1sum -c
   unzip -q commandlinetools-linux-14742923_latest.zip
   mkdir -p ~/Android/Sdk/cmdline-tools && mv cmdline-tools ~/Android/Sdk/cmdline-tools/latest
   ```
   Version 24 is deliberately not used: its `sdkmanager` is a deprecated wrapper that downloads the new `android` CLI, which collects usage metrics by default.
3. Packages (accepts Google's SDK licences):
   ```sh
   export ANDROID_HOME=$HOME/Android/Sdk
   export PATH=$ANDROID_HOME/cmdline-tools/latest/bin:$PATH
   yes | sdkmanager --licenses
   sdkmanager "platform-tools" "build-tools;36.0.0" "platforms;android-36"
   ```
   Gradle downloads any further platform or build-tools a project asks for.

## Projects

The versions are pinned in `gradle/libs.versions.toml`, Gradle in its wrapper, ktlint in `tools/dev/ktlint.sh`, actions by commit SHA. Why these, and not the newest:

- **Kotlin 2.4, not 2.5:** the release is minified, and Google's R8 table stops at Kotlin 2.4. AGP and Gradle are the newest inside both vendors' tables.
- **SDK 36:** it matches Robolectric and the emulator image, and target 36 keeps the silent self-update on Android 16 and 17. Compose BOMs from 2026.09.00 on require compile SDK 37.
- Kotlin is built into AGP 9: do not apply the `org.jetbrains.kotlin.android` plugin.
- The JVM modules compile against Java 17, because they also run on Android 12, which lacks newer methods.

Do not raise the test JVMs' heap or `maxParallelForks` in the build files.

## Working on a change

- One git worktree per change, on a branch `wp/<id>` from `origin/main`, removed after the merge. The Gradle home and build cache are shared.

## Integration

1. Push the branch; `ci.yml` runs. Look at your own screenshots, and fix until it is green. Lint errors are mended, never put in a baseline file.
2. Someone who did not write it reads the diff and the pictures against the module rules, [ARCHITECTURE.md](ARCHITECTURE.md), [UX.md](UX.md) and the rules reference.
3. One coordinator merges: rebase on `origin/main`, fast-forward `main`, push. A rebase with conflicts goes through CI again.
4. `release.yml` is the final gate. A red `main` is mended before the next merge.

`main` is linear and **never force-pushed**: the version code is its commit count.

**From a pushed change to a release the devices can fetch: 15 minutes at most**, both workflows together, when no other release is running. What is required of a change is a green `ci.yml` on its branch (a change of only `*.md` and `docs/` needs none) and the gates in `release.yml`, nothing else. The whole-game playthrough (`play.yml`) is not a gate. It runs beside the work, after a redesign or a change to navigation or to the texts it taps, and now and then on `main`; what it finds becomes a new change. Whoever adds a step to the way to `main` or to a release says what it costs in minutes, and puts it after publishing or beside the rest unless it must hold a release back.

## Build plugins

Every Gradle job in the workflows starts with `.github/actions/gradle`: JDK 21, 5 GB for Gradle, the downloads of an earlier run, and `tools/ci/fetch-plugins.sh`. The downloads are cached per kind of job (`tests`, `lint`, `release`), because a cache is written once and holds only what its first job fetched; anything missing is asked of Maven Central on every run, which then refuses some with 429. For the same reason `tools/ci/mirror.init.gradle.kts` asks Google's mirror of Central first. A branch starts from the caches of `main`.

`fetch-plugins.sh` runs `./gradlew help`, which makes Gradle download itself and the build plugins. A repository that briefly refuses a runner ends a build with "plugin was not found", and Gradle does not try again. The script does: three attempts, 20 and 60 seconds apart, only when a download failed, and it prints what the repositories answered. A local build does not need it.

## Workflows

All are in `.github/workflows/`.

| File | Runs | Does |
|---|---|---|
| `checks.yml` | Called by the next two | Two jobs: `test` verifying the goldens, with the artifacts `screens`, `screens-changed` and `reports`; and `arch.sh`, `ktlint.sh`, `lintDebug lintVitalRelease` |
| `ci.yml` | Push to `wp/**`; a newer push cancels the run | The checks, and a minified release build signed with a throwaway key. No secrets |
| `play.yml` | By hand, or push to `wp/play*` | Builds the release with a throwaway key and plays a whole game on a phone and a tablet emulator, about 45 minutes. No merge or release waits for it ([Integration](#integration)) |
| `pair.yml` | By hand, or push to `wp/sy*` | Builds the release with a throwaway key and lets two emulators on one runner share a game ([`pair.py`](#smoke-and-play-scripts)). No merge or release waits for it |
| `release.yml` | Push to `main`, one at a time, never cancelled | Checks, signs, tests on the emulator and publishes |

`release.yml`, in order:

1. The checks, as above, unless `ci.yml` already passed on exactly these files: `tools/ci/tested.sh` looks for a green run with the same git tree. After a change of dependencies they run anyway, so that `main` keeps the new downloads for every branch.
2. **Build**, two jobs side by side: the release APK with version code = commit count, and the same code as version 1 to try its updater. `tools/ci/verify-apk.sh` compares the certificate with `signing/cert-sha256.txt` and checks the version code. Only this job has the signing secrets (environment `release`).
3. **Smoke**, **features** and **updater**, on fresh emulators that start beside the build and wait for its APK: the new APK installs over the previous release and keeps its game; on its own it plays a game and shows the reference and the share sheet; the version 1 build updates itself to the release now published. **Dim** starts with them, but no release waits for it: when it fails the run is red and the release stays.
4. **Publish:** `tools/ci/publish.sh` releases `v<code>` with `orrery.apk`, `update.json` and `mapping.txt`, marked latest.
5. **Update:** the previous release updates itself from GitHub to the new one.
6. **Withdraw:** if step 5 does not pass, `tools/ci/withdraw.sh` marks the new release a prerelease and the one before it latest again. A forced cancellation or a lost runner can skip this; then it is done by hand.

After a withdrawal:

- The release is not updated from and does not start a range of notes, but its version code stays taken.
- Devices that already installed it keep it, because Android takes no downgrade. The repair is a newer release; if its updater is what broke, the newer APK is installed by hand over it.
- To check the same release again, for a failure that was not its fault, re-run the **publish** job: it marks the release latest and runs the check and the withdrawal after it. "Re-run failed jobs" leaves it withdrawn, so its check fails.
- Never re-run a build job alone: the smokes would not have tried the new file, and `publish` refuses it.

`tools/ci/previous-release.sh` tells these scripts which release came before. Every push to `main` releases, except one that changes only `*.md` and `docs/`: its commits are listed with the next release.

`versionName` is `0.<version code>`. Local and branch builds have version code 1; `play.yml` and `pair.yml` take 9999, above every release, so that Home offers no update.

## Signing

- One PKCS12 key, RSA 4096, alias `orrery`. Nothing of it is in the repo but `signing/cert-sha256.txt`. **Losing the key means that every device uninstalls the app and loses its games**, so the owner also keeps the keystore and its password outside GitHub.
- The secrets `SIGNING_KEYSTORE_B64`, `SIGNING_STORE_PASSWORD`, `SIGNING_KEY_ALIAS` and `SIGNING_KEY_PASSWORD` are in the GitHub environment `release`, which only `main` may use; only the build job of `release.yml` names it.
- A secret missing from the environment falls back to the repository's one of the same name without a sign. Only once the repository-level secrets are deleted does a green run prove that the environment holds all four.
- Without the four values a release build fails. `ci.yml`, `play.yml` and `pair.yml` pass a throwaway key the same way.
- Google's developer verification is announced to reach sideloaded apps everywhere in 2027. Before it does, the owner decides whether to register the free account for limited distribution. Installs over `adb` are exempt.

## In-app update

The logic is in `orrery.app.update`, the Android part in `platform/SessionInstaller.kt`. What must stay true:

- An update is offered only on the home screen and in About, **never inside a game**, and only for a higher version code. One that finishes downloading while something is open is installed only after another tap.
- The size and the SHA-256 of the download are checked, and a file that does not match is deleted.
- A failed check that nobody asked for is silent. One that was asked for says why it failed, and never "up to date".
- The app asks for `releases/latest`, which is why a release has to be latest while the update is tried, and is withdrawn if that fails.
- Android may still ask the user to confirm, so that question and every failure must be handled.

## Smoke and play scripts

They drive booted devices with `adb`, find things by their text in `uiautomator dump`, and take screenshots. The emulator action in `.github/actions/emulator-smoke` runs them and uploads the output.

- `tools/ci/smoke.sh` is the release gate. Modes: `install` (over the previous release), `features` (the reference and sharing the summary), `dim`, `updater`, `update`, and `play` (a short game that the next release must find again). It needs `gh` and `GITHUB_REPOSITORY`. Output: `build/smoke`, or `$SMOKE_OUT`. It reads screen dumps with `tools/ci/ui.py`.
- `tools/ci/play.py APK` plays a whole game and photographs every screen. A failed step is reported and the run goes on. Output: `build/play`, or `$SMOKE_OUT`, with `report.md` and `logcat.txt`. A green run only means every screen was reached: look at the pictures.
- `tools/ci/pair.py APK` proves that two devices share one game over real sockets. The action boots `emulator-5554`; the script creates and boots `emulator-5556` (2 GB, 2 cores) from the same image and shuts it down. A starts and shares a game; B is refused with a wrong code, joins by address and code and says that Player 2 plays on it, which A shows, and End turn and undo go across. Then each is force-stopped in the middle of the game, B first: B catches up and A hosts again, nobody joins by hand, and B ends a turn after either, once somebody else's. B reaches A as `10.0.2.2:47800`, the runner's loopback, which `adb forward` takes on to A's port 47800. The first failed step ends the run. Output: `build/pair`, or `$SMOKE_OUT`: pictures and texts of both devices after each step, `logcat-A.txt`, `logcat-B.txt`, `emulator-B.log` and `report.md`, with the time each change took to show.
- `tools/ci/device.py` is what `play.py` and `pair.py` share: `adb` for a given serial, what a screen says, and the way around the app.

A change to a text that these scripts tap must change the script too. `smoke.sh` matches whole texts, so what it looks for stays a text node of its own.

Each release runs the `smoke.sh` of the **previous tag** to start the old version's game, so the call `smoke.sh play CODE` never changes.

## Screenshots

The screenshot tests are the `*Shots.kt` files (and a few other tests) in `app/src/test`. How their goldens work:

- Goldens are PNGs in `app/src/test/screens/`, phones at half their pixels. The README shows copies of some, kept in `docs/images/`; when a screen has changed much, copy its golden there again.
- CI verifies them. The artifact `screens` holds every picture as that run rendered it, and `screens-changed` golden, difference and new picture side by side for each one that differs. A new picture without a golden, and a golden without a test, fail too.
- A golden is always a picture rendered by CI, never by a local machine, because fonts rasterise differently.

To accept a change: push the branch and let CI fail, look at `screens-changed`, then take the pictures and commit them. One run reports every picture that differs, so one round is enough, unless a test broke off before its pictures: mend that first.

```sh
tools/dev/goldens.sh       # takes the pictures of this branch's last CI run
```

To look at pictures before pushing, compare instead of verify. Those that differ land in `app/build/outputs/roborazzi` as `_actual.png` and `_compare.png`, and no golden is touched:

```sh
./gradlew :app:testDebugUnitTest --tests '*NowShots' -Proborazzi.test.compare=true
```

Every picture is also audited (`Audit.kt`), in the night and the day theme: things to tap are at least 48 dp, or 64 dp in an expanded window, and text has a contrast of at least 4.5 to 1. `TapBudgetTest` holds how many taps the common acts may cost.
