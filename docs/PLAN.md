# PLAN: Orrery, a table companion for Twilight Imperium 4

The one plan that is executed. Judged from draft plans on 2026-12-23; the drafts and the reasons are kept outside the repo. An implementer needs this file, `docs/rules/` (the rules reference, part of the repo), `docs/dev-environment.md` and the code. Where this file and another disagree, this file wins.

S0.1 is built; the rest is not. Items marked **[prove]** are assumptions that the named package must confirm or replace, and report.

## 1. Product

**Orrery** is the shared memory of a game evening: a tablet lying on the table (or one phone) that answers, offline and at a glance, whose turn it is, who is winning and why, and what happens next.

- App name **Orrery**, subtitle "unofficial table companion". Application id `io.github.xdezex.orrery` (debug builds: suffix `.dev`, name "Orrery dev"). Kotlin root package `orrery`. The repo stays `xDeZex/ti`, public.
- Icon: a brass ring with eight seat dots on ink, one dot filled. Vector, adaptive, our own.
- Free, sideloaded, no Play listing, no accounts, no analytics, no ads, no donations.

Product rules. They settle arguments in every package:

1. **The cardboard is the truth.** The app records and advises; it never blocks. Anything that looks illegal gets a reason and an "anyway".
2. **One tap for what happens every turn.** Tap budgets: end turn 1, strategy pick 1, score a public objective 1, cast a vote 3. Bookkeeping nobody asked for is optional and off by default.
3. **Every tap commits at once; undo replaces confirmation.** Undo and redo are always visible and name what they will undo. The only interrupting dialog in play is "X has 10. End the game?".
4. **Nothing is lost.** Each action is on disk before the screen changes. A killed process, a flat battery or an update resumes on the same screen.
5. **Offline always.** The network is used only for the update check and download.
6. **Never interrupt a game.** No update prompt, no sound, screen stays on.

### Legal rules (binding on every package)

The publisher's fan policy does not permit apps, so these limits are strict:

- No official art, logos, icons, card frames, fonts or scans. No verbatim card or rulebook text: names and numbers are facts, every sentence is ours and short.
- The game's title is never in the app name, icon, application id or the leading title of the README. It appears only descriptively ("a companion for Twilight Imperium 4th edition").
- The About screen and README carry: "Orrery is an unofficial, fan-made, free tool. It is not affiliated with, endorsed or sponsored by Fantasy Flight Games or Asmodee. Twilight Imperium is a trademark of Fantasy Flight Games."
- All game facts live in `:catalog` and nowhere else, so they can be removed in one place.
- Code licence: MIT (`LICENSE`), with a line that it covers our code and wording only.

### Scope

**In** (each line is a work package in section 9):

