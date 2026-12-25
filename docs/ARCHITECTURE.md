# Architecture

What the code cannot say about itself: what the app is for, how the parts fit together, and what is promised to games already saved. The module and legal rules are in [CLAUDE.md](../CLAUDE.md), the words in [CONTEXT.md](../CONTEXT.md), the screens in [UX.md](UX.md), one game on several devices in [SYNC.md](SYNC.md), the game's rules in [rules/](rules/README.md).

## Product rules

Orrery is the shared memory of a game evening: a tablet lying on the table, or one phone, that answers offline and at a glance whose turn it is, who is winning and why, and what happens next. These rules settle arguments:

1. **The cardboard is the truth.** The app records and advises; it never blocks. Anything that looks illegal gets a reason and an "Anyway".
2. **One tap for what happens every turn** (the budgets are in [UX.md](UX.md#the-flow)). Bookkeeping nobody asked for is optional and off by default.
3. **Every tap commits at once; undo replaces confirmation.** Undo and redo are always visible and name what they will undo. Only two dialogs come up unasked: whether to end the game when somebody would win, and whether to count the time after a long absence.
4. **Nothing is lost.** Each act is on disk before the screen changes. A killed process, a flat battery or an update resumes on the same screen.
5. **Offline always.** The internet is used only to check for and download an update. Devices that share a game talk to each other on the local network, and only when somebody asked for that ([SYNC.md](SYNC.md)).
6. **Never interrupt a game.** No update prompt, no sound but that of a turn timer the table switched on, and the screen stays on.
7. **It stays a board game.** Most of it is played off the screen. The app is there to make the game easier to play, to track what is happening and to keep a good pace, never to replace the board. Something is done in the app only if that makes it simpler, or if it is needed to keep devices in step or to time it. Nobody has to enter their hand, their resources or what they build, and nobody has to hold a device to play.

Out, and not prepared for: guest web pages, accounts, a server or play over the internet; Twilight's Fall; the Alliance team variant; units and fleets on the map; hands of action cards and promissory notes (in a battle a card is named only when it is played); enforcing rules; automating faction abilities, except in a battle that is played out (Combat odds, Fight it out); homebrew; iOS; translation.

## Modules

| Module | Kind | Holds | Depends on |
|---|---|---|---|
| `:catalog` | JVM | Typed game facts, the JSON data files, `Ruleset` | |
| `:game` | JVM | Log, events, state, reducers, queries, commands, advice | `:catalog` |
| `:combat` | JVM | Odds engine, and battles played step by step, with the form they are saved and shared in | `:catalog` |
| `:galaxy` | JVM | Hex map, map strings, draft | `:catalog` |
| `:store` | JVM | Game files, settings, the battle being played, what this device is to a shared game, export and import, statistics over files | `:game` |
| `:sync` | JVM | One game on several devices: the join code, the sealed channel, host and guest | `:game` |
| `:testkit` | JVM, tests only | Game scripts, seeded generators, fakes | `:game`, `:store` |
| `:app` | Android | Compose UI by feature, session, update, platform adapters | all |

No convention plugin: that is a whole build for a few lines. `FileSystem`, `Clock` and `Http` are interfaces passed in; `:app` has the real ones in `platform`, `:testkit` the fakes.

Not used, on purpose: Room, DataStore, Hilt, Koin, Navigation, ViewModel, material3-adaptive, kotlinx-datetime, Ktor, detekt, Konsist, Kover, Spotless, Kotest, Turbine, MockWebServer.

## A game is a log

One tap is one `Act`, a list of events; the state is the fold of the live acts.

- **Undo is linear.** A rewind is one undo record with a count, so it is saved whole or not at all; it never withdraws the first act. One undo is for the last thing the table did, so pauses that have ended since go along with it, still uncounted, and one redo brings them back with it: redo takes as many taps as undo did, the oldest act first. Where that last thing is "Left out", its time counts again. An old mistake is fixed by a correction event, never by removing a record from the middle.
- **`fold` and the reducers are total:** they never throw, and an event that makes no sense where it stands changes nothing.
- **A family's slice of the state changes only on its own events.** It may read the whole state. An effect across families is a query, or one act that carries events of both (Imperial: the card played and the points).
- **What can be derived is a query,** never stored twice: standings, initiative order, active seat, who owes a secondary, voting order, time per seat.
- **Screens pass commands, not events.** A `Command` is run on the state as it is at the tap; with events two quick taps would both act on the state last drawn. A command that must not repeat for the next player names what the screen showed (`endTurn(seat, turn)`), and the screen reads that from the state it drew, outside the command. Screens never touch the store.
- **Advice** is asked in `AdviceGate`: a screen calls `onAct` and never asks for it itself. The one exception is a sheet of the agenda (`Advised`), which would cover the gate's own.
- **The game never ends by itself.** A query says who would win, the UI asks, and an event records it. The phase is kept, so reopening simply continues play.
- **A secret is named only when scored;** until then a shared screen shows a count.
- **No ticking state.** Time per seat and phase comes from the times of the acts and "now".
- **The turn timer is a clock too.** What an act took goes to the decisions that waited for it (`deciding()`), first from the allowance, then from the bank, and then as time over; it never blocks anything, and it needs no tap the game does not record anyway. So a bank runs only where the record says who is being waited for; while a strategy card is followed, and until an agenda has its first vote, the table has one clock and no bank, as nobody has to be ticked off or entered. Its rules change from the act that sets them, so earlier time is not counted again. When an undo gives the move back, its clock goes on from where it stood; time itself is never given back, by an undo that moves nothing or by a device clock set back. It counts from record to record, undo and redo included, unlike the clocks per seat and phase. Whoever changes a bank names what the seat had been given (`given`), not the time shown, which runs, and whoever changes the rules or starts a clock again names the rules or the count of restarts shown: so two devices that give the same minute give one.
- **One source of time.** The clocks follow from the log alone: the order of its records, their `at`, and "now" from the same source as `at`. No device keeps or saves time of its own, so devices that hold the same log show the same. Whoever shares a game between devices has one of them order and stamp the records, and gives the others a `Clock` set to that one's time. Time out of sight, sounds and brightness are each device's own and never logged.

## Promises to saved games

Games on people's devices outlive every version of the app.

- **Once an event has been in a release, its name and meaning never change.** Every event has an explicit `@SerialName`. A new field needs a default, and a default never changes. A different meaning is a new event.
- **Reading is strict.** An unknown event or field, at any depth, makes its line unreadable. The game then opens **read-only up to that line** with a notice; nothing is skipped silently. So an app from before a new field opens a game that uses it read-only. Settings alone are read with unknown keys ignored.
- **One exception: a second `SecondaryAnswered` of a seat.** For the same card it replaces the first answer; versions up to v211 keep the first. Neither other way is better: a new event would make those versions open the game read-only, and taking the card back and playing it again would start its time anew. It is harmless because only the mark in the seat's row reads the answer: score, turn, timer and statistics are the same with either, and the card closes at the same time (`StrategicActionTest`). No command up to v211 writes a second answer. So nothing else may come to depend on `used`.
- **A torn last line is dropped and reported.**
- **The file only grows.** `games/<id>.jsonl` is a header line, then one record per line, each flushed to the disk before the new state is shown. Undone acts stay in it.
- **An export is the logs themselves,** one after the other, each starting with its header. Import reads the same.
- **Old grants keep their score.** A `VpGranted` with `capped` moves the score like a marker on the track: it stops at 0 and at the target, and what is cut off is gone. Every command writes `capped = true`. A grant without it, from before the field, adds to a sum that goes past both edges and is clamped only when shown.
- **Old revocations keep their score.** A `VpRevoked` with `emptied` also sets the score to 0 when it leaves the seat no grant. Commands write it only where the score would otherwise stay with an empty ledger. Without it, as in games from before the field, that score stays.
- **A card that moves is taken out and put in again.** A law that changes hands is a `LawRemoved` and a `LawEnacted` with the new holder in the act that moves its point. A vote put right later is saved the same way, with the points that follow, and the speaker token by a `SpeakerSet`, never as another `AgendaResolved`, so every version up to v207 reads it. So a directive, which has no card in play, keeps no trace of what its vote was put right to but those points and the token. A point moved without them, as versions up to v207 wrote it, leaves the law where it was.
- **An undo and a redo say more only where they do more.** `Redo.acts` is written where pauses come back along with an act, `Undo.counted` where time left out counts again though pauses were withdrawn before it. Without them, as in games from before the fields, a redo restores one act, and that time stays out.
- **A pick for somebody else names who picked.** Under Checks and Balances `StrategyCardPicked` has `by`, and the picks to come are counted by it. Without it, as in every other pick and in games from before the field, a card counts for whoever holds it.
- **A point put right from an earlier round names that round.** `VpGranted` has `round` where a tick takes the place of one just taken back that was scored in an earlier round, and the point then counts for that round. Without it, as in every other grant and in games from before the field, a point counts for the round it is given in. Versions before the field open such a game read-only from that line on.
- **A faction turned over readies its home planets by events of their own.** The act has a `PlanetExhaustedSet` for each one after the `SeatEdited`. A `SeatEdited` alone, as versions up to v215 wrote it, leaves them exhausted.
- **A saved draft is dealt again.** A galaxy draft in progress is kept as its settings, seed and picks. So the order of the `Random` calls in `Slices.kt` and `Draft.kt` is part of the format, and so is what they deal from: the factions with their names, and the tiles with their planets. Changing any of it silently changes drafts on devices, and no test sees that.
- **The turn timer's sums are never saved.** Banks and time used are worked out from the log each time, so what `deciding()` waits for, how `Decision` numbers it, how `charged()` shares time out and the limits of `TimerRules` are part of the format once released: changing any of them changes the banks of saved games.
- **Every saved log folds for ever.** `store/src/test/resources/logs` holds games as released versions wrote them, with the standings they showed (`SavedLogsTest`). When the format grows, add a real log written by the release that has it. Never edit one.

**Nothing is promised to a battle.** The one being played out is in `battle.json`, apart from the games and in no export, until it is done. The sides entered on the combat screen, each game's and home's, are beside it in `sides.json`; one that cannot be read is empty sides. The battle of each game that another replaced, or that was put away, is in `aside.json` until it is brought back: written there before `battle.json` or `battles/<id>.json` lets go of it, and one that cannot be read, or is of another `BATTLE_VERSION`, is none. Deleting a game takes all of its own with it. The file holds the start, the acts since and the state they led to. A start replays the acts; when this version cannot read them, or they lead elsewhere, the battle goes on from the saved state without steps back. When that cannot be read either, there is no battle and its screen leads back to the combat screen. `:store` keeps it as text, since it does not know `:combat`. That of a shared game is in `battles/<id>.json` instead, on each of its devices, and there only an app with the same `BATTLE_VERSION` shows it ([SYNC.md](SYNC.md#battles)).

**What this device is to a shared game** is in `sharing.json` ([SYNC.md](SYNC.md#built)): nothing of it is in a log or an export. A file that is there and cannot be read makes no game this device's own.

## Game facts

- `Ruleset` answers what the boxes and galactic events of one game change. By id it finds a fact through every box, for the names of what was recorded.
- New data files go to `catalog/src/main/resources/catalog/`. Each entry keeps its box, `current` and confidence fields; `ContractTest` holds what every file promises.
- What the rules reference marks as uncertain stays editable in the app and is never a block.

## Tests

- **No IO.** One exception: tests in `:app` that use `SharedEvening.kt`, such as the `Sync…Test` classes and `BattleSyncTest`, join whole apps over real sockets on the loopback. Otherwise files are Okio's `FakeFileSystem`, the network a fake `Http`, time a fake `Clock`, randomness seeded. Class-path resources may be read, and screenshot tests write images.
- JUnit 4 with `kotlin.test` assertions (Robolectric needs JUnit 4). Fakes, never mocks.
- **Domain tests are the bulk** and run in milliseconds: every reducer, query, command and advice, written against behaviour ("after the last pass the phase is Status") and not against private structure.
- **Scripts** (`:testkit`) build a log through the commands the UI uses. Whole scripted games at 3, 4, 6 and 8 seats are in `:game`.
- **Invariants** hold over seeded random acts (`InvariantsTest`).
- **Screens:** a tap sends the expected events; found by text or content description, never by position.
- **Screenshots:** each screen with fixed state on a phone and a tablet, inside the real app shell. More variants only where they can break: 8 seats with long names, the day theme for table view, font scale 1.3 on dense phone screens. How a golden is accepted: [dev-environment.md](dev-environment.md#screenshots).
- Kotlin warnings are errors in every module. A suppression carries its reason on the same line.
