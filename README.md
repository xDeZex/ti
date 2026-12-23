# Orrery

Unofficial table companion: a free Android app that is a companion for Twilight Imperium 4th edition.

Orrery is an unofficial, fan-made, free tool. It is not affiliated with, endorsed or sponsored by Fantasy Flight Games or Asmodee. Twilight Imperium is a trademark of Fantasy Flight Games.

## What it does

A tablet on the table, or one phone, keeps track of your game evening and works offline.

- **Set up** 3 to 8 players, with factions, expansions and the points target.
- **Run the rounds:** strategy picks, turns, secondaries, passing, status and agenda phases, and the Thunder's Edge expedition board. Every tap can be undone.
- **Keep score:** objectives, other victory points, and who wins.
- **Table view:** large, with a clock per player. It can turn each player's tile towards their seat.
- **Player sheets:** tokens, technologies, planets, leaders, relics and notes.
- **Look things up:** combat odds, and a reference for factions, technologies, units, planets and cards.
- **Afterwards:** a timeline, corrections, a summary to share as a picture, and an archive of games with statistics.
- **Before:** a galaxy map from a map string, and a draft of factions, seats and map slices.

It records and advises. It never stops you: what looks against the rules gets a reason and an "Anyway" button.

## Screenshots

Rendered by the app's own tests, with made-up players.

<img src="app/src/test/screens/table-flat-6-tablet.png" alt="Table view, seats turned towards the players" width="420">
<img src="app/src/test/screens/table-stand-6-tablet.png" alt="Table view, standing" width="420">
<img src="app/src/test/screens/score-tablet.png" alt="Scoring" width="420">
<img src="app/src/test/screens/summary-tablet.png" alt="End-of-game summary" width="420">

<img src="app/src/test/screens/now-phone.png" alt="The action phase on a phone" width="200">
<img src="app/src/test/screens/secondaries-phone.png" alt="Secondaries after a strategy card" width="200">
<img src="app/src/test/screens/combat-phone.png" alt="Combat odds" width="200">
<img src="app/src/test/screens/galaxy-homes-phone.png" alt="Galaxy map" width="200">

## Install

Needs Android 12 or newer. Orrery is not in an app store.

1. On the device, open the [latest release](https://github.com/xDeZex/ti/releases/latest) and download `orrery.apk`.
2. Open the file. Android may say that your browser is not allowed to install apps. Follow it to the settings, allow it, and go back.
3. Tap **Install**. Play Protect may warn about an app it does not know, or offer to scan it.

### Updates

Orrery looks for a newer release when it starts, at most once a day. **About** has **Check for updates**. It never offers an update inside a game.

When there is one, the home screen shows **Update available**. Tap it, then **Update to** the new version. The first time, Android needs you to allow Orrery to install apps. Android may also ask you to confirm the update. The app closes to install it; open it again.

### Your games

Games are saved on the device only. There is no account and no cloud backup, and uninstalling the app deletes them. The network is used only to look for and download updates.

To keep a copy or move games to another device, tap **All in the archive** on the home screen. Choose **Export** in a game's menu, or tap **Export all games**, and save the file. On the other device, tap **All in the archive** and then **Import games**.

## Build

Needs JDK 21 and the Android SDK ([docs/dev-environment.md](docs/dev-environment.md)).

```sh
./gradlew :app:assembleDebug
```

This builds "Orrery dev", which installs beside the released app. A release build also needs a signing key.

On the project's dev machine, builds go through `tools/dev/gradle.sh` instead, which limits memory and needs Linux with systemd.

## Docs

- [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md): product rules, architecture and the promises to saved games
- [docs/UX.md](docs/UX.md): the rules and the flow of the screens
- [CONTEXT.md](CONTEXT.md): glossary
- [docs/dev-environment.md](docs/dev-environment.md): tools, workflows and screenshots
- [docs/on-real-devices.md](docs/on-real-devices.md): the checks that need a real phone and tablet
- [docs/rules/](docs/rules/README.md): rules reference, in our own words

## Licence

[MIT](LICENSE), covering our code and wording only.
