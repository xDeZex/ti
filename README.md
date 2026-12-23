# Orrery

Unofficial table companion: a free Android app that is a companion for Twilight Imperium 4th edition.

Orrery is an unofficial, fan-made, free tool. It is not affiliated with, endorsed or sponsored by Fantasy Flight Games or Asmodee. Twilight Imperium is a trademark of Fantasy Flight Games.

## Status

Early. Today the app lists the strategy cards and updates itself; it does not track a game yet. What is planned is in [docs/PLAN.md](docs/PLAN.md).

## Install

Needs Android 12 or newer.

1. Download `orrery.apk` from the [latest release](https://github.com/xDeZex/ti/releases/latest).
2. Open it on the device and allow the install when Android asks.

The app looks for newer releases itself. Android may ask you to allow Orrery to install apps.

## Build

Needs JDK 21 and the Android SDK ([docs/dev-environment.md](docs/dev-environment.md)).

```sh
./gradlew :app:assembleDebug
```

On the project's dev machine, builds go through `tools/dev/gradle.sh` instead, which limits memory and needs Linux with systemd.

## Docs

- [docs/PLAN.md](docs/PLAN.md): product, architecture and work plan
- [CONTEXT.md](CONTEXT.md): glossary
- [docs/dev-environment.md](docs/dev-environment.md): tools and setup
- [docs/rules/](docs/rules/README.md): rules reference, in our own words

## Licence

[MIT](LICENSE), covering our code and wording only.
