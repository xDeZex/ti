# Orrery UX: structure, hierarchy and flow

This is the binding UX spec: structure, hierarchy and flow. [PLAN.md](PLAN.md) section 6 keeps the identity, type, glyphs, sizes, contrast and the "never" list. The work packages of section 8 are delivered.

**The idea in one paragraph.** A game screen has four fixed places: the **stage bar** on top says where in the evening we are, the **stage** says who or what it is about, the **dock** at the bottom holds what can be done now with the one brass button in it, and the **undo bar and destinations** stay below. Everything else on the screen is a row, a segment or a choice inside a titled group. Nothing tappable lies on the bare background.

No game rule, event or log format changes. Advice still never blocks. Every tap still commits.

---

## 1. Rules

Each rule can be checked in a picture or a test. R-numbers are cited by the work packages.

### Brass

- **R1.** At most one brass-filled button per window. A dialog or sheet counts as its own window, over a scrim.
- **R2.** Brass is the next thing the table has to do, never a way past something still owed. If the app is waiting for a choice (a pick, a new speaker, a vote), there is no brass until the choice is made, and the dock's hint line says what is awaited.
- **R3.** An override is never brass ("Anyway", "Leave early", "Start action phase" with picks to come).
- **R4.** Brass is always in the dock, full width or at the right-hand end, at the same height on the screen. Exceptions: dialogs, sheets, the active tile in Flat, and the Continue card on Home.
- **R5.** Its label is the act, with where it leads when that is a new phase: "All done: Agenda phase".
- **R6.** Places you look things up in have no brass: Score, Players, Tools, Laws, Reference, Combat, Timeline, Archive, Galaxy map. Their dock is absent.
- Brass as an outline marks the active seat, as today. The input cursor and focused field use `onSurface`, not brass.

The brass button on every screen:

| Screen or moment | Brass | Without brass, the hint says |
|---|---|---|
| Home, a running game | Continue | |
| Home, no running game | New game | |
| New game | Start | |
| Draft setup | Start draft | "Ban fewer: six factions are needed." |
| Draft, picking | none | "Eve picks: slice, faction or position" |
| Draft, complete | Start a game with this draft | |
| Strategy, picks to come | none | "Dan picks a strategy card" |
| Strategy, all picked | Start action phase | |
| Turn | End turn | |
| Everyone passed | Status phase | |
| Secondaries, speaker owed | none | "First: who is the new speaker?" |
| Secondaries | Everyone's done | |
| Status, step 1 | Scoring done | |
| Status, step 2 | Reveal objective | |
| Status, no card left to reveal | End the game | "No objective is left to reveal" |
| Status, steps 3-8 | All done: Agenda phase / All done: Round N | |
| Agenda, before a card is found | none | "Find the agenda that was read out" |
| Agenda, exactly one match | Open <name> | |
| Agenda without a card | Open agenda | |
| Agenda, vote again called for | Vote again on <law> | |
| Ballot, incomplete | none, "Cast" disabled in its place | "Choose an outcome" / "Enter the votes" |
| Ballot, complete | Cast | |
| Vote result, clear | Record <outcome> | |
| Vote result, tie | none | "Tie: Anna, the speaker, decides" |
| Agendas done | Start round N | |
| Game over | Game summary | |
| Stand and Flat | as the turn | |
| Paused | Resume | |
| Fracture roll due | Roll | |
| About | Update to X / Install X / Try again, else none | |
| Dialogs | End game, Rewind, Leave it out | |

### Which form an act takes

Decide by what the thing **is**, top to bottom; the first that fits wins.

| It is | Form | Component |
|---|---|---|
| The next act | Brass, in the dock | `PrimaryButton` |
| A real alternative to it, at the same moment (Pass, Abstain, Undo a draft pick) | Tonal button beside it, in the dock | `SecondaryButton` |
| One of several game things to take or play (strategy card, technology, faction, outcome) | Tile or row in a group | `ChoiceTile`, `ListRow` |
| A player to choose | Player choice, always glyph and name | `SeatChips` |
| One of 2-5 settings or views, exactly one on | Segmented control | `Segments` |
| Settings on or off, or more than 5 options | Chips in a group, or a switch row | `ToggleChip`, `SwitchRow` |
| A place to go to, or a thing that opens | Row with chevron | `ListRow` |
| A number | Stepper row | `Stepper` |
| Back or close | Arrow or cross in the top bar or header | `IconAction` |
| Rare or destructive act on one item | The item's own menu ("More: <item>") | `RowMenu` |
| Rare act on the whole screen | Last group on the screen, as a row | `ListRow` |
| A small act that belongs to a heading (Add, Edit, Done) | Text at the heading's right end | `TextAction` |

- **R7.** At most two buttons (brass and tonal) in a dock row, and at most two dock rows. Strategy cards to play are `ChoiceTile`s in the upper row.
- **R8.** Three or more like items are rows or tiles in one group, never buttons.
- **R9.** A row has one tap target for its whole width and at most one trailing control. Two exceptions: Done/Skip segments and steppers.
- **R10.** There are no outlined pills.
- **R11.** A thing that only informs has no tappable ground (R14) and no button shape.
- **R12.** Nothing is removed by a tap on its name. Removal is in the row's menu, or in an explicit Edit mode.
- **R13.** No confirmation where undo covers it. Where it does not (section 6, draft), the act keeps the old state instead of asking.

### Ground, groups and space

- **R14.** Three levels, told apart by tone only: background; group ground (`surfaceContainerLow`), never tappable; tappable item (`surfaceContainer`). Dock and destinations use the group ground.
- **R15.** Every control stands in a `Section`, the dock, or a bar. A `Section` has a title unless it is the only one on the screen.
- **R16.** 8 dp within a group, 24 dp between groups, 8 dp from a title to its group. Side margin 16 dp on compact, 24 dp on expanded. Rows are at least 56 dp high on compact, 64 on expanded.
- **R17.** Selected is `surfaceContainerHighest` with a 2 dp `onSurface` outline and a tick (chips) or an indicator (destinations, segments). Never an inversion. Selected must be quieter than brass.
- **R18.** On expanded, a text column is at most 640 dp wide, and a trailing control sits inside its group, so label and control are never on opposite sides of the screen.

