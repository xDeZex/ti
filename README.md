# Orrery

Orrery is a free Android app that keeps track of your game night: a companion for Twilight Imperium 4th edition. Put a tablet in the middle of the table, use one phone, or let everyone join on their own, and you can all see whose turn it is, who is ahead and why, and what comes next.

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
- **Combat:** put in both fleets or ground forces, then roll the battle, or look up who is likely to win.
- **Battles:** in space and on the ground, let the app roll the dice, and choose your losses [round by round](#battles).
- **Turn timer, if you want one:** time for each turn, and a [time bank](#turn-timer) for the long ones.
- **Looking things up:** factions, technologies, units, objectives, planets, agendas, relics and more, in short summaries of our own.
- **If you want it:** each player's command tokens, trade goods, technologies, planets, leaders and relics. Skip this and the rest still works.

**After the game**
- A summary with points by round and time per player, which you can share as a picture.
- An archive of your games, with wins by player and by faction.

Everything you record in a game can be undone. If something looks against the rules, the app says why, and you can do it **Anyway**.

## Screenshots

The action phase, and the summary you can share (here from a game that was ended early):

<p><img src="docs/images/action-phase-tablet.png" alt="Action phase on a tablet: Cleo has the turn, Dan is next, and the turn order of six players is listed with their strategy cards" width="380"> <img src="docs/images/summary-tablet.png" alt="Summary: final standings, points by source, a chart of points by round, and time per player" width="380"></p>

On a phone: who follows a strategy card, the score, the odds of a fight, and a drafted map:

<p><img src="docs/images/secondaries-phone.png" alt="Anna plays Politics; two players have answered, the others not yet" width="150"> <img src="docs/images/score-phone.png" alt="Standings of six players above a public objective and who has scored it" width="150"> <img src="docs/images/combat-phone.png" alt="Space combat with a 92 % chance for the attacker, above the units of both sides" width="150"> <img src="docs/images/draft-phone.png" alt="A finished draft: the galaxy map, and each player's seat, faction and slice" width="150"></p>

## Install

Orrery is not in an app store, so you install it from a file. You need a phone or tablet with Android 12 or newer.

1. On that device, open the [latest release](https://github.com/xDeZex/ti/releases/latest) and download **`orrery.apk`** (under *Assets*). You do not need the other files.
2. Open the downloaded file. Android may say that your browser is not allowed to install apps. Allow it in the settings it shows you, then go back.
3. Tap **Install**. Google Play Protect may warn about an app it does not know, or offer to scan it.

### Updates

Orrery looks for a new version when you start it, at most once a day. If there is one, the home screen shows **Update available**. Tap that, then **Update to** the new version. The first time, Android asks you to allow Orrery to install apps: allow it, go back and tap **Try again**. Android may also ask you to confirm. The app closes to update, so open it again afterwards. While you share a game, the update waits for one more tap, on **Install**: the devices are disconnected until you open Orrery again.

It never installs anything unless you tap, and it never asks during a game. Your saved games stay. If a game is open, **Tools** and then **All games** takes you to the home screen.

## Your first game

One device is enough. Whoever sits closest can do the tapping, or pass it around. You can also use [several](#several-devices).

1. Tap **New game**. Choose the number of players, the points and your expansions.
2. Tap each player to enter a name, colour and faction, clockwise around the table. Mark who is **Speaker**, then tap **Start**. Open **Score** and use **Reveal an objective** for each public objective that lies face up.
3. **Strategy phase:** the app says who picks. Tap the card they take. When everyone has picked, tap **Start action phase**.
4. **Action phase:** tap **End turn** or **Pass**, or play a strategy card. For a strategy card, tap **Done** or **Skip** for each of the others, then **Everyone's done** and **End turn**.
5. **Status phase:** tap who scored what, then **Scoring done**, and follow the steps.
6. **Agenda phase:** comes in once someone has the custodians token. When that happens, open **Score**, tap the player, and choose **Custodians token** under **Add points**.
7. When someone reaches the target, the app asks whether to end the game. After that, open **Game summary**.

**Table view** puts the turn in large type for the whole table. Open it from **Tools**. It starts upright, for a device that is propped up. If yours lies on the table, tap **Flat**, then **Seats** until each tile is in front of the right player.

Tapped the wrong thing? **Undo** is at the bottom of the screen. For older mistakes, open **Tools**, then **Timeline**.

## Battles

<img src="docs/images/battle-phone.png" alt="Round 2 of a space battle: the attacker has rolled 5 hits, the defender's dice show 3, and the attacker chooses which ships take them" width="150" align="right">

You can roll a space or ground battle in the app instead of with your own dice. The screen opens without saying who is likely to win; **Odds**, at the top of that screen or under Tools, shows that if you want to know before you roll.

1. Open **Tools**, then **Combat**. Choose **Space** or **Ground**, who fights, and add the units on both sides; the app does not know what is on your board.
2. Tap **Start the battle**. The app goes through space cannon, anti-fighter barrage and the combat rounds, and either side can announce a retreat. On the ground it goes through bombardment, space cannon defence and the rounds.
3. With **Normal** dice, each side rolls in turn and you see every die. **Fast** rolls a round for both sides at once and shows only the hits.
4. Each side taps the ships or ground forces that take its hits. **Suggest** fills in a choice that you can change.

Some technologies, action cards and leaders can be switched on before the battle, under the modifiers. For anything else, use **Play a card** and enter what it does: reroll or change dice, add or cancel hits, and so on. The app does not remind you of cards. A wrong tap is taken back with **Undo** at the bottom of the screen, which on the battle screen undoes the battle and never the game (outside a game: **Step back** in the ⋮ menu).

The result is not written into the game: take the lost units off the board yourselves. You cannot enter the rolls of real dice.

<br clear="right">

## Turn timer

<img src="docs/images/timer-phone.png" alt="Cleo's turn with 8:00 left, taken from the bank, and a Pause button" width="150" align="right">

The timer is off until you turn on **Turn timer**, when you set up a game or later under **Tools**, **Timer**.

- Each turn has its own time, 5 minutes unless you change it. After that it draws on the player's **bank**, 10 minutes for the whole game. Time left over from a turn is not saved.
- Strategy picks, votes and secondaries have a shorter time. You can also add time to every bank each round.
- The device makes a sound and vibrates when time is running out. When the bank is empty, the timer shows how far over you are. It never ends a turn for you.
- **Pause** stops it for a break. It goes by what you tap, so a forgotten **End turn** costs time. It makes no sound while the app is closed or the screen is locked, but the time still counts.

<br clear="right">

## Several devices

<img src="docs/images/who-plays-phone.png" alt="The question Who plays on this phone, with Ben chosen and Anna on another device" width="150" align="right">

A tablet in the middle and a phone for each player, or just two phones: they can all show and play the same game. Each needs Orrery, version 0.207 or newer on all of them, and all must be on the same Wi-Fi or on the hotspot of one of them. No internet is needed. Guest Wi-Fi often keeps devices apart; use a hotspot then.

1. On one device open the game, then **Tools**, **Several devices**, **Share this game**.
2. On the others, point the camera app at the QR code and tap **Join the game**. For a friend who does not have Orrery yet, **Orrery is not on their phone yet?** on your screen shows a QR code to the download. iPhones cannot join, and nobody has to: one device is enough. If the camera offers no link, tap **Join a game** on the home screen, choose the game or type its address, and type the code.
3. Say who plays on each phone. It then calls that player when it is their turn. For calls while the app is closed, allow notifications.

- **Everyone can tap everything**, for any player. If two people tap at once, the first one counts.
- **The timer** is the same on every device, and a phone only signals for its own players.
- **Battles** are on every device too, and each side can roll and choose losses on its own phone.
- **If a device loses contact**, it still shows the game but takes no taps until it is back. If the one that shares is gone for good, another can go on with **Host from here**, which is offered after half a minute.

<br clear="right">

## Good to know

- **It works offline.** The app uses the internet only to look for and download updates, from GitHub. There is no server of ours.
- **No account, ads or tracking.** Games are saved on your device, and leave it only if you export or share them.
- **Sharing a game with other devices** opens it on your local network, and only then does the app accept connections:
  - The devices talk to each other directly, and what they send is encrypted with a key made with the code.
  - Others on the network can see that a device is sharing an Orrery game and its address there, but no names and nothing from the game.
  - Anyone with the code can see and change the whole game, so give it only to your table. **New code** shuts out everyone who does not have the new one.
  - Every device that joins keeps its own copy of the game, also after it leaves.
  - Sharing goes on in the background, with a notification, until nothing has happened for up to 3 hours. It starts again when you come back to the game. **Stop sharing** ends it.
- **Uninstalling deletes your games.** To keep a copy or move to another device, tap **All in the archive** on the home screen, then **Export all games**. On the other device, use **Import games** in the same place.
- **The combat odds are a guide.** The app lists the effects it does not count, and gives no odds for ships that are already damaged.
- **It is in English**, and only for Android.

Found a mistake, or is something missing? [Open an issue](https://github.com/xDeZex/ti/issues).

## For developers

Building the app, the architecture and the rules for changes are in [docs/](docs/README.md).

## Licence

[MIT](LICENSE). It covers our own code and wording only, not Twilight Imperium itself. Orrery contains no official art, logos, or card or rulebook text.
