# Dev environment

The dev machine runs Linux x86_64 with systemd and KVM. No phone or tablet needed.

## The rule

**Build only with `tools/dev/gradle.sh`. No emulator runs on the dev machine** (the owner's decision): every emulator proof runs on the GitHub runner's emulator, in the release workflow, with screenshots uploaded as an artifact. Never call `./gradlew`, `gradle` or `emulator` directly here: memory is limited.

Both scripts:

- hold one machine-wide lock (`/tmp/ti-dev.lock`), so only one build **or** emulator runs at a time; others wait with a message (`TI_LOCK_WAIT`, default 900 s);
- wait while the 1-minute load is above 6 (`TI_MAX_LOAD`), or while a process matching `TI_WAIT_FOR` (a `pgrep -f` pattern; unset means no check) is running; after `TI_CALM_WAIT` (900 s) they give up with the reason;
- refuse to start with less than 4500 MB RAM available;
- run the job in a systemd user scope (`ti-build`, `ti-emu`): hard memory cap (build 4 GB, emulator 4.5 GB, 256 MB swap), 4 cores' worth of CPU at low weight, niced, first in line for the OOM killer. Passing the cap kills the whole job, not the machine;
- leave no process behind.

`TI_BUILD_MEM` and `TI_EMU_MEM` override the caps; they exist to lower them in tests. Do not raise them.

## Use

From the Gradle project's root:

```sh
tools/dev/gradle.sh :app:assembleDebug
tools/dev/gradle.sh :app:testDebugUnitTest          # JVM and Robolectric tests
tools/dev/gradle.sh :app:recordRoborazziDebug       # screenshot tests, if the project applies Roborazzi
```

## Emulator (not used at present by the owner's decision)

Local emulator proofs are deferred, not dropped. The script and these notes are kept for when that changes.

```sh
tools/dev/emu.sh start phone                        # or tablet; returns when booted
tools/dev/emu.sh install app/build/outputs/apk/debug/app-debug.apk
tools/dev/emu.sh launch <applicationId>
tools/dev/emu.sh screenshot /tmp/shot.png
tools/dev/emu.sh stop                               # always, when done; prints the peak memory
```

| AVD | Screen | Stands in for |
|---|---|---|
| `ti-phone` | 1080x2400, 420 dpi (411x914 dp), portrait | a typical phone |
| `ti-tablet` | 1920x1200, 240 dpi (1280x800 dp), landscape | a tablet lying on the table |

Both run Android 16 (API 36, Google APIs image), 2 GB guest RAM, 4 cores, software GPU. Every boot is a cold boot (about 75 s); installed apps persist between boots.

- Build first, then start the emulator: while you hold an emulator, `gradle.sh` waits for it, so `connectedAndroidTest` does not work (it would wait on itself).
- Do not `stop` an emulator you did not start. A forgotten one is killed after `EMU_MAX` (default 60m).
- Robolectric and screenshot tests need no emulator, so prefer them.
- `. tools/dev/env.sh` puts `adb` on PATH with its own server on port 5038, which sees only the emulator (`emulator-5600`). Another adb server may be running on 5037; leave it alone.

### Measured peaks (2026-12-23)

Process memory (anonymous + shared + kernel); the cgroup's own `peak` also counts reclaimable file cache and therefore reads up to the cap.

| Job | Peak | Cap |
|---|---|---|
| Build + 200 tests, a comparable app, from clean (2 min) | 3.4 GB | 4 GB |
| `ti-phone`: boot, install, launch | 3.7 GB | 4.5 GB |
| `ti-tablet`: boot, install, launch | 3.7 GB | 4.5 GB |

A bigger app will press on the build's 4 GB. If a build is killed for memory, split the tasks into separate calls before anything else.

Differences from real devices: no vendor skin or taskbar on the tablet, software rendering instead of the device GPU, and Android 16 even though an app may target a newer API.

## Setup from scratch

1. JDK 21 (Robolectric on API 36+ needs 21). The system default `java` is left as it is.
   ```sh
   sudo apt-get install openjdk-21-jdk-headless
   ```
2. KVM: `ls -l /dev/kvm` must be readable and writable by you (if not, add yourself to group `kvm`).
3. Command-line tools 20.0, downloaded into a new empty directory. The checksum is the SHA-1 published in <https://dl.google.com/android/repository/repository2-3.xml>.
   ```sh
   d=$(mktemp -d); cd "$d"
   curl -fsSLO https://dl.google.com/android/repository/commandlinetools-linux-14742923_latest.zip
   echo "48833c34b761c10cb20bcd16582129395d121b27  commandlinetools-linux-14742923_latest.zip" | sha1sum -c
   unzip -q commandlinetools-linux-14742923_latest.zip
   mkdir -p ~/Android/Sdk/cmdline-tools && mv cmdline-tools ~/Android/Sdk/cmdline-tools/latest
   ```
   Version 24 is deliberately not used: its `sdkmanager` is a deprecated wrapper that downloads the new `android` CLI, which collects usage metrics by default.
4. Packages (accepts Google's SDK licences):
   ```sh
   . tools/dev/env.sh
   yes | sdkmanager --licenses
   sdkmanager "platform-tools" "emulator" "build-tools;36.0.0" \
       "platforms;android-36" "platforms;android-37.2" \
       "system-images;android-36;google_apis;x86_64"
   ```
   Gradle downloads any further platform or build-tools a project asks for.
5. AVDs: `tools/dev/emu.sh create` (overwrites `ti-phone` and `ti-tablet`).

## Projects

The version set is pinned in `gradle/libs.versions.toml`: Kotlin 2.4.21, AGP 9.3.3, Gradle 9.7.0, compile and target SDK 36, Compose BOM 2026.06.01, Robolectric 4.18.1, Roborazzi 1.82.0. Later Compose BOMs require compile SDK 37. Kotlin is built into AGP 9, so there is no `org.jetbrains.kotlin.android` plugin.

`gradle.sh` sets the heap (2 GB, Kotlin in-process), `--max-workers=4` and `--no-daemon` itself, overriding the project's `gradle.properties`. Do not raise the test JVMs' heap or `maxParallelForks` in the build files.