### Headers, icons, players

- **R19.** Every in-game screen shows round and phase. The four destinations show the `StageBar`. A tool shows a `TopBar` with back arrow, title, and "Round 2 · Action" under it.
- **R20.** Outside a game every screen but Home has a `TopBar` with back arrow and title. There is no "Back" button on any screen.
- **R21.** Icons come with a visible label. Only four may stand alone, with a content description: back, close, more, and the plus/minus/backspace keys. Undo, Redo, the destinations, the table controls and the Tools rows get icon plus label.
- **R22.** A player is never named in a control or headline without the glyph. Running text ("In this order: Anna, Ben") may use the name alone.
- **R23.** The next act is on screen without scrolling. Content that continues under the dock shows a line with a small chevron on the dock's upper edge.

### Handover feedback

- **R24.** When the turn, the picker or the voter moves: the name slides and fades to the next, the brass outline moves in the list and the arc in the ring, all in 200 ms. Haptic tick on End turn, Pass, a pick and Cast. No sound.
- **R25.** When the phase changes, the marker in the stage bar moves in the same 200 ms.
- **R26.** While the 200 ms run, the dock takes no taps, so a double tap cannot skip a player. Nothing else is locked.
- **R27.** With the system's animations off everything switches at once. The headline is a polite live region, so TalkBack says who is next.

### How each rule is held

Tests are in `app/src/test`, pictures in `app/src/test/screens`. `ScreenRulesTest` and `ScreenRulesTabletTest` look at every screen in every state it can show; a new `Screen` does not compile there until its states are listed. A rule with pictures alone is for the eye: look at them when they change.

| Rule | Test | Picture |
|---|---|---|
| R1 | `ScreenRulesTest` | |
| R2 | `AgendaScreenTest`: no brass while nothing is found; a tie waits for the speaker, with nothing in the dock. `NowScreenTest`: with the speaker named, everyone's done is the next thing | `secondaries-tablet`, `agenda-elect-phone` |
| R3 | `NowScreenTest`: the action phase can start with picks to come, at the end of the screen | `advice-phone` |
| R4 | `ScreenRulesTest` (brass does not scroll, but on Home) | `now-phone`, `now-tablet`, `table-flat-6-tablet`, `home-tablet` |
| R5 | `StatusPanelTest`: finishing leads to the next round; finishing leads to the agenda once the custodians are gone | |
| R6 | `ScreenRulesTest` | `tools-tablet` |
| R7 | `DesignTest`: two cards to play stand side by side above the button; four cards to play take two lines on a phone; Pass is to the left of a wider End turn | `design-frame-phone` |
| R8 | | `tools-tablet`, `corrections-tablet`, `agenda-elect-phone` |
| R9 | `DesignTest`: the menu of a row does not open the row; a switch row is switched anywhere on it | `design-rows-phone-day` |
| R10 | `tools/ci/arch.sh` | |
| R11 | `NowScreenTest`: an answered row stays as it was, shows its answer and takes no tap. `StatusPanelTest`: a done step says so and cannot be tapped | `design-rows-phone-day` ("This only informs") |
| R12 | `PlayersScreenTest`: a tap on a technology's name removes nothing, its menu does, and that can be undone. `LedgerTest`: a revealed objective is removed only in edit mode | |
| R13 | `DraftScreenTest`: a changed setting and start draft drops the picks, which undo brings back | |
| R14 | | `design-rows-tablet`, `design-rows-phone-day`, `design-choices-phone` |
| R15 | `ScreenRulesTest` | |
| R16 | | `design-rows-phone-day`, `design-rows-tablet` |
| R17 | `DesignTest`: seat chips tell who is chosen, and one that is out cannot be; segments have one answer or none yet, and keep their places | `design-choices-phone`, `design-rows-tablet` |
| R18 | | `tools-tablet`, `corrections-tablet` |
| R19 | `NavTest`: round and phase stand on the four destinations and on every tool. `TableScreenTest`: outside a turn the stage bar still says round and phase, standing and flat | |
| R20 | `ScreenRulesTest` (no button says "Back"). `NavTest`: the back gesture and the back button both return home | `setup-open-seat-phone` |
| R21 | `ScreenRulesTest` | `now-tablet` |
| R22 | | `secondaries-tablet`, `agenda-elect-phone`, `design-choices-phone` |
| R23 | `NowScreenTest`: a phone on its side says whose turn it is and has every button in reach; eight long names can be told apart, and End turn is whole. `NewGameTest`: Start, the Players heading and two seats stand at the top, six rows at most one scroll away. `AgendaScreenTest`: on a phone Cast and Abstain are in reach whoever is elected | `design-frame-phone` (chevron) |
| R24 | `HandoverTest`: End turn and Pass are felt. `DesignTest`: during a handover only the new name is there to be read out | `now-phone` (outline and arc, at rest) |
| R25 | `StageMotionTest`: the marker moves to the next phase within the time of a handover | |
| R26 | `HandoverTest`: a second tap while the turn moves on ends nobody's turn. `TableScreenTest`: a second tap within the handover does not end the next player's turn | |
| R27 | `HandoverWithoutMotionTest`: the next name is there at once, and so is its End turn. `StageMotionTest`: whose turn it is is read out when it changes | |

---

## 2. Theme changes

Same ink, paper and brass. A single raised colour cannot tell a group from what can be tapped, so it becomes levels:

