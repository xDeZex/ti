# Documentation for developers

For what the app does and how to install it, see the [README](../README.md).

- [ARCHITECTURE.md](ARCHITECTURE.md): product rules, architecture and the promises to saved games
- [UX.md](UX.md): the rules and the flow of the screens
- [CONTEXT.md](../CONTEXT.md): glossary
- [CLAUDE.md](../CLAUDE.md): the module rules and the legal rules, which bind every change
- [dev-environment.md](dev-environment.md): tools, workflows and screenshots
- [on-real-devices.md](on-real-devices.md): the checks that need a real phone and tablet
- [rules/](rules/README.md): rules reference, in our own words

## Build

Needs JDK 21 and the Android SDK ([dev-environment.md](dev-environment.md#setup-from-scratch)).

```sh
./gradlew :app:assembleDebug
```

This builds "Orrery dev", which installs beside the released app. A release build also needs a signing key.

On the project's dev machine, builds go through `tools/dev/gradle.sh` instead, which limits memory and needs Linux with systemd.