| Area | What |
|---|---|
| Setup | 3-8 seats in table order, names, colours, factions (30, Keleres variants), speaker, boxes (PoK and Thunder's Edge as independent switches), 10 or 14 VP, galactic events, "same group as last time", per-faction setup checklist |
| Round | Strategy picks with trade goods on unpicked cards, initiative, turns, strategic action with **who still owes a secondary**, pass, status checklist, speaker, agenda gate |
| Scoring | Objectives reveal and score, secrets by count, a VP ledger with sources, points that move or are lost, win and tie rules |
| Agenda | Voting order, votes, riders and predictions, outcome, laws in play |
| Table view | Flat (each seat tile faces its player) and Stand, night and day themes, clocks per player and phase, pause, keep awake and dim |
| Player sheets | Counters, technologies with a "what can I research" helper, optional planets, leaders, relics, notes |
| Combat odds | Space and ground, unit abilities, upgrades, common modifiers, swap sides, stop after N rounds |
| Reference | Searchable factions, technologies, units, objectives, strategy cards, planets, agendas, in our words |
| Thunder's Edge | Expedition board, breakthroughs, Fracture roll, Styx, galactic events |
| History | Timeline, rewind, corrections, end-of-game summary with charts, share as image |
| Archive | Game list, statistics over games, export and import |
| Galaxy (stretch) | Map string viewer with a tile pull list; faction, seat and slice draft |
| Delivery | Signed releases from `main`, in-app update |

**Out, and not prepared for:** joined phones, guest web pages or any network play (cannot be checked with one emulator at a time, and doubles the UI); Twilight's Fall; the Alliance team variant; units and fleets on the map; action-card and promissory hands; enforcing rules; automating faction abilities; homebrew; iOS; translation (the app is English).

**Cut order if the session runs short:** G1, then L1, then E1. Z1 (final hardening) is never cut.

## 2. Rules facts every package relies on

`docs/rules/*.md` is the reference. These points were re-checked on 2026-12-23 against community rules sites (the official PDFs could not be read raw) and correct or sharpen it:

- Strategy picks: clockwise from the speaker; 3-4 players take two cards each, the second round again from the speaker; 5-8 take one. No special rule for 7-8 players. Unpicked cards gain 1 trade good.
- Initiative: lowest card number; with two cards the lower counts; the Naalu token is 0. It orders action turns and status-phase steps, **not** voting or secondaries.
- Secondaries: other players clockwise from the active player's left; passed players may still take part.
- Pass: only once all own strategy cards are exhausted (advice, not a block).
- Status scoring: in initiative order, at most 1 public and 1 secret each; publics need every home-system planet.
- Agenda: starts the round custodians is removed. Voting starts left of the speaker, speaker last. **Argent votes first, even when speaker. Nekro does not vote.** The speaker decides ties **and when nobody voted**. Points gained at the same moment in the agenda phase resolve in speaker order, in the action phase in initiative order.
- Game end: at once at the target; several at once: earliest in initiative, or nearest the speaker clockwise when no cards are held. Also when an objective must be revealed and none remains: most VP, ties by initiative.
- Thunder's Edge: playable without PoK (then no leaders, mechs, exploration); 7-8 players need PoK. Construction and Warfare are replaced; the new Warfare secondary costs a strategy token. Expedition: six slices, one per turn at the end of a turn, first claim gives the breakthrough; Fracture enters on a d10 roll of 1 or 10 when a breakthrough is gained and it is not yet in play.
- Space combat order: space cannon offence, anti-fighter barrage (first round only), announce retreats (defender first), roll, assign hits, retreat.

Unverified and therefore **editable in the app, never hard-coded as a block**: every Thunder's Edge card value, galactic event effects, starting trade goods with five players, Custodia Vigilia and Tiamat values. No official rules reference newer than 2.0 (2020) exists as far as found.

## 3. Glossary (S0.1 copies this to `CONTEXT.md`; code uses these words)

| Word | Meaning |
|---|---|
| Seat | A place at the table, numbered clockwise from 0. Holds a player name, colour and faction |
| Speaker | The seat holding the speaker token |
| Initiative | Turn order derived from strategy cards |
| Act | One thing a person did in the app; undone as one |
| Event | One fact inside an act (`TurnEnded`, `VpGranted`) |
| Log | A game's ordered records: acts, undo and redo markers |
| Grant | One entry in the VP ledger: seat, source, points |
| Advice | A typed warning about an act that looks against the rules; never an error |
| Ruleset | The boxes, VP target and galactic events of one game; answers "which cards, how many picks, which limits" |
| Catalog | All game facts, loaded from data files |
| Sheet | What the app tracks for one seat beyond turns and VP |
| Panel | The part of the Now screen for one phase |

## 4. Architecture

### Modules

| Module | Kind | Holds | Depends on |
|---|---|---|---|
| `:catalog` | JVM | Typed game facts, the JSON data files, `Ruleset` | serialization |
| `:game` | JVM | Log, events, state, reducers, queries, commands, advice | `:catalog` |
| `:combat` | JVM | Odds engine | `:catalog` |
| `:galaxy` | JVM | Hex map, map strings, draft | `:catalog` |
| `:store` | JVM | Game files, settings, export and import, statistics over files, on Okio | `:game` |
| `:testkit` | JVM, test use only | Game scripts, seeded generators, fakes | `:game`, `:store` |
| `:app` | Android | Compose UI by feature, session, update, platform adapters | all |

Seven modules, no convention-plugin build. Each JVM module's `build.gradle.kts` is about a dozen lines and may repeat the others'.

### Module rules

1. JVM modules have no Android import, no wall clock, no `Dispatchers`, no file system or network of their own, and no global mutable state. Time is a `Long` of epoch milliseconds passed in; randomness is a `kotlin.random.Random` passed in.
2. `:combat` and `:galaxy` do not depend on `:game`. `:game` does not depend on `:store`.
3. In `:app`, a feature package under `orrery.app.ui.<feature>` imports `orrery.app.ui.design`, the JVM modules and `orrery.app` root types, and **never another feature package**. Features meet only in `Nav.kt`, which hands one feature's composable to another as a lambda slot (the agenda panel into Now, the tool list into Tools). `tools/ci/arch.sh` (grep, no Gradle) enforces rules 1 and 3 in CI.
4. Screens are `@Composable fun XScreen(state, onAct, ...)` with plain parameters. All logic a test could want is a query or command in a JVM module; a composable only lays out and forwards taps.
5. No DI framework and no `androidx.lifecycle.ViewModel`. `AppGraph` (created in `Application`) builds the stores and the one `GameSession`; other state holders are plain classes. The activity handles its own configuration changes.
6. Navigation is a hand-kept back stack: a `SnapshotStateList<Screen>` of a sealed `Screen` type in `Nav.kt` with `BackHandler`. The open game and screen are saved in settings, so a cold start returns there.
7. Text: the app is English. Advice and act summaries are worded in `:game`; other UI text is Kotlin string literals in the feature. `strings.xml` holds only the app name.
8. One holder per fact: a rule number or card value appears in `:catalog` data or one `Ruleset` function, never in a composable.

### Source layout and ownership roots

```
gradle/libs.versions.toml  settings.gradle.kts  build.gradle.kts  gradle.properties   S0.1, then coordinator only
.github/workflows/  tools/ci/  tools/dev/  signing/                                   S0.1, then coordinator only
catalog/src/main/resources/catalog/*.json
catalog/src/{main,test}/kotlin/orrery/catalog/
game/src/main/kotlin/orrery/game/log/         Record, GameLog, fold, GameState
game/src/main/kotlin/orrery/game/event/       one file per family (sealed types must share this package)
game/src/main/kotlin/orrery/game/{setup,round,score,agenda,sheet,frontier,clock}/
game/src/test/kotlin/orrery/game/<same>/
combat/  galaxy/  store/  testkit/            src/{main,test}/kotlin/orrery/<module>/
app/src/main/kotlin/orrery/app/               App, MainActivity, AppGraph, GameSession, Nav
app/src/main/kotlin/orrery/app/{update,platform}/
app/src/main/kotlin/orrery/app/ui/design/
app/src/main/kotlin/orrery/app/ui/{home,setup,now,score,players,tools,agenda,table,combat,reference,frontier,timeline,archive,galaxy,about}/
app/src/test/kotlin/orrery/app/...            mirrors main; screenshots in <Feature>Shots.kt
```

S0.2 creates **every** package above with a stub (an empty state, an event family with no members yet, a placeholder screen already listed in `Nav.kt`). After S0.2 a package adds files only under its own roots; a work package's "owns" column in section 9 is exhaustive. A change outside it goes to the coordinator as a small commit merged before the package continues.

## 5. Domain model contract

S0.2 implements this exactly; later packages extend it only by adding members inside their own family.

### Log and undo

```kotlin
// orrery.game.log
@Serializable sealed interface Record { val at: Long }                       // epoch ms from the injected clock
@Serializable @SerialName("act")  data class Act(override val at: Long, val events: List<GameEvent>) : Record
@Serializable @SerialName("undo") data class Undo(override val at: Long, val acts: Int = 1) : Record   // withdraws the latest `acts` live acts
@Serializable @SerialName("redo") data class Redo(override val at: Long) : Record   // restores the latest withdrawn act, one at a time

class GameLog(val records: List<Record>) {
    val liveActs: List<Act>            // records with undo and redo applied
    val canUndo: Boolean; val canRedo: Boolean   // redo is possible until the next Act
    operator fun plus(record: Record): GameLog
}
fun fold(catalog: Catalog, acts: List<Act>): GameState    // total: never throws, for any act list
```

- Undo is linear. "Rewind to here" in the timeline is one undo record with a count, so it is saved whole or not at all; it never withdraws the first act. Redo then restores one act at a time, the oldest first, as after that many single undos. An old mistake is fixed by a **correction event** (`VpGranted` with source `Manual`, `SpeakerSet`, `ActiveSeatSet`, `PassedSet`, `StrategyCardsSet`, `CounterSet`), never by removing a record from the middle.
- The file only grows. Undone acts stay in it.
- The first act of every game holds exactly one `GameCreated`.

### Events, state, reducers

```kotlin
// orrery.game.event, one file per family
@Serializable sealed interface GameEvent
@Serializable sealed interface SetupEvent    : GameEvent   // GameCreated, SeatEdited, RulesetEdited, EliminatedSet
@Serializable sealed interface RoundEvent    : GameEvent   // StrategyCardPicked, StrategyCardsSet, StrategyCardsRenamed, StrategyCardPlayed, SecondaryAnswered, SecondariesClosed,
                                                           // TurnEnded, Passed, PhaseEntered, StatusStepDone, SpeakerSet, NaaluTokenSet, ActiveSeatSet, PassedSet, TurnKept
@Serializable sealed interface ScoreEvent    : GameEvent   // ObjectiveRevealed, ObjectiveRemoved, VpGranted, VpRevoked, SecretCountSet, GameEnded, GameReopened
@Serializable sealed interface AgendaEvent   : GameEvent   // AgendaOpened, RiderPlayed, VoteCast, VoteChanged, AgendaResolved, LawEnacted, LawRemoved
@Serializable sealed interface SheetEvent    : GameEvent   // CounterSet, TechGained, TechLost, PlanetGained, PlanetLost, PlanetExhaustedSet, LeaderSet, RelicGained, RelicLost, NoteSet
@Serializable sealed interface FrontierEvent : GameEvent   // SliceClaimed, BreakthroughSet, FractureRolled, FractureOpenSet
@Serializable sealed interface ClockEvent    : GameEvent   // ClockPaused, ClockResumed, TimeAway

// orrery.game.log
data class GameState(
    val setup: SetupState, val round: RoundState, val score: ScoreState, val agenda: AgendaState,
    val sheets: SheetsState, val frontier: FrontierState, val clock: ClockState,
)
```

- Each family package holds: its state slice, `internal fun reduce(state: GameState, event: XEvent, at: Long): XState`, **queries** (extension functions on `GameState`), **commands** (functions that return `List<GameEvent>` for one tap, such as `GameState.endTurn()`), `advise`, and `summary`.
- A slice changes only on its own family's events. It may **read** the whole state. An effect across families is a query (the agenda gate asks `score` whether custodians was granted), or one act that carries events of two families (Imperial: `StrategyCardPlayed` and `VpGranted`).
- The `when` over families in `fold` is written once, in S0.2.
- Reducers are total: an event that makes no sense in the current state (a revoke with no grant) changes nothing.
- Derived facts are queries, never stored twice: standings, initiative order, active seat, who owes a secondary, voting order, votes available, time per seat.

```kotlin
fun advise(state: GameState, ruleset: Ruleset, events: List<GameEvent>): List<Advice>   // empty = fine
data class Advice(val code: String, val text: String)        // text is ours, one sentence
fun summary(state: GameState, act: Act): String              // "Ben ended turn", for undo bar and timeline
```

`AdviceGate` in `:app` stands where `Nav` hands out the way to act: an act that `advise` speaks against waits under one sheet for "Anyway" or "Cancel". A screen calls `onAct` and never asks for advice itself.

### Types

- Value classes for every id: `SeatId(Int)`, `GameId(String)`, `FactionId`, `StrategyCardId`, `ObjectiveId`, `TechId`, `PlanetId`, `UnitId`, `AgendaId`, `GrantId`.
- `Seat(id, name, color: PlayerColor, faction: FactionId?)`. `PlayerColor` has eight values (red, blue, green, yellow, purple, black, orange, pink), each with a fixed glyph.
- `Phase { Strategy, Action, Status, Agenda }`.
- VP: `VpGranted(grant: GrantId, seat, source: VpSource, points: Int, capped: Boolean = false)` and `VpRevoked(grant)`. `VpSource` is sealed: `Objective(id)`, `Custodians`, `Imperial`, `Named(vpSourceId)` for the entries of `vp-sources.json`, `Manual(note)`. A point that moves is a revoke and a grant in one act. A seat's score moves like a marker on the table's track: a grant moves it from where it stands, and it stops at 0 and at the target. What is cut off is gone, though the grant keeps its points as given. A revoke takes back what the grant moved, or the full points where a losable card leaves its player. Every command writes `capped = true` for this; a grant without it, from before the field, adds to a sum that goes past both edges and is clamped only when shown, so that saved games keep their scores.
- The game never ends by itself: the query `contender()` reports who would win, with ties by the order of the phase the points arrived in (`RoundState.orders` keeps how each phase ended); the UI asks; `GameEnded(seat)` records it in the score and `isOver()` asks for it. Once over nobody is active and the round stands still; the phase is kept, so `GameReopened` simply continues play.
- Secrets on a shared screen are a count per seat (`SecretCountSet`); a secret is named only when scored.
- Time: no ticking state. Time per seat and phase is computed from act timestamps and the clock events, given "now".

### Ruleset and catalog

```kotlin
// orrery.catalog
@Serializable data class RulesetConfig(val pok: Boolean, val thundersEdge: Boolean, val vpTarget: Int, val galacticEvents: Set<String>)
class Ruleset(val config: RulesetConfig, private val catalog: Catalog) {
    fun strategyCards(): List<StrategyCard>      // the right Construction and Warfare for the boxes
    fun picksPerSeat(seats: Int): Int
    fun factions(): List<Faction>; fun objectives(): List<Objective>; fun technologies(): List<Technology>  // and so on
    fun faction(id): Faction?; fun objective(id): Objective?; ...   // by id through every box, for names and values of what was recorded
    val hasLeaders: Boolean; val hasBreakthroughs: Boolean
    fun limits(...): Limits                      // publics and secrets per status phase, secret cap; galactic events adjust them
}
```

- No `if (thundersEdge)` outside `Ruleset`.
- The nine data files have moved from `docs/rules/data/` to `catalog/src/main/resources/catalog/`; `docs/rules/*.md` stay where they are and link there. New data files go straight there.
- `Catalog.load()` reads the class-path resources once; in the app, off the main thread before the first screen. The resources survive R8 (the smoke looks for a card name in the release build).
- Every entry keeps its `expansion`/`set`, `current` and confidence fields. The contract test checks: unique ids, every reference resolves, counts per box match `_meta`, every summary is at most 200 characters.

### Persistence (`:store`)

- `games/<gameId>.jsonl`. Line 1 is the header `{"schema":1,"gameId":"..."}`; each further line is one `Record`. A record is appended and flushed before the session publishes the new state.
- `Json { encodeDefaults = false; classDiscriminator = "t" }`, strict: an unknown field in the header or in a record, at any depth, makes its line unreadable. Settings alone are read with unknown keys ignored. Every event has an explicit `@SerialName`.
- **Once an event has been in a release its name and meaning never change.** New optional fields with a default are allowed (an app from before the field opens a game that uses it read-only); a default never changes; a different meaning is a new event.
- Loading: a torn last line is dropped and reported. A line that cannot be decoded (a newer app's event or field) opens the game **read-only up to that line** with a notice; nothing is skipped silently.
- At the end of each wave the coordinator saves one real log from the emulator run to `store/src/test/resources/logs/` with its expected standings; a test folds every saved log forever.
- `settings.json` holds theme, table view, last open game and screen, last update check, last group.
- Export is the log itself: a `.orrery` file is one or more logs one after the other, each starting with its header line. Import reads the same.
- `FileSystem`, `Clock` (a `fun interface` returning `Long`) and `Http` are interfaces passed in. `:app/platform` has the real ones; `:testkit` has the fakes.

### Session (`:app`)

`GameSession` holds `StateFlow<SessionState>` (log, `GameState`, catalog, ruleset, read-only flag). `perform(command: Command)` runs the command on the current state and appends what it gives as an `Act`, nothing for an empty list. `typealias Command = GameState.() -> List<GameEvent>` (`orrery.game.log`): screens hand over the command and not the events, or two quick taps would both act on the state last drawn; a command that must not repeat for the next player names what the screen showed (`endTurn(seat)`). `undo(steps = 1)` appends one record for as many acts as can be withdrawn and `redo()` one; a new act is folded onto the current state, an undo or redo refolds the log. Screens never touch the store.

## 6. UI and design rules

Structure, hierarchy and flow are in [UX.md](UX.md): where things stand, which form an act takes, when a button is brass, the screens, the components of `ui/design` and the motion. Here are the identity and the limits every screen holds.

Identity **Orrery**: a brass instrument on deep ink. No space art and no imitation of the game's frames, icons or card colours.

| Token | Night theme (default) | Day theme, for lamp glare on a flat screen |
|---|---|---|
| Background | ink `#0E1116` | paper `#F4F0E6` |
| Group ground, dock, destinations | `#151B24` | `#FBF8F1` |
| Tappable rows, tiles, chips | `#202834` | `#FFFFFF` with a 1 dp outline |
| Tonal button | `#2C3644` | `#E6DFCF` |
| Selected | `#3A4454` | `#D8D1C0` |
| Text | `#F1EDE4` | `#14181F` |
| Brass | `#D9A441` | `#8A5E00` |

| Token | Value |
|---|---|
| Player colours | Only on things that belong to a player, **always with the glyph and the name**. Black is a light outline with hatching |
| Glyphs | Our own eight: triangle, ring, bar, cross, diamond, chevron, square, dot |
| Type | Barlow Condensed SemiBold for names and numerals (tabular figures), Barlow for text. Both SIL OFL, bundled with `OFL.txt` |
| Never | Blur, blend modes, gradients with alpha, shadows as decoration (some tablet GPUs garble blur and blend modes), long-press or swipe as the only route, sound |

**Signature element: the initiative ring.** Seats on a ring in turn order; the active seat is a filled arc, the next an outline, passed seats sit inward without fill. A small ring is the phone header.

Sizes and windows:

- Layout follows window width, never device type: **compact** below 600 dp (bottom bar, one task per screen), **expanded** from 840 dp (left rail, two panes). Between them, compact rules with wider margins. Own three-line helper, no adaptive library.
- On expanded, glance text (active player, VP, round) at least 72 sp, seat names at least 36 sp (a name too long for its tile shrinks, to six tenths at most, rather than being cut), touch targets at least 64 dp. On compact, targets at least 48 dp. Text contrast at least 4.5:1.
- In a game the screen stays on; after 2 minutes without touch the window dims; any touch restores it. Battery below 25 % shows a quiet mark.
- Target SDK 36 on Android 16 means edge to edge is forced and large screens ignore orientation locks: every screen handles insets and both orientations.

A component that several features use is in `ui/design` and in [UX.md](UX.md) section 3; one that a single feature uses stays in that feature. `ui/design/Key.kt` alone draws an outlined button: the keys of steppers and number pads.

## 7. Testing rules

- **No IO in tests.** Files are Okio `FakeFileSystem`, the network is a fake `Http`, time is a fake `Clock`, randomness is seeded. Stated exceptions: tests may read class-path resources (the catalog, saved logs), and screenshot tests write images.
- JUnit 4 with `kotlin.test` assertions everywhere (Robolectric needs JUnit 4). Fakes, never mocks. No mocking library, no property-testing library.
- **Domain tests are the bulk** and run in milliseconds: every reducer, query, command and advice, written against behaviour ("after the last pass the phase is Status"), not against private structure.
- **Scripts** (`:testkit`): `game(seats = 6) { pick(ANNA, Trade); endTurn(); score(BEN, objective) }` builds a log through the same commands the UI uses. Whole scripted games at 3, 4, 6 and 8 seats live in `:game` tests and grow with each wave.
- **Invariants over seeded random acts** (`:testkit` generator, fixed seeds): `fold` never throws; undo then redo gives the same state; encode then decode gives the same log; a `capped` grant moves the score by its points and stops at 0 and the target, and with only older grants a score equals their clamped sum; the active seat has not passed.
- **Store**: torn line, unknown event, saved logs from earlier waves.
- **Update**: newer, same, older, bad hash, wrong size, offline; with canned `Http` and a fake clock.
- **Screens** (`:app`, Robolectric at SDK 36): a tap sends the expected events; found by text or content description, never by position. One test file per feature.
- **Screenshots** (Roborazzi on Robolectric, in `<Feature>Shots.kt`): each screen with fixed state at phone 411x914 dp 420 dpi portrait and tablet 1280x800 dp 240 dpi landscape, inside the real app shell. Extra variants only where they can break: 8 seats with long names, day theme for Table view, font scale 1.3 on dense phone screens.
  - The goldens are pictures CI rendered, in `app/src/test/screens/`; CI verifies them. How a change is accepted: `docs/dev-environment.md`. The author looks at their own images before pushing, and the reviewer looks at the artifact `screens-changed`.
- **Tap budgets and target sizes** are screen tests (Z1 completes them).
- Kotlin warnings are errors in every module. A suppression carries its reason on the same line.

## 8. Tools, CI/CD, signing, versions, update

### Versions

An earlier candidate set (Kotlin 2.5.0, AGP 9.5.3, Gradle 9.9.4, compile SDK 37.2, target 37) built a debug app, but Kotlin 2.5.0 is three weeks old, lists support only up to AGP 9.4.1, and Google's R8 table stops at Kotlin 2.4. We ship R8-minified, so that is the wrong place to be first.

| Tool | Version | Note |
|---|---|---|
| JDK | 21 | via `tools/dev/env.sh` |
| Kotlin / AGP / Gradle | **2.4.21 / 9.3.3 / 9.7.0** | the newest set inside both vendors' tables. AGP 9 has Kotlin built in: do not apply `org.jetbrains.kotlin.android`; apply `org.jetbrains.kotlin.plugin.compose` and `...plugin.serialization` |
| compileSdk / targetSdk / minSdk | **36 / 36 / 31** | 36 matches Robolectric, the emulator image and both devices (Android 16). Target 36 keeps silent self-update on Android 16 and 17 |
| Compose BOM | **2026.06.01** (Compose 1.11.4) | the newest whose libraries accept compile SDK 36; from 2026.09.00 on they require 37. activity-compose 1.13.1 |
| kotlinx-serialization-json / coroutines | 1.13.0 / 1.11.0 | |
| Okio and okio-fakefilesystem | 3.18.2 | |
| Robolectric / Roborazzi | 4.18.1 / 1.82.0 | Roborazzi works with built-in Kotlin |
| JUnit | 4.13.2 | |
| ktlint | 1.8.0, the stand-alone CLI | not 2.0.0 (two weeks old). No Spotless, no Gradle run to format |
| Actions | checkout v7, setup-java v6, cache v6, upload-artifact v7, reactivecircus/android-emulator-runner v2.38.0 | pinned by commit SHA; release is made with `gh` |

S0.1 proved this set: it builds, tests under Robolectric, minifies, and the minified app starts on the runner's emulator. The version catalog changes only through the coordinator. The JVM modules compile against Java 17 (`-Xjdk-release`), because they also run on Android 12, which lacks newer methods.

Not used, on purpose: Room, DataStore, Hilt or Koin, Navigation, ViewModel, material3-adaptive, kotlinx-datetime, Ktor, detekt (alpha only for AGP 9), Konsist, Kover, Spotless, Kotest, Turbine, MockWebServer.

### Building on the dev machine

**No emulator runs on the dev machine** (the owner's decision). Every emulator proof runs on the GitHub runner's emulator, in `release.yml`, with its screenshots uploaded as an artifact. Proofs this plan places on a local emulator are **DEFERRED**, not dropped. `tools/dev/emu.sh` stays, not used at present.

Memory on the dev machine is limited. So:

- **Every Gradle run goes through `tools/dev/gradle.sh`** (and an emulator, once allowed again, through `tools/dev/emu.sh`). They share one machine-wide lock: one heavy job at a time, however many agents are writing. Never call `./gradlew` or `emulator` directly, never start a Gradle daemon.
- Set `TI_LOCK_WAIT=3600`. A refusal for lack of RAM is not an error to work around: wait and retry.
- `gradle.properties`: `org.gradle.caching=true`, `org.gradle.parallel=false`, `org.gradle.daemon=false`, `kotlin.compiler.execution.strategy=in-process`, `android.useAndroidX=true`, `android.nonTransitiveRClass=true`. Test tasks: `maxParallelForks = 1`, `maxHeapSize = "1g"`.
- **Implementers run only narrow tasks locally**, and batch them: write the code and its tests first, then run.
  - JVM module: `tools/dev/gradle.sh :game:test --tests 'orrery.game.round.*'`
  - A feature's screen tests and images: `tools/dev/gradle.sh :app:testDebugUnitTest --tests 'orrery.app.ui.round.*'`
  - Format, no lock needed: `tools/dev/ktlint.sh -F` (S0.1 writes it: fetches the pinned CLI once, checks its SHA-256)
- **Never locally:** `check`, `build`, `lint`, `assembleRelease`, a whole-project `test`. Those run on GitHub. (S0.1 alone may run them while proving the toolchain.)
- **At most 4 implementers at a time**, plus reviewers, who do not run Gradle. Agents in `:app` are the heavy ones: at most 2 of the 4 should need `:app` tests in the same stretch (section 9 is laid out for that).
- **Isolation: one git worktree per package**, `git worktree add ../ti-wt/<id> -b wp/<id> origin/main`, removed after merge. The Gradle home and build cache are shared, so an unchanged module is not recompiled in another worktree.

### Integration

1. The implementer commits on `wp/<id>`, runs its narrow tests and ktlint, looks at its own screenshots, and pushes the branch.
2. `ci.yml` runs on the branch (below). The implementer fixes until green.
3. A reviewer who did not write it reads `git diff origin/main...wp/<id>` and the `screens` artifact against the package's acceptance list, sections 4-7, and the rules reference. It reports defects; the implementer fixes them.
4. The **coordinator alone** merges: rebase on `origin/main`, fast-forward `main`, push. A rebase with conflicts goes back to the implementer and through CI again.
5. `release.yml` on `main` is the final gate. A red `main` publishes nothing and is fixed before the next merge.

**From a pushed change to a release the devices can fetch: 15 minutes at most**, both workflows together, when no other release is running (they go one at a time). What is required of a change is `ci.yml` green on its branch (only `*.md` needs none) and the gates in `release.yml`, nothing else. The whole-game playthrough (`play.yml`, about 45 minutes) is **not a gate for a change**: no merge and no release waits for it. It runs beside the work, on a `wp/play*` branch or by hand, after a redesign, a change to navigation or to the texts it taps, and now and then on `main`; what it finds becomes a new change. Whoever adds a step to the way to `main` or to a release says what it costs in minutes, and puts it after publishing or beside the rest unless it must hold a release back.

`main` is linear and never force-pushed (the version code depends on it).

### Workflows

- **`ci.yml`**, on push to `wp/**`, newer pushes cancel older runs. No secrets.
  Three jobs side by side; a push of only `*.md` starts none.
  1. `./gradlew test testDebugUnitTest` with screenshots verified; upload `screens`, `screens-changed` and test reports.
  2. `tools/ci/arch.sh`, ktlint and `./gradlew lintDebug lintVitalRelease`.
  3. `./gradlew assembleRelease` signed with a key generated in the job, so R8 runs on every branch.
- **`release.yml`**, on push to `main`, one at a time, a running release is never cancelled. Default permissions read; only the publish and withdraw jobs have `contents: write`. Only the build job, which signs, runs in the environment `release`.
  A push of only `*.md` releases nothing.
  1. The same checks as `ci.yml` (a reusable workflow), unless `ci.yml` already passed on exactly these files (`tools/ci/tested.sh` compares the git tree) and the dependencies did not change.
  2. Decode the keystore to `$RUNNER_TEMP`, build the signed release APK with `-PversionCode=$(git rev-list --count HEAD)` (checkout with full history).
  3. `apksigner verify`, and compare the certificate SHA-256 with `signing/cert-sha256.txt`.
  4. **Smoke on the runner's emulator** (API 36, KVM): `tools/ci/smoke.sh`. Install the previous release if one exists, start a game, give a point, force-stop, install the new APK over it, start, and find the same score. The script drives `adb` and taps by text from `uiautomator dump`; its screenshots are uploaded as an artifact. The same script can run against `emu.sh` on the dev machine (**DEFERRED**).
     Beside it: the APK on its own plays a game and shows the reference and the share sheet, and the same code built as version 1 updates itself in the app to the release now published, so a broken updater is never released. These emulators start while the APK is built. Whether the screen dims is reported in a job no release waits for.
  5. Publish release `v<versionCode>`, marked latest, with `orrery.apk`, `update.json` and `mapping.txt`. Notes are the commit subjects since the previous release that was not withdrawn.
  6. **After publishing**, on a fresh emulator: the previous release, installed from GitHub, updates itself in the app to the new one. Screenshots are the artifact `smoke-update`. The new release is latest while this runs, because the app asks for `releases/latest`.
  7. **Withdraw** (`tools/ci/withdraw.sh`) if step 5 started and step 6 did not pass, failure, cancellation and timeout included: the new release is marked a prerelease and the one before it latest again (with none before it, there is no latest). A forced cancellation or a lost runner can skip this; then it is done by hand.
     - A withdrawn release is not updated from and does not start a notes range, but its version code stays taken.
     - Devices that already installed it keep it (Android takes no downgrade). The repair is a newer release; if its updater is what broke, the newer APK is installed by hand over it.
     - To check the same release again, for a failure that was not its fault: re-run the **publish** job, which marks it latest and runs the check and the withdrawal after it. "Re-run failed jobs" leaves it withdrawn, so its check fails. Never re-run a build job alone: the smokes would not try the new file, and `publish` refuses it.
- Lint: errors fail, no baseline file.

### Versioning

`versionCode` = commit count on `main`. `versionName` = `0.<versionCode>`. Local and branch builds use version code 1.

`update.json`: `{"versionCode": 57, "versionName": "0.57", "apk": "orrery.apk", "sha256": "...", "size": 1234567, "notes": "..."}`.

### Signing

Done by the **coordinator** before S0.1 needs it, not by an implementer:

- One PKCS12 key, RSA 4096, valid 30 years, alias `orrery`. Secrets set with `gh secret set` from stdin: `SIGNING_KEYSTORE_B64`, `SIGNING_STORE_PASSWORD`, `SIGNING_KEY_ALIAS`, `SIGNING_KEY_PASSWORD`. Nothing of it enters the repo except `signing/cert-sha256.txt`.
- The four secrets are in the GitHub environment `release`, which only `main` may use; the build job of `release.yml` is the one that names it. A run that used it shows a deployment to `release`. Environment secrets take the place of repository secrets of the same name, but a secret missing from the environment falls back to the repository's one without a sign: only once the repository-level secrets are deleted does a green run prove that the environment holds all four.
- The keystore and password are also kept by the owner outside GitHub. Losing the key means every device uninstalls and loses its games.
- The release build reads the four values from the environment; without them it fails, except in `ci.yml`, which passes its throwaway key the same way.

### In-app update (`orrery.app.update`)

1. Check `https://github.com/xDeZex/ti/releases/latest/download/update.json` on app start when the last check is over 24 h old, and on demand from About. Offline is silent on the automatic check; the manual check states the reason for a failure and never says "up to date" after one.
2. Offer only a higher `versionCode`, as a quiet badge on the home screen. **Never inside a game.**
3. Download to `cacheDir/update/` with progress; check size and SHA-256; delete on mismatch. An update that ends while something is open on the screen is installed only after another tap.
4. Install through a `PackageInstaller` session with `USER_ACTION_NOT_REQUIRED`. Permissions: `INTERNET`, `REQUEST_INSTALL_PACKAGES`, `UPDATE_PACKAGES_WITHOUT_USER_ACTION`. Always handle `STATUS_PENDING_USER_ACTION` by starting the intent Android returns, and every failure status with a retry.
5. The decision logic (compare, throttle, states) is plain Kotlin behind `Http` and `Clock`; `platform/Installer` is the thin Android part.

The docs say an app updating itself may be silent from the first update; that is unproven until seen. The first install on each device, and allowing Orrery to install apps, are done by hand by the owner. The coordinator gives them the release link at the end.

## 9. Work breakdown

Models: **opus** where the package designs something others build on or the design is the work; **sonnet** where it is bounded by this plan. Every package's definition of done, on top of its own list:

- its tests exist and pass, `ci.yml` is green on the branch;
- the author has looked at its phone and tablet screenshots (UI packages);
- no file outside its "owns" roots changed, the module rules hold, texts are ours;
- a reviewer has passed it, and it is merged and **in a release**.

### S0: tracer bullet (one agent at a time on Gradle)

**S0.1 Pipeline bullet** (opus). *The thinnest thing that travels the whole road.*
Owns: the whole repo skeleton.
- All seven modules exist and compile, each with one trivial test. The version set is proven and pinned (section 8).
- With the data files already in place, `Catalog.load()` reads `strategy-cards.json` as the pattern for the rest.
- The app shows a home screen with the app name, version and the strategy card names from the catalog, an About screen with the notice, and the update badge and flow.
- `tools/dev/ktlint.sh`, `tools/ci/arch.sh`, `tools/ci/smoke.sh` (its game steps are added in S0.2), `ci.yml`, `release.yml`, `CONTEXT.md`, `README.md`, `LICENSE`, a short `CLAUDE.md` that points here.
- One screenshot test proves Roborazzi on both sizes in CI.

Accepted when: release `vN` was published by `main`; a second commit published `vN+1`; on the runner's emulator in `release.yml`, `vN` was installed from GitHub, found the update, downloaded, verified and installed it, and shows `vN+1` (state whether Android asked; screenshots in the artifact; the same check on a local emulator is **DEFERRED**); the release APK is minified and signed with the committed fingerprint; the catalog names appear in the release build.

**S0.2 Game spine** (opus, the same agent continues). *The thinnest game that travels the whole stack.*
Owns: `game/` log and all family stubs, `store/`, `testkit/`, `app/` session, navigation, `ui/design`, `ui/home`, `ui/now`, `ui/score` minimal, all feature stubs.
- Section 5 in full for the log, fold, families, persistence and session. `SetupEvent.GameCreated`; `RoundEvent.TurnEnded` and `Passed` in plain seat order; `ScoreEvent.VpGranted`/`VpRevoked` with `Manual` source.
- Quick setup: seat count 3-8, names, colours, 10 or 14. Now screen: active seat, End turn, Pass. Score: plus and minus per seat. Undo bar with redo. Compact and expanded layouts with the theme, glyphs and fonts of section 6.
- The script DSL, the seeded generator, the invariant tests, the fakes.
- `smoke.sh` plays: new game, a point, kill, update, same score.

Accepted when: on the runner's emulator (the run on both local emulator profiles is **DEFERRED**) a game is created, turns end, a point is given and undone and redone; the process is killed and the app returns to the same screen and score; the release smoke passed in CI with the update-over-previous step; a reviewer on opus has checked the contract against section 5, because everything else builds on it.

**Beside S0.2** (start when S0.1 is merged; they share only the lock):

| Id | Model | Owns | Delivers | Accepted when |
|---|---|---|---|---|
| K0 Catalog | sonnet | `catalog/` Kotlin | Typed records and loaders for all nine data files, and for D1's files as its last step (D1 is quick and merges first); `Ruleset` of section 5; contract test | Counts per box match `_meta`; `Ruleset` gives the right eight strategy cards for each of the four box combinations and the right picks for 3-8 seats; factions for PoK off exclude PoK factions; Keleres variants exclude their source faction |
| D1 Data | sonnet | new files in `catalog/src/main/resources/catalog/` only; no Gradle | `agendas.json` (name, law or directive, outcome kind, box, removed-with-PoK), `relics.json`, `breakthroughs.json` (faction, synergy colours), `galactic-events.json` (with a flag for those that change limits or the game's end), `map-layouts.json` (standard 6-seat ring positions and home positions) | Each file has `_meta` with sources and confidence, ids in the existing style, our own one-line summaries, no card text; counts stated |
| C1 Combat engine | opus | `combat/` | `odds(attacker, defender, options): Odds` for space and ground: combat values and dice, sustain damage, anti-fighter barrage, space cannon, bombardment, planetary shield, upgrades, faction units' numbers, +N/-N and reroll modifiers, stop after N rounds, swapped sides. Exact computation over fleet states while the state count stays under a stated bound, otherwise seeded simulation; the result says which | Hand-worked cases pass (1 v 1 with known closed form; sustain; barrage killing fighters first round only); win + draw + lose = 1; swapping sides mirrors the result; exact and simulated agree within 1 % on mid-size fleets; 20 v 20 mixed fleets answer in under 1 s in a test |

### Wave 1 (after S0.2 is merged; the contract is frozen)

| Id | Model | Owns | Delivers | Accepted when |
|---|---|---|---|---|
| R1 Round | opus | `game/round`, `event/RoundEvents.kt`, `ui/now` | Strategy panel (picks in speaker order, second round at 3-4, trade goods on unpicked cards, summary of initiative). Action panel (initiative order, Naalu 0, End turn, play a strategy card, **secondaries sheet** with done/skip per seat clockwise from the active seat's left and "Everyone's done", Politics asks for the speaker, Pass with advice when a card is unplayed, last player keeps the turn). Status panel as an eight-step list with "Finish all". Phase machine with the agenda gate | Scripted rounds at 3, 4, 6 and 8 seats need no correction; initiative is right with two cards and with Naalu; all passed leads to Status; Status leads to Agenda only after custodians; tap budgets hold; undo crosses phase borders correctly |
| O1 Objectives and ledger | sonnet | `game/score`, `event/ScoreEvents.kt`, `ui/score` | Reveal from a searchable list (stage I before II as advice); status scoring grid (seat x objective, one tap); secrets by count and "score a secret" by name; add sheet for every `vp-sources.json` entry; Transfer and Lost for movable points; ledger per seat with source and round; `winner` with both tie rules; end-of-game dialog; custodians | A scripted game to 10 ends on the right act with the right winner; simultaneous arrival resolves by initiative, and by speaker order without cards; the deck running out ends the game; a moved Support for the Throne changes two scores in one act and undoes as one; limits give advice with "anyway" |
| U1 Setup | sonnet | `game/setup`, `event/SetupEvents.kt`, `ui/setup` | One-screen setup: count, drag seats into table order, name and colour, faction (searchable, random, "pick from N"), boxes, target, galactic events, random speaker, Keleres variant, "same group as last time"; per-faction setup checklist (starting units, technologies, home planets); seat edits during a game | A 6-seat game is created in under 20 taps with defaults; 7-8 seats advise PoK; a taken colour or faction gives advice; the checklist matches `factions.json` for three sampled factions |
| F1 Reference | sonnet | `ui/reference` | One search box over factions, technologies, units, objectives, strategy cards, planets, agendas, relics; filter by box; detail pages; reachable from Tools | Search answers offline in one frame for "sard", "x-89", "mecatol"; entries outside the game's boxes are marked, not removed; both layouts |

C1 may still be running in wave 1; it then takes one of the four places and one of the others waits.

**Emulator checkpoint E1** (local run **DEFERRED**; the proof runs on the runner's emulator in `release.yml`, screenshots as an artifact) (after wave 1, by a driver agent on sonnet): on the published release, on the phone profile and then the tablet profile, play setup and two full rounds with scoring; screenshots of each panel are looked at; one log is saved as a fixture; defects become fix packages before wave 2 merges.

### Wave 2

| Id | Model | Owns | Delivers | Accepted when |
|---|---|---|---|---|
| A1 Agenda and laws | sonnet | `game/agenda`, `event/AgendaEvents.kt`, `ui/agenda` | Agenda panel: name from the list or free text, type; before-vote step for riders and predictions; voting in order (left of speaker, speaker last, Argent first, Nekro skipped with "anyway"); For/Against or elect a seat or typed name; number pad; abstain; running tally; speaker decides ties and no-vote; second agenda; laws in play listed under Tools and removable; a law that grants a point writes the ledger in the same act | Votes, ties, abstentions and elections resolve in scripts; order is right for a speaker in each seat with and without Argent; a vote is 3 taps |
| T1 Table view | opus | `ui/table`, `game/clock`, `event/ClockEvents.kt`, `ui/design` | Flat and Stand for 3-8 seats built on the queries of R1 and O1; `Rotated` layout whose touch follows the rotation; day theme; clocks per seat and phase; pause with full-screen "Paused"; "count the time away?" after a 10-minute gap; keep awake and dim | Screenshots for 3, 6 and 8 seats in both views and both themes are legible at the stated sizes; a rotated tile's button receives its taps in a screen test; time per seat in a script with pauses is exact; the runner's emulator shows the dim after 2 minutes |
| P1 Player sheets | sonnet | `game/sheet`, `event/SheetEvents.kt`, `ui/players` | Per seat: counters (trade goods, commodities with the faction cap, three command pools), technologies by colour with "can research now" from prerequisites, specialties of tracked planets and faction techs; optional planets (search, add, exhaust) with resource and influence totals; leaders when PoK is on; relics; notes; two seats side by side on expanded | "Can research" is right for scripted cases including a specialty skip and a unit upgrade; any seat's technologies are two taps from Now; nothing here is required to play a round |
| C2 Combat screen | sonnet | `ui/combat` | Steppers per unit and side, upgrades, faction units, modifier toggles, space or ground, swap sides, stop after N; win, draw, lose and expected survivors; the list of effects the engine does not model | The screen's numbers equal the engine's for three cases; compact and expanded layouts; no jank while tapping steppers (the engine runs off the main thread, last request wins) |

**Checkpoint E2** (local run **DEFERRED**, as E1)**:** as E1, a whole game to 10 through an agenda phase, on the tablet profile in Flat view. One look on the real tablet is asked of the owner here but nothing waits for it: rotated text and touch on its GPU are the only thing an emulator cannot show.

### Wave 3

| Id | Model | Owns | Delivers | Accepted when |
|---|---|---|---|---|
| H1 History | sonnet | `ui/timeline`, queries in `game/log` | Timeline of acts by round; "Rewind to here" with a preview of what is undone; corrections (VP, speaker, active seat, passed, counters) as their own acts; end-of-game summary: VP by round chart, points by source, time per seat and phase; share the summary as an image through the share sheet | A finished scripted game replays act by act; rewind then redo restores the same state; the summary's totals equal the ledger |
| X1 Archive | sonnet | `store/` statistics and export, `ui/archive`, `ui/home` | Home list of running and finished games; statistics over all files (wins by player and by faction, average length, points by source); export one game or all to a `.orrery` file and import it, through the system file picker; delete a game with undo | Export then import on a clean fake file system gives equal logs; statistics over three saved logs are exact; a damaged file is reported and the others still load |
| E1 Thunder's Edge | sonnet | `game/frontier`, `event/FrontierEvents.kt`, `ui/frontier` | Expedition board (six costs, claimant, advice on one per turn); breakthrough per seat on first claim; Fracture roll prompt and state; Styx as a movable point; the chosen galactic events shown all game with our one-line gist; events that change limits or the end feed `Ruleset.limits` | Everything is absent when the box is off; a script claims six slices, grants breakthroughs and opens the Fracture on a seeded roll; Civilized Society lifts the public limit advice |
| G1 Galaxy (stretch) | opus | `galaxy/`, `ui/galaxy` | Parse the common ring-by-ring map string; draw it with our own hex tiles (type colour, planet names, values, wormholes, anomalies); list the tiles to pull by box; draft on one device: faction pool with bans, pick-from-N, seat and speaker order, and for 6 seats slices of 3 blue and 2 red balanced by resource and influence sums | A known 6-seat map string draws with Mecatol in the centre and every home in place; an invalid tile id is named, not fatal; a seeded draft is reproducible and its slices lie within the stated balance band |

**Checkpoint E3** (local run **DEFERRED**, as E1)**:** as before, plus an update from the wave-1 release to the newest with a running game kept.

### Wave 4

| Id | Model | Owns | Delivers | Accepted when |
|---|---|---|---|---|
| L1 Links | sonnet | small edits in `ui/agenda`, `ui/score`, `ui/combat`, `ui/setup` and `Nav.kt` (their packages are merged by then) | Votes prefilled from tracked planets; objective progress hints where `check.kind` can be computed from tracked planets and technologies, otherwise "confirm"; combat prefilled with a seat's upgrades; a game started from a draft result | Each link is off when its source is not tracked; hints never block scoring |
| Z1 Hardening | opus | tests, CI, docs | Goldens from CI committed and CI switched to verify; tap-budget, target-size and contrast tests for every screen; R8 mapping checked by the smoke; all saved logs fold; README with screenshots of our own UI; `docs/dev-environment.md` current; a list of what only the real devices can show | A fresh clone builds in CI; the final release installs over the first S0.2 release on the runner's emulator and opens its game |

### Who runs what, when

| Stage | Implementers at once | Local Gradle | Emulator (runner only; local runs DEFERRED) |
|---|---|---|---|
| S0.1 | 1 | free use, serial | update check at the end |
| S0.2 + K0, D1, C1 | 4 (D1 needs none) | S0.2 `:app`; K0 and C1 their module only | S0.2 at the end |
| Wave 1 | 4 | R1, O1, U1 mostly `:game`; one `:app` run each before pushing; F1 `:app` | E1 after the merges |
| Wave 2 | 4 | A1, P1 mostly `:game`; T1 and C2 `:app` | E2 |
| Wave 3 | 4 | H1, E1 mixed; X1 `:store`; G1 `:galaxy` | E3 |
| Wave 4 | 2 | L1 mixed; Z1 mostly CI | final |

A package starts as soon as the packages it reads from are merged, not when the whole wave is. Within a wave, merge order is first green first; the others rebase.

## 10. Risks

| Risk | Handling |
|---|---|
| The toolchain set does not fit together | S0.1's time-boxed proof and the named fallback |
| The dev machine runs out of memory | One lock, narrow local tasks, CI for the heavy checks, four implementers at most |
| The event contract turns out wrong after wave 1 | S0.2 is reviewed on opus before anything builds on it; events are only ever added; saved logs fold forever |
| Parallel packages collide in `:app` | Every package pre-exists as a stub; exhaustive "owns"; the coordinator is the only merger |
| Logging is too much work at the table | Tap budgets are tests; sheets, planets and clocks are optional; corrections catch up in one tap |
| Rules data is wrong, above all Thunder's Edge | Advice never blocks; values are in one place; confidence stays in the data |
| A takedown request | The legal rules of section 1; game facts isolated in `:catalog` |
| Flat view fails on the real tablet's GPU | No blur or blend; T1 keeps Stand complete on its own; the one real-device look at E2 |

## 11. What waits on the owner (nothing blocks)

- The first install on the phone and the tablet, and allowing Orrery to install updates.
- One look at Flat view on the real tablet from across the table.
- Before Google's developer verification reaches sideloaded apps (announced as global in 2027, no date): whether to register the free limited-distribution account. Installs over `adb` are exempt.