| Role | Night | Day | Used for |
|---|---|---|---|
| `background` | `#0E1116` | `#F4F0E6` | unchanged |
| `surfaceContainerLow` (new) | `#151B24` | `#FBF8F1` | group ground, dock, destinations |
| `surfaceContainer` | `#202834` | `#FFFFFF` | tappable rows, tiles, chips, plus a 1 dp `outlineVariant` line by day |
| `surfaceContainerHigh` | `#2C3644` | `#E6DFCF` | tonal button |
| `surfaceContainerHighest` | `#3A4454` | `#D8D1C0` | selected (unchanged value) |
| `secondaryContainer` / `onSecondaryContainer` | = Highest / `onSurface` | same | removes the inversion from Material chips and switches |

`DesignTest` checks player marks (3:1) and text (4.5:1) on all four grounds in both themes; if a value fails, adjust that value, not the threshold.

Type roles: stage name 56 sp compact, 84 sp expanded; stage title for things that are not a player 34/48 sp; section title `titleLarge`; row title `titleLarge` for players and `titleMedium` for the rest; support `bodyMedium` at full contrast.

---

## 3. Components (`ui/design`)

New files unless noted. All honour `touchTarget()`.

```kotlin
// Buttons.kt (changed): 56 dp on compact, 64 on expanded
@Composable fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    enabled: Boolean = true, style: TextStyle = ...)
@Composable fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    enabled: Boolean = true)                                   // tonal, no outline
@Composable fun TextAction(text: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    icon: ImageVector? = null)
@Composable fun IconAction(icon: ImageVector, description: String, onClick: () -> Unit)

// Icons.kt: our own ImageVectors, 24 dp, 2 dp stroke, no dependency
object OrreryIcons { val Back; Close; More; Chevron; ChevronDown; Tick; Undo; Redo; Now; Score; Players;
    Tools; Table; Combat; Rules; Laws; Timeline; Seats; Expedition; Games; Galaxy; Archive; About;
    Pause; Sun; Moon; Turn; Shift; Search; Add; Share; Delete; Export }

// Section.kt
@Composable fun Section(title: String?, modifier: Modifier = Modifier, note: String? = null,
    action: (@Composable () -> Unit)? = null, content: @Composable ColumnScope.() -> Unit)
// title, 8 dp, then one rounded group; children are divided by 1 dp of background
@Composable fun NoAction()   // as action: the heading lines up with one beside it that has an action
@Composable fun Padded(content: @Composable ColumnScope.() -> Unit)   // a group child that is not a row

// Rows.kt
@Composable fun ListRow(title: String, onClick: (() -> Unit)?, modifier: Modifier = Modifier,
    support: String? = null, leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null, selected: Boolean = false, enabled: Boolean = true)
// onClick == null: informs only, stands on the group ground
@Composable fun SeatRow(seat: Seat, state: SeatState, modifier: Modifier = Modifier,
    support: String? = null, points: Int? = null, onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null)
enum class SeatState { Active, Next, Waiting, Passed, Out }     // Active: brass outline. Next, Passed and
                                                                // Out also say so as the first support word
@Composable fun SwitchRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit, support: String? = null)
@Composable fun RowMenu(item: String, acts: List<MenuAct>)       // description "More: $item"
data class MenuAct(val text: String, val icon: ImageVector? = null, val seat: Seat? = null, val run: () -> Unit)

// Choices.kt
@Composable fun ChoiceTile(title: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    number: Int? = null, support: String? = null, seat: Seat? = null, enabled: Boolean = true,
    selected: Boolean = false, description: String? = null)      // a taken card shows its holder's glyph
@Composable fun SeatChips(seats: List<Seat>, onChoose: (Seat) -> Unit, modifier: Modifier = Modifier,
    chosen: Set<SeatId> = emptySet(), enabled: (Seat) -> Boolean = { true },
    hint: (Seat) -> String? = { null }, description: (Seat) -> String = { it.name })
@Composable fun <T> Segments(options: List<T>, selected: T?, label: (T) -> String, onSelect: (T) -> Unit,
    modifier: Modifier = Modifier, enabled: Boolean = true, description: (T) -> String = label)
@Composable fun ToggleChip(text: String, on: Boolean, onToggle: () -> Unit)

// Stage.kt
@Composable fun StageBar(round: Int, phases: List<String>, current: Int, note: String? = null,
    actions: List<MenuAct> = emptyList())
// "Round 2", then the phases in order, the current one bold with a 3 dp line under it. Not tappable.
// One semantics node: "Round 2, Action phase". Large text or no room: only the current phase is written,
// the others are dots. note: "Paused". actions: labelled icons on expanded, in one More menu on compact;
// a lone action that has an icon is written out too.
@Composable fun TopBar(title: String, onBack: (() -> Unit)?, support: String? = null,
    actions: List<MenuAct> = emptyList())
@Composable fun ActsInBar(acts: List<MenuAct>)     // a screen in the game frame hands its acts to the bar there
@Composable fun StageHead(seat: Seat, support: String?, next: String?)       // glyph, name, moves per R24
@Composable fun StageTitle(title: String, support: String? = null)

// ActionPane.kt
@Composable fun ActionPane(dock: (@Composable DockScope.() -> Unit)?, hint: String? = null,
    busy: Boolean = false, content: @Composable ColumnScope.(expanded: Boolean) -> Unit)
interface DockScope { @Composable fun Tiles(content: @Composable RowScope.() -> Unit)
                      @Composable fun Acts(secondary: (@Composable () -> Unit)?, primary: @Composable () -> Unit) }
// content scrolls with 24 dp between children; draws the R23 edge; busy is R26. In a low window
// (phone on its side) tiles and acts share one row.

// TwoPanes.kt
@Composable fun TwoPanes(side: @Composable () -> Unit, main: @Composable () -> Unit)
// expanded: main 3/5 with the dock under it, side 2/5 on the right, own scroll. Otherwise main alone.

// Handover.kt
@Composable fun <T> rememberHandover(key: T): Handover           // .moving: Boolean, .content(...) {}
```

