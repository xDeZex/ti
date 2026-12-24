# Orrery

Orrery is a free Android app that keeps track of your game night: a companion for Twilight Imperium 4th edition. Put a tablet in the middle of the table, or use one phone, and everyone can see whose turn it is, who is ahead and why, and what comes next.

You still play with the board, the cards and the plastic. The app remembers things for you. It does not play the game, and it does not enforce the rules.

> Orrery is an unofficial, fan-made, free tool. It is not affiliated with, endorsed or sponsored by Fantasy Flight Games or Asmodee. Twilight Imperium is a trademark of Fantasy Flight Games.

**[Download the latest version](https://github.com/xDeZex/ti/releases/latest)** (Android 12 or newer) · [How to install](#install) · [Your first game](#your-first-game)

![Table view on a tablet lying flat: each player's name and points face their own seat, and the player whose turn it is has the End turn button](docs/images/table-view-tablet.png)

*A tablet flat on the table. Each player's tile faces their seat, and the one whose turn it is has the buttons.*

## What it helps with

**Before the game**
- Set up 3 to 8 players, to 10 or 14 points, with or without Prophecy of Kings and Thunder's Edge.
- Pick factions yourselves, draw them at random, or deal each player 2 or 3 to choose from. Each faction has a checklist of what to take and place.
- With 6 players, draft map slices, factions and seats, and get the finished map with a list of the tiles to take out of the box.
- Already have a map string? Paste it to see the galaxy.

**During the game**
- **Turns:** who picks a strategy card, whose turn it is, who is next, who has passed.
- **Secondaries:** who has followed the strategy card and who has not answered yet.
- **Points:** public and secret objectives, the custodians, Imperial and the rest, with a list of where each player's points came from.
- **Status phase:** every step in order, so nobody forgets to ready their cards.
- **Agenda phase:** voting order, votes, the result, and the laws in play.
- **Combat odds:** put in both fleets or ground forces and see who is likely to win.
- **Looking things up:** factions, technologies, units, objectives, planets, agendas, relics and more, in short summaries of our own.
- **If you want it:** each player's command tokens, trade goods, technologies, planets, leaders and relics. Skip this and the rest still works.

**After the game**
- A summary with points by round and time per player, which you can share as a picture.
- An archive of your games, with wins by player and by faction.

Everything you record during a game can be undone. If something looks against the rules, the app says why, and you can do it **Anyway**.

## Screenshots

The action phase, and the summary you can share (here from a game that was ended early):

<p><img src="docs/images/action-phase-tablet.png" alt="Action phase on a tablet: Cleo has the turn, Dan is next, and the turn order of six players is listed with their strategy cards" width="380"> <img src="docs/images/summary-tablet.png" alt="Summary: final standings, points by source, a chart of points by round, and time per player" width="380"></p>

On a phone: who follows a strategy card, the score, combat odds, and a drafted map:

<p><img src="docs/images/secondaries-phone.png" alt="Anna plays Politics; two players have answered, the others not yet" width="150"> <img src="docs/images/score-phone.png" alt="Standings of six players above a public objective and who has scored it" width="150"> <img src="docs/images/combat-phone.png" alt="Space combat with a 92 % chance for the attacker, above the units of both sides" width="150"> <img src="docs/images/draft-phone.png" alt="A finished draft: the galaxy map, and each player's seat, faction and slice" width="150"></p>

## Install

Orrery is not in an app store, so you install it from a file. You need a phone or tablet with Android 12 or newer.

1. On that device, open the [latest release](https://github.com/xDeZex/ti/releases/latest) and download **`orrery.apk`** (under *Assets*). You do not need the other files.
2. Open the downloaded file. Android may say that your browser is not allowed to install apps. Allow it in the settings it shows you, then go back.
3. Tap **Install**. Google Play Protect may warn about an app it does not know, or offer to scan it.

### Updates

Orrery looks for a new version when you start it, at most once a day. If there is one, the home screen shows **Update available**. Tap that, then **Update to** the new version. The first time, Android asks you to allow Orrery to install apps: allow it, go back and tap **Try again**. Android may also ask you to confirm. The app closes to update, so open it again afterwards.

It never installs anything unless you tap, and it never asks during a game. Your saved games stay. If a game is open, **Tools** and then **All games** takes you to the home screen.

## Your first game

One device is enough. Whoever sits closest can do the tapping, or pass it around. You can also use [several](#several-devices).

1. Tap **New game**. Choose the number of players, the points and your expansions.
2. Tap each player to enter a name, colour and faction, clockwise around the table. Mark who is **Speaker**, then tap **Start**. Open **Score** and use **Reveal an objective** for each public objective that lies face up.
3. **Strategy phase:** the app says who picks. Tap the card they take. When everyone has picked, tap **Start action phase**.
4. **Action phase:** tap **End turn** or **Pass**, or play a strategy card. For a strategy card, mark who follows, tap **Everyone's done**, and then **End turn**.
5. **Status phase:** tap who scored what, then **Scoring done**, and follow the steps.
6. **Agenda phase:** comes in once someone has the custodians token. When that happens, open **Score**, tap the player, and choose **Custodians token** under **Add points**.
7. When someone reaches the target, the app asks whether to end the game. After that, open **Game summary**.

**Table view** puts the turn in large type for the whole table. Open it from **Tools**. It starts upright, for a device that is propped up. If yours lies on the table, tap **Flat**, then **Shift** until each tile is in front of the right player.

Tapped the wrong thing? **Undo** is at the bottom of the screen. For older mistakes, open **Tools**, then **Timeline**.

## Several devices

A tablet in the middle and a phone for each player, or just two phones: they can all show and play the same game. They need the same Wi-Fi, or the hotspot of one of them, and Orrery on each.

1. On one device open the game, then **Tools**, **Several devices**, and share it.
2. On the others, point the camera at the QR code. If the camera offers no link: **Join a game** on the home screen, and tap the game or type the address and the code.
3. Say who plays on each phone. It then calls that player when it is their turn. Everyone can still tap everything.

If the device that shares the game leaves, another can go on with **Host from here**. A battle fought in a shared game is on all of them too, and each side can do its part on its own phone; for that every device needs a version of Orrery newer than 0.197.

## Good to know

- **It works offline.** The app uses the internet only to look for and download updates, from GitHub. Several devices talk to each other directly, over your own network.
- **No account, ads or tracking.** Games are saved only on your device. Nothing leaves it unless you share or export it. A game on several devices is saved on each of them, and what they send each other is encrypted.
- **Uninstalling deletes your games.** To keep a copy or move to another device, tap **All in the archive** on the home screen, then **Export all games**. On the other device, use **Import games** in the same place.
- **Combat odds are a guide.** The app lists the effects it does not count.
- **It is in English**, and only for Android.

Found a mistake, or is something missing? [Open an issue](https://github.com/xDeZex/ti/issues).

## For developers

Building the app, the architecture and the rules for changes are in [docs/](docs/README.md).

## Licence

[MIT](LICENSE). It covers our own code and wording only, not Twilight Imperium itself. Orrery contains no official art, logos, or card or rulebook text.