Changed: `Destinations` (icon over label, indicator pill per R17, 64 dp bar, 104 dp rail), `UndoBar` (icons, 48 dp, same texts), `AdviceSheet` (scrim; "Anyway" tonal, "Cancel" text; turned like what opened it, as `Sheet` is), `Stepper` (row with 8 dp keys, fits a `Section`), `Page`/`ScrollingPane` (24 dp between children, `TopBar` slot), `SeatTile` (stays for Flat and Stand only), `SeatGlyph` and `InitiativeRing` unchanged but for the animated arc.

---

## 4. The flow

```
Home ─ Continue ─────────────────────────────┐
  └ New game ─ Start ─> STRATEGY ─ Start action phase ─> ACTION ─ Status phase ─> STATUS
        └ Draft first ─ Start a game ─┘          ▲                                  │ All done
                                                 └── Start round N ── AGENDA <──────┤
                                                 └──────────── (no custodians yet) ─┘
  any scoring ─ End game ─> Now: "Ben has won" ─ Game summary ─> Share
```

| Screen | What it is | On | Off | What says where you are |
|---|---|---|---|---|
| Home | The games, and what works without one | app start, "All games" | Continue, New game, a row | "Round 2 · Action, Cleo's turn" on the running game |
| New game | One form, seats in table order | Home | Start; back keeps the form | Title; "6 players · 10 points" |
| Now | The act of this moment | first destination, always the place back leads to | the brass button moves the evening on | StageBar and the stage name |
| Score | The standings and why | destination | another destination | StageBar |
| Players | Each player's sheet | destination; a row in the turn order | same; back to the list | StageBar; the glyph and name stay in the sheet's header |
| Tools | Everything looked up or rarely done | destination | a row | StageBar |
| Combat, Reference | Look-ups | Now's bar; Tools | back returns to the screen they came from | TopBar with round and phase |
| Table view | Now for the middle of the table | Now's bar; Tools | "Leave table view", back | StageBar in Stand, round and phase in Flat's middle |

Rules of movement:

- **System back** closes the innermost thing first: menu, sheet, picker, edit mode, detail, then screen. Every sub-view with a cross or arrow has a matching `BackHandler`.
- Tapping the destination you are on returns to its top (closes a ledger or sheet).
- The agenda stop appears in the stage bar once the custodians are taken, or when the phase is Agenda anyway. Before that a round has three stops.
- "End game" leads to Now, where the winner and "Game summary" are, from whichever screen it was tapped on. In table view it leaves table view.
- A game paused in table view shows "Paused" in the stage bar everywhere.

Taps that must hold (`TapBudgetTest`): end turn 1, pass 1, pick 1, everyone's done 1, vote 3, undo 1. New: one seat scores a public and a secret and scoring is closed, 4 from the status screen (was 8); six seats score both and the table reaches the next phase, at most 22 (was about 33); six seats score a public only and scoring is closed, 7 (was 9); combat or rules from Now, 1 on tablet and 2 on phone.

---

## 5. Wireframes

`[ ]` tonal, `[[ ]]` brass, `( )` chip, `>` row that opens, `:` row menu. Phone 411x914, tablet 1280x800. The undo bar (U) and destinations (D) are drawn once.

### Turn, phone

```
Round 2  Strategy  ACTION  Status              ⋮    ⋮ = Table view, Combat odds, Rules
▬ Cleo                                   (ring)     ring 96 dp
The Federation of Sol
Next: Ben

Turn order
┌ ▲ Anna   1 Leadership (used) · 8 Imperial   3 ┐
│ ✚ Dan    Passed · 2 Diplomacy (used)        0 │   whole row dimmed
┃ ▬ Cleo   3 Politics · 7 Technology          2 ┃   brass outline
└ ◯ Ben    Next · 5 Trade · 6 Warfare         5 ┘   row opens the player's sheet
──────────────────────────────────────────────────
[3 Play Politics]        [7 Play Technology]        ChoiceTiles
[ Pass ]  [[            End turn             ]]
U  ↶ Undo: Ben ended turn                  Redo ↷
D  Now      Score      Players      Tools
```

- After a strategy card (`round.playedThisTurn`): the tiles are gone and the hint line says "Politics is resolved. End the turn." (card name from the set of played cards of the active seat; where that is ambiguous, "Strategy card resolved. End the turn.").
- Eight seats: the list scrolls, and the active row is brought into view at each handover.
- Phone on its side: rail, stage bar 48 dp, headline without ring, one dock row.

### Turn, tablet

```
D │ Round 2  Strategy  ACTION  Status  Agenda      Table view   Combat odds   Rules
  │ ▬ Cleo                               │ Turn order
  │ The Federation of Sol                │ ▲ Anna   1 Leadership (used) · 8..   3
  │ Next: Ben                            │ ✚ Dan    Passed · 2 Diplomacy        0
  │           (ring, 280 dp)             │ ┃▬ Cleo  3 Politics · 7 Technology   2┃
  │──────────────────────────────────────│ ◯ Ben    Next · 5 Trade · 6 Warfare  5
  │ [3 Play Politics][7 Play Technology] │
  │ [ Pass ] [[       End turn       ]]  │
  │ U
```

The right pane is the **side pane**: quiet, read-only rows, never the Score screen. What it holds per phase:

| Phase | Side pane |
|---|---|
| Strategy, turn, secondaries, over | the seats in order with cards and points |
| Status | the eight steps, the current one marked |
| Agenda | the voters in order with what they cast, and the laws in play |

### Strategy

```
Round 2  STRATEGY  Action  Status
✚ Dan picks
Speaker: Ben · then Eve, Finn, Anna
┌ 1 Leadership ┐ ┌ 2 Diplomacy ▬ Cleo ┐   taken: sunk, holder with glyph
┌ 3 Politics   ┐ ┌ 4 Construction     ┐
┌ 5 Trade      ┐ ┌ 6 Warfare          ┐
┌ 7 Technology ◯ Ben ┐ ┌ 8 Imperial +1 TG ┐
─────────────────────────────────────────
Dan picks a strategy card                       hint, no button in the dock
```

"Start action phase" with picks to come is a row in a last section "Leave early". After the last pick the stage is "Turn order" with the seat list, "Trade goods" and "0 token: Anna >" as rows, and brass "Start action phase". Tablet: grid in the main pane, seats in the side pane.

### Secondaries

```
Round 2  Strategy  ACTION  Status
▲ Anna plays 3 Politics
Draw 2 action cards. Cost: 1 strategy token.

New speaker                                     only while owed
┌ (◯ Ben)(▬ Cleo)(✚ Dan)(◆ Eve)(⌃ Finn) ┐
Who follows?
┌ ◯ Ben     Done ✓ | Skip  ┐                    Segments; the height never changes
│ ▬ Cleo    Done | Skip ✓  │                    an answered row stays, not tappable, change = undo
└ ✚ Dan     Done | Skip    ┘
──────────────────────────────
First: who is the new speaker?                  owed: hint and tonal [Everyone's done]
[[        Everyone's done        ]]             brass once the speaker is named
```

For Imperial, "Open score" is a row "Score objectives >" in its own section, on phone and tablet.

### Status

One step at a time. The **stage is the first step still to do**; the scoring happens inside it.

```
Step 1, phone                          Step 2                              Steps 3-8
Round 2 Strategy Action STATUS         ... STATUS                          ... STATUS
1 · Score objectives                   2 · Reveal an objective             At the table
In this order: Anna, Ben, Cleo, Dan    The speaker turns up the next card  Tick off, or finish them together

Secret objectives                      Face up                             ┌ 3 Draw action cards           ┐
┌ Who scores a secret?     ┐           ┌ Corner the Market · 1 VP ┐        │ 4 Take command tokens off ..  │
│ (▲ Anna ✓)(◯ Ben)(▬ ..)  │           │ ...                      │        │ 5 Gain command tokens ..      │
Public objectives                                                          │ 6 Ready exhausted cards       │
┌ Corner the Market · 1 VP ┐                                               │ 7 Repair damaged units        │
│ Hold 4 planets that ...  │                                               └ 8 Return strategy cards       ┘
│ (▲ Anna 3/4)(◯ Ben ✓)... │           Then                                Leave differently
Then                                   ┌ 3-8 At the table: 6 steps ┐       ┌ Round 3 without agendas     > ┐
┌ 2 Reveal a public obj.   ┐
│ 3-8 At the table: 6 steps┘
Leave early
┌ Agenda phase >  Round 3 > ┐
──────────────────────────────────────────────────────────────────────────────────────────
Next: reveal an objective              Next: six steps at the table        [[ All done: Agenda phase ]]
[[     Scoring done     ]]             [[   Reveal objective   ]]
```

- Chips are in initiative order here, in seat order on Score.
- The secrets stand first here, last on Score: the public cards grow by one every round and would push them out of sight.
- A tap on a public chip scores or takes back, as today.
- A tap on a **secret** chip opens the secret sheet for that seat: title with glyph, "Scored: ..." rows with "Take back" in their menu, then the search and the secrets as rows. Picking one scores it and closes the sheet. The chip shows ✓ when the seat's ledger has a secret from this round.
- "Scoring done" is `finishStep(ScoreObjectives)`. "Reveal objective" opens the search; the pick is **one command** made of `reveal(card)` and `finishStep(RevealObjective)`, so one undo takes back both. "All done" is `finishStatus()`.
- A step already ticked out of order is skipped by the stage. Steps 3-8 are rows with a tick; tapping one is `finishStep`.
- "Leave early" and "Leave differently" are the existing `finishStatus(other)` and `finishStatus()`; the untaken one is always reachable.
- If scoring brings a contender, the end-of-game dialog comes up as today.
- Tablet: the stage in the main pane, the eight steps in the side pane, no "Then" group.

### Agenda

```
Opening                                Ballot                                 Result
... AGENDA                             ... AGENDA                             ... AGENDA
First agenda                           Minister of War   For 14 · Against 9   Minister of War
[search: Card or name]                 ✚ Dan votes                            For wins, 14 to 9
┌ Minister of Commerce > ┐             Elect: "Vote for whom?"                ┌ ◯ Ben    14 For     : ┐
│ Minister of War      > │             ( For ) ( Against )                    │ ▬ Cleo   9 Against  : │
└ Agenda not listed    > ┘             7   [number pad]                       │ ✚ Dan    abstains   : │
Decided this round                     Votes so far                           └ Another outcome       > ┘
┌ ...                    ┐             ┌ ◯ Ben 14 For : ┐
Leave early                            Then: ◆ Eve, ⌃ Finn, ▲ Anna (speaker)
┌ Start round 3        > ┐
──────────────────────────────────────────────────────────────────────────────
Find the agenda that was read out      [ Abstain ] [[ Cast ]]                 [[ Record For ]]
```

- Heading: "First agenda", "Second agenda"; with two done and no second vote owed, "Agendas done", the two outcomes as cards, brass "Start round N", and a row "Another agenda >".
- The outcome just recorded stands as the first card, above the next search, with its result in `titleLarge`. No extra tap.
- "Agenda not listed" opens the form (Law | Directive, then For/Against | A player | A planet or name, as `Segments`) with brass "Open agenda".
- "Rider or prediction" is a row on the opened agenda until the first vote. The rider form, the barred seat's "votes anyway" and the correction of a vote are sheets with a cross; back closes them.
- Abstain keeps its place to the left; today it is on the right on the phone.
- Ballot, choice and pad stay as they are, with R17 for the chosen one. Tablet: votes and the queue move to the side pane.

### Score

```
Round 2  Strategy  ACTION  Status
Standings                              to 10 points
┌ ◯ Ben                       5 > ┐    opens the ledger
│ ▲ Anna                      3 > │
└ ▬ Cleo                      0 > ┘
Public objectives                Edit    Edit: cards get "Remove"
┌ Corner the Market · 1 VP  ... chips ┐
└ + Reveal an objective              > ┘
Secret objectives
┌ (▲ Anna)(◯ Ben)... ┐
Game                                     only with a contender who chose to play on, a spent deck, or a winner
┌ End the game: Ben wins > / Reopen game > ┐

Ledger:  ← ◯ Ben  5 points
Points from     ┌ Corner the Market · round 1   +1 : ┐     menu: Lose point, Move to Anna, ...
Secrets         ┌ Held or scored  − 1 +  │ Score a secret > ┐
Add points      ┌ Custodians +1 > │ ... ┐
Adjust by hand  ┌ Points without a source  − 5 + ┐
```

"Adjust by hand" leaves the Score screen and is the last group of the ledger. Tablet: standings with the ledger under the chosen seat on the left (2/5), objectives on the right (3/5).

### Players and sheet

```
Players phone: SeatRows "0 TG · 4 technologies" >
Sheet:  ← ◯ Ben  · The Emirates of Hacan            fixed while the sheet scrolls
Trade goods and tokens   ┌ steppers ┐
Technologies       Add   ┌ Antimass Deflectors  blue  : ┐   menu: Remove
Planets            Add   ┌ Mecatol Rex 1/6   Exhaust  : ┐   the row is the act
Leaders | Relics Add | Note
```

"Add" opens a sheet with search and rows; it stays open for more and closes with its cross. Tablet: list left (2/5, trade goods, commodities, technologies and planet totals per row, so a trade can be judged from it), one sheet right in two columns. This replaces two sheets side by side.

### Tools

```
Table view         ┌ Put the turn in the middle of the table > ┐
Look up            ┌ Combat odds > │ Reference > │ Laws · 2 in play > ┐
This game          ┌ Expedition · 2 of 6 > │ Timeline > │ Seats and options > ┐
                   ┌ All games > ┐
```

Row titles stay exactly "Table view", "Combat odds", "Reference", "Laws", "Expedition", "Timeline", "Seats", "All games"; the rest is support text. Tablet: the same column, 640 dp.

### Home

```
Orrery                                  About
┌─────────────────────────────────────┐
│ Round 2 · Action                    │   the last played running game
│ ▬ Cleo's turn                       │
│ ◯ Ben 5   ▲ Anna 3   ▬ Cleo 0 ...   │
│ [[            Continue           ]] │
└─────────────────────────────────────┘
[            New game               ]      tonal here, brass when no game runs
Other games     ┌ Round 1 > │ Ben won, round 6 > │ Unreadable game ┐   All in the archive >
Without a game  ┌ Galaxy and draft > │ Combat odds > │ Reference > ┐
Version 0.57 · Update available: 0.58 >
```

After a crash the message stands above and Continue is brass. Tablet: Continue, New game and "Without a game" left; other games right. The brass button lies in the card here; that is an exception to R4.

### New game

```
← New game                              Start over (menu, with undo)
Same players as last time    ┌ Anna, Ben, Cleo, Dan, Eve, Finn > ┐
Game        ┌ Players  3|4|5|6|7|8 │ Points 10|14 │ Prophecy of Kings ⃝ │ Thunder's Edge ⃝ │ Galactic events > ┐
Players     Clockwise around the table                      Draw lots
            ┌ ▲ Player 1   Speaker · no faction   > ┐       six rows visible as a list
            │ ◯ Player 2   no faction             > │       a row opens in place: name, colour, faction,
            └ ...                                   ┘       speaker, up/down, checklist
Rather draft? ┌ Draft map, factions and seats > ┐      opens on Draft; back returns here
──────────────────────────────
[[ Start ]]                     advice texts above it, as today
```

"Draw lots" is a menu: Random speaker, Random factions, Pick from 2, Pick from 3. "Next" on the keyboard goes to the next seat's name. One seat is open at a time; back closes it. Tablet: Game and Same players left, Players right. In-game Seats uses the same rows, with "Eliminated" as a switch row in the open seat.

### Draft, galaxy

```
← Galaxy and draft
Segments: Map | Draft
Draft setup: Boxes, Players, Offered, Banned factions >, Seed; dock [[ Start draft ]]
Picking: stage "✚ Player 1 picks", "Pick 5 of 18"; Segments Slice | Faction | Position; rows or slice cards
         dock: hint + [Undo]; last section "Change setup >"
Complete: map; seats as rows; dock [ Undo ] [[ Start a game with this draft ]]; "Copy map string" as a row
          a player keeps the draft's glyph and colour in the game
Map: string field with Paste as its action; Pull list > ; the map
```

### Combat

```
← Combat odds   Round 2 · Action        Clear | Swap sides (labelled on tablet, menu on phone)
Segments Space | Ground
Result card, always in view, unchanged
Attacker / Defender: ┌ seat chips, Faction > ┐      sides first
Units: the grid, unchanged
Modifiers: Attacker ┌ ... ┐ Defender ┌ ... ┐
```

"Clear" sets `Matchup(field = matchup.field)` and becomes "Undo clear" until the next change.

### Table view

- **Stand:** as it is. The control line becomes a `StageBar` with "Leave table view", "Pause", "Flat", "Day" as labelled icons; the phase time stands as text beside the round. Button texts "End turn" and "Pass" as on Now; "Next: Dan" moves under the name.
- **Flat:** the active tile holds everything that player can do: play tiles, Pass, End turn. The middle keeps name, round and phase, the controls and undo, and nothing of the player's.

### Laws, Expedition, Timeline, Archive, Reference, About

- **Laws:** one card per law; "Remove" in its menu.
- **Expedition:** slice rows (glyph and name of the holder, or "Free"); a tap opens the seat choice in place, back closes it. The roll stands in the dock.
- **Timeline:** `Segments` Acts | Correct | Summary. Acts are rows under rounds; a tap opens the row in place with "Rewind to here" and how many acts that takes back. Correct is a list of five rows (Points, Speaker, Turn and passing, Strategy cards, Counters); each opens its own form, which a cross or back closes; the only arrow is the top bar's. Summary: the winner first, "Share as image" as the top bar action.
- **Archive:** rows open the game; menu: Export, Delete. Import and Export all are a group "Files". The undo of a delete stays pinned, in the look of the undo bar.
- **Reference:** as it is, with TopBar and R17.
- **About:** as it is, with TopBar.

---

## 6. Bugs fixed on the way

| Bug | Fix | Package |
|---|---|---|
| "Change setup" wipes all draft picks | It only shows the setup again; picks and `started` stay stored. "Back to the draft" returns. Picks are dropped when "Start draft" is tapped after a setting changed; the previous draft is then offered as "Undo new draft" until the first pick | D |
| Back with a tile open on the finished draft leaves the draft | `BackHandler` closes the tile | D |
| "Agenda 3" after the second | "Agendas done" (section 5) | A |
| Fleets cannot be cleared | "Clear" with undo | C |
| Units asked before sides | Order changed | C |
| Eight long names on tablet are cut to look alike | The side pane gives a name the full row; two lines before an ellipsis | T |
| "Keep playing" leaves no way to end the game | Row "End the game: <name> wins" on Score while a contender was declined | S1 |
| "No card left to reveal" reads as a statement but ends the game | "End the game" with the reason as hint | T, S1 |
| After "End game" the user is stranded on Score | Goes to Now | S1 |
| "Same group as last time" replaces the form without undo | The replaced form is kept, as for a draft | N |
| System back in an add or reveal panel leaves the screen | Sheets with `BackHandler` | T, S1, P |
| The archive says "No saved games." while loading | Says nothing until loaded | H |

---

## 7. What must survive

Checked in review: one tap for a turn with Pass to the left of a wider End turn; Stand's hierarchy; Flat's facing tiles; the strategy grid; whole-row status steps with ticks; one tap per seat under an objective, with progress hints; the undo bar's texts; colour with glyph and name; the ring; the combat result in view; the pause screen, end dialogs and share page; type, palette and target sizes.

---

## 8. Work packages

### Common rules

- Order: **T alone, merged and released. Then A, S1, V, H, N, D, C, P, L in parallel. Then S.**
- `ui/design`, `GameFrame.kt`, `Navigator.kt` and `AdviceGate.kt` belong to T. A later package that needs a change there asks the coordinator for a small commit on `main` first.
- `Nav.kt`: a package edits only the call of its own screen.
- `PlayTest`, `TapBudgetTest`, `NavTest`, `TypingTest`, `tools/ci/smoke.sh`, `tools/ci/play.py`, `docs/on-real-devices.md`: a package edits only the lines that tap its own screens. Texts used there are kept wherever this spec does not name a new one, and stay a text node of their own (`smoke.sh` matches whole texts: "Next: Player 3" on Now, "Version 0.N" on Home).
- Every package: its goldens accepted by the documented route, looked at by the author on phone and tablet, night and day; `shoot()` audits (targets, contrast) pass; the items of section 7 on its screens still there.
- Shared checks from T, applied to every screen a package owns: `assertOneBrass()` (at most one enabled brass node per window, tagged by `PrimaryButton`) and `assertGrouped()` (every clickable node has a `Section`, dock or bar as ancestor, by semantics tag).

### T. Tracer bullet: components, frame, turn, status

**Outcome:** the evening's main loop works in the new structure on phone and tablet. Not yet redesigned screens look consistent, because frame, theme and destinations are shared, and they still work.

**Owns:** `ui/design/*`; `GameFrame.kt`, `Nav.kt`, `Navigator.kt`, `AdviceGate.kt`; `ui/now/*`; `ui/tools/*`; in `ui/score`: `PublicObjectives.kt` (becomes `ObjectiveBoard.kt`), `CardSearch.kt`, new `SecretSheet.kt`, and the lines of `ScoreScreen.kt` that call the board; `Shell.kt` and `Audit.kt` in `app/src/test/kotlin/orrery/app`, the tests and goldens of these; `docs/UX.md` (this file) and the lines of PLAN section 6 it replaces.

**Builds:** sections 2 and 3; StageBar and TopBar for every in-game screen (tools get title and back arrow); turn, everyone passed and game over per section 5; the status phase whole; `NowScreen(state, onAct, agenda, scoring, onScore, onPlayer, onSummary)` where `scoring` is the slot `Nav.kt` fills with `ObjectiveBoard(state, onAct, order)`; side pane instead of Score on the tablet for every phase; Strategy, Secondaries and Agenda keep their present body inside `ActionPane` and `TwoPanes`, with their brass corrected to R2 (Everyone's done, Start action phase); Tools as grouped rows; handover motion; AdviceSheet per R3.

**Accept:**
1. `TapBudgetTest`: end turn 1, pass 1; the four status budgets of section 4 (from the status screen); undo 1 on every screen; Combat and Rules from Now.
2. In `status-phone` with nothing scored, brass reads "Scoring done", and objective and secret chips are on screen; there is no "Open score".
3. Scoring a public and a secret for Anna from the status screen sends the same events as from Score. Undo after revealing takes back card and step together.
4. `now-tablet`, `strategy-tablet`, `secondaries-tablet`, `status-tablet`, `agenda-tablet`: no "Adjust by hand", no stepper and no "Reveal objective" from Score beside the phase; points of every seat shown in the first three.
5. `now-phone` shows every seat's points, the brass outline on the active row, and the glyph beside the name.
6. `now-crowded-tablet`: eight different long names can be told apart, and End turn is whole.
7. Every in-game golden shows round and phase; a test finds "Round 2, Action phase" on the four destinations.
8. Two clicks on End turn with the clock stopped inside the 200 ms send one `TurnEnded`; after it, the next click sends another.
9. With animator scale 0 the name changes in the next frame.
10. `design-phone` and `design-tablet`, night and day, show every component of section 3 in every state.
11. `now-sideways-phone`: End turn and Pass whole, at least two seats visible.
12. `smoke.sh` passes on the release build.

### A. Strategy, secondaries, agenda

**Owns:** `ui/now/{StrategyPanel,SecondariesPanel}.kt`, `ui/agenda/AgendaPanel.kt` (split it into opening, ballot, result, rider), the agenda part of `ui/now/NowScreen.kt`; their tests and goldens. Not `LawsScreen.kt`.
**Accept:** picker and holders with glyph; no brass while picks, speaker or outcome are owed, and the hint names what is awaited; rows in `secondaries-phone` have the same bounds before and after an answer; "Vote for whom?" above an election; heading "Agendas done" after the second; the outcome just recorded is on screen in `agenda-open-phone`; back closes rider form and vote correction and stays on Now; vote budget 3, pick 1, everyone's done 1.

### S1. Score

**Owns:** `ui/score/*` (from T on), its call in `Nav.kt`, and the `EndGamePrompt` call.
**Accept:** "Standings", "Public objectives", "Secret objectives" on `score-phone`; no stepper on the board; "Adjust by hand" at the end of the ledger, and `Player 2 plus 1` still found there (update `smoke.sh` and `play.py` to open the ledger first); Lose and Move in a row menu; after "Keep playing" the row "End the game: <name> wins" works; End game from Score, Players and Table lands on Now with "Game summary" whole; tablet shows standings and objectives side by side.

### V. Table view

**Owns:** `ui/table/*`.
**Accept:** "End turn" and "Pass" in Stand and Flat with the budgets unchanged; no "Next: Dan" button; "Play Politics" inside the active tile in `table-flat-6-tablet`, and all of that tile's buttons whole with 8 seats on tablet and phone; every control has icon and label; the phase time is not in a row of buttons; the round's phase is shown during secondaries, status and agenda in table view.

### H. Home, archive, about

**Owns:** `ui/home`, `ui/archive`, `ui/about`, `ArchiveRoute.kt`, their calls in `Nav.kt`.
**Accept:** with a running game the only brass is "Continue" and it opens the last played one in one tap; without one it is "New game"; same in `home-after-crash-phone`; Continue and New game whole without scrolling on phone; `home-tablet` uses both panes; Export and Delete in menus, delete still undoable after a restart; the update texts CI matches are unchanged; `smoke.sh` finds the running game by its new texts.

### N. New game and seats

**Owns:** `ui/setup/*`, `DraftedTable.kt`, its call in `Nav.kt` (new `onDraftFirst`).
**Accept:** `setup-phone`: Start whole, the "Players" heading and at least two seats visible at the top position, six rows at most one scroll away; new game with defaults stays at 3 taps to the first pick, the same group at 4; every control of a seat lies inside that seat's group (`assertGrouped` and picture); applying the last group can be undone; keyboard "Next" walks the names; back closes an open seat first; Seats in the game has the same rows.

### D. Galaxy and draft

**Owns:** `ui/galaxy/*`.
**Accept:** Start draft and Start a game with this draft whole without scrolling on both sizes; a test makes 5 picks, taps Change setup, returns, and finds 5 picks, also after recreating the screen; factions are rows; whose pick it is stands on top with the pick number; back closes an open tile on the finished draft.

### C. Combat and reference

**Owns:** `ui/combat/*`, `ui/reference/*`.
**Accept:** sides stand above units in `combat-phone-whole`; the result is in view at every scroll position; Clear empties both fleets, keeps the battlefield, and its undo restores them; opening combat from Now and going back lands on Now; reference has TopBar and unchanged search.

### P. Players

**Owns:** `ui/players/*`, its call in `Nav.kt`.
**Accept:** glyph and name in sight at the end of a scrolled sheet (`players-phone-end`); a tap on a technology's name removes nothing; removing is menu, Remove, and undoable; back closes an add sheet, then the sheet; on tablet the list and one sheet; any seat's technologies in 2 taps from Now on both sizes (change the tablet budget of 1 for two seats to 2 for all).

### L. Laws, expedition, timeline

**Owns:** `ui/agenda/LawsScreen.kt`, `ui/frontier/*`, `ui/timeline/*`.
**Accept:** `timeline-phone` shows no "Rewind to here" until a row is opened, and at least twice as many acts as before; the rewind dialog says how many acts; it calls `wakesOnTouch()`; Correct opens as five rows and each form closes with back; the winner is the first text of the summary; claiming a slice from Now takes no more taps than before (5).

### S. Sweep (after all)

**Owns:** everything, briefly.
**Does:** deletes `QuietButton`, `PinnedPane`, `Placeholder`, and other unused design code; runs `assertOneBrass` and `assertGrouped` over all `Shell` screens in one test; renews the README pictures, `docs/PLAN.md` section 6 and `docs/on-real-devices.md`; looks at all goldens in one sitting against section 1 and fixes what differs.
**Accept:** no call to `OutlinedButton` in `ui/` outside `ui/design/Key.kt`; `play.py` passes on phone and tablet; every rule R1-R27 has a test or a named golden, listed in `docs/UX.md`.

---

## 9. For the owner's eye after T

Only a device can answer these; none blocks the packages: whether the 200 ms handover is noticed across the table, whether the tablet's name at 84 sp reads from the far seat, and whether the group grounds stay apart under a lamp in the day theme.
