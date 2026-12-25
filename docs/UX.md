# Orrery UX: structure, hierarchy and flow

The binding UX spec. What a screen looks like is in its goldens (`app/src/test/screens`), the colours and type in `Theme.kt`, the components in `ui/design`; none of that is repeated here.

**The idea in one paragraph.** A game screen has four fixed places: the **stage bar** on top says where in the evening we are, the **stage** says who or what it is about, the **dock** at the bottom holds what can be done now with the one brass button in it, and the **undo bar and destinations** stay below. Everything else on the screen is a row, a segment or a choice inside a titled group. Nothing tappable lies on the bare background.

## Rules

Each rule can be checked in a picture or a test. The code and the tests cite the R-numbers.

### Brass

- **R1.** At most one brass-filled button per window. A dialog or sheet counts as its own window, over a scrim.
- **R2.** Brass is the next thing the table has to do, never a way past something still owed. If the app is waiting for a choice (a pick, a new speaker, a vote), there is no brass until the choice is made, and the dock's hint line says what is awaited.
- **R3.** An override is never brass ("Anyway", "Skip ahead", "Start action phase" with picks to come).
- **R4.** Brass is always in the dock, full width or at the right-hand end, at the same height on the screen. Exceptions: dialogs, sheets, the active tile in Flat, and the Continue card on Home.
- **R5.** Its label is the act, with where it leads when that is a new phase: "All done: Agenda phase".
- **R6.** Places you look things up in have no brass: Score, Players, Tools, Laws, Reference, Combat, Timeline, Timer, Archive, Galaxy map. Their dock is absent.
- Brass as an outline marks the active seat, as today. The active player's name in table view is brass at night; by day it has the colour of the text, which reads better on paper from across the table. The input cursor and focused field use `onSurface`, not brass.

The brass button on every screen:

| Screen or moment | Brass | Without brass, the hint says |
|---|---|---|
| Home, a running game | Continue | |
| Home, no running game | New game | |
| New game | Start | |
| Draft setup | Start draft | "Ban fewer: six factions are needed." |
| Draft, picking | none | "Eve picks: slice, faction or position" |
| Draft, complete | Start a game with this draft | |
| Strategy, picks to come | none | "Dan picks a strategy card"; under Checks and Balances "Dan picks for another" |
| Strategy, all picked | Start action phase | |
| Turn | End turn | |
| Turn, vote or played card of somebody who plays on another device | none; the same act is tonal and says whose: "End Ben's turn", "Pass for Ben", "Cast Ben's vote" | |
| Everyone passed | Status phase | |
| Secondaries, speaker owed | none | "First: who is the new speaker?" |
| Secondaries | Everyone's done | |
| Status, step 1 | Scoring done | |
| Status, step 2 | Reveal objective | |
| Status, no card left to reveal | End the game | "No objective is left to reveal: <name> wins" |
| Status, steps 3-8 | All done: Agenda phase / All done: Round N | |
| Agenda, before a card is found | none | "Find the agenda that was read out" |
| Agenda, exactly one match | Open <name> | |
| Agenda without a card | Open agenda | |
| Vote on a hidden card, all votes in | none | "Which card was it?" |
| Agenda, vote again called for | Vote again on <law> | |
| Ballot, incomplete | none, "Cast" disabled in its place | "Choose an outcome" / "Enter the votes" |
| Ballot, complete | Cast | |
| Battle, a side to roll | <Side> rolls N dice, before round 1 N barrage dice; in Fast, Fight round N, before it Roll the barrage where there is one | "Hold the button to shake the dice" |
| Battle, space cannon to fire | <Side> rolls N cannon dice, in Fast too; "Hold fire" beside it is tonal | "Hold the button to shake the dice", none in Fast |
| Battle, a planet to bombard | <Side> rolls N dice, in Fast too; "No bombardment" beside it is tonal | "Hold the button to shake the dice", none in Fast |
| Battle, an ambush to make | <Side> rolls N ambush dice, in Fast too; "No ambush" beside it is tonal | "Hold the button to shake the dice", none in Fast |
| Battle, dice tumbling | none | "Anna rolls" |
| Battle, hits to take | Take N hits, disabled until each is placed | "Attacker: 2 hits to take", in a game "Anna (attacker): 2 hits to take" |
| Battle, hits to take against a rule | none, "Take N hits anyway" is tonal | why the rule speaks against it |
| Battle, ships to choose | Damage or Repair N ships, disabled until all are chosen | "Attacker: 2 ships of the defender to damage", then "1 more ship" |
| Battle, a ship to lose to Assault Cannon | Lose 1 ship, disabled until it is chosen | "Defender: 1 ship to lose to Assault Cannon" |
| Battle, over | Done; "Invade a planet" (on a planet of an invasion, "Next planet") above it and "Fight again" beside it are tonal | |
| Battle, a roll, hits or ships of somebody else's player, on a device with players of its own | none, the same words are tonal | as above |
| Battle, cut off from the device that shares the game | none, and nothing to tap | whom it waits for |
| Battle, "Play a card" sheet | Roll N of the attacker's (or defender's) dice again, once dice are chosen; none otherwise, each row plays at once, and what is done to chosen ships is tonal | |
| Battle, "Which card was it?" sheet | Done | |
| Vote result, clear | Record <outcome> | |
| Vote result, tie | none | "Tie: Anna, the speaker, decides" |
| Agendas done | Start round N | |
| Game over | Game summary | |
| Several devices, not shared | Share this game | |
| Several devices, shared or joined | none | |
| Join a game | Join, disabled in its place until both fields are filled and while joining | "Type the address and the code" / "Joining…" |
| Stand and Flat | as the turn | |
| Paused | Resume | |
| Fracture roll due | Roll | |
| About | Update to X / Install X / Try again, else none. Install always installs; what it does to a shared game stands above it | |
| Dialogs | End game, Rewind, Leave it out, Join the game, Host from here, New code, Leave, Delete (the shared game), Open the other game, Done (who plays here), The one here (which game goes on) | |

### The turn timer

A game with a timer has one clock that runs, and it is there to be looked at: nothing in it asks for a tap, and playing on is all it needs.

- While a clock runs or is paused, a **strip** stands under the bar of every screen with the game's frame, tools included: the digits, whose they are, and the bank. It is large on Now and one line elsewhere, and one line in the status phase, whose lists need the height. A phone on its side has no height for it, so there it stands in that bar, and goes with it while the keyboard is up.
- Where nothing is decided (the turn order before the action phase, an objective to reveal, the search for an agenda) there is no strip and no empty bar in its place. It comes and goes only with an act that changes the whole panel, and the dock stays where it is. A game that is over or only read has none.
- In table view the countdown is the largest thing after the name (at least 96 sp on expanded), turned to the active player in Flat, and a seat's tile shows its bank. Without a timer a tile says nothing of time, since nobody asked for it. Outside the turns the strip stands above the panel.
- Three states, told apart by word and shape: the allowance ("Bank 10:00" is still to come), "From the bank", and "+0:40" with "Over time". The line under the digits has a long piece for the allowance and a short one for the bank, which empty in that order.
- What the table does together has no name and no bank: "This card" (a strategy card with its answers), "Everyone" (status), "Before the vote".
- Pause is an offer beside the digits, never brass. While the clock stands the digits step back and the act is "Resume"; the word "Paused" is the stage bar's.
- **A battle stops the clock by itself**, without a question: while one of the game is begun and not ended, on whichever device. The strip says "Battle pause" where it says what is in the bank, so that nobody takes it for a meal; table view says it under "Paused". The clock runs on when the battle is over or put away. Leaving the battle screen changes nothing, since players look things up in the middle of one. A forgotten battle holds nobody up: playing on ends this pause as any other, and Resume does. A pause somebody made before the battle stays. One Undo after a battle takes back what was done before it.
- A limit that passed while the game was out of sight is called once on return, the last of them if there were several. A warning that passed is not.
- The digits keep the room of "10:00", so nothing moves when one goes. They are no live region; TalkBack says "Anna: over 4 minutes left, then 10 minutes in the bank" when asked.
- A strip that opens the timer's own screen has the ground of a tappable thing (R14) and a chevron, and Pause is its one trailing control (R9).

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
| A small act that can come at any moment (Play a card) | Text at the end of the hint's line, in the same place in every moment | `ActionPane(aside)` |

- **R7.** At most two buttons (brass and tonal) in a dock row, and at most two dock rows. Strategy cards to play are `ChoiceTile`s in the upper row.
- **R8.** Three or more like items are rows or tiles in one group, never buttons.
- **R9.** A row has one tap target for its whole width and at most one trailing control. Two exceptions: Done/Skip segments and steppers.
- **R10.** There are no outlined pills.
- **R11.** A thing that only informs has no tappable ground (R14) and no button shape.
- **R12.** Nothing is removed by a tap on its name. Removal is in the row's menu, or in an explicit Edit mode.
- **R13.** No confirmation where undo covers it. Setup and the draft lie outside a game's log, so there an act that replaces what was entered keeps the old state and offers it back ("Undo new draft", "Undo start over").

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

- **R24.** When the turn, the picker or the voter moves: the name slides and fades to the next, the brass outline moves in the list and the arc in the ring, all in 200 ms. Haptic tick on End turn, Pass, a pick and Cast, and on a shared device when the game comes to wait for one of its own players. No sound.
- **R25.** When the phase changes, the marker in the stage bar moves in the same 200 ms.
- **R26.** For half a second after the dock has come to hold another act it takes no taps, so a double tap, a slow one too, cannot skip a player. This is longer than the motion, and the same with the system's animations off. On Battle it stays at 200 ms, since "Show all" stands there for a second tap. After a change that came from another device it is a whole second, and the undo bar waits as well: two people who end one turn, each on their own device, end one turn. Nothing else is locked, and quick taps on Undo all count.
- **R27.** With the system's animations off everything switches at once, except the dice of a battle ("Battle, the suspense" below). The headline is a polite live region, so TalkBack says who is next ("Cleo's turn"). A seat's tile is one stop for it, with standing, points and time; "selected" is said of picks only, never of whose turn it is.

### How each rule is held

The timer is held by `TimerStripTest`, `TableTimerTest`, the timed half of `TapBudgetTest` and the `timer-*` pictures.

Tests are in `app/src/test`, pictures in `app/src/test/screens`. `ScreenRulesTest` and `ScreenRulesTabletTest` look at every screen in every state it can show; a new `Screen` does not compile there until its states are listed. A rule with pictures alone is for the eye: look at them when they change. The `Crowded…Test` classes hold every screen that names players to small phones, sideways windows, the largest text and eight long names: no word broken, no name cut, every target whole (`assertReads`). Their pictures are in `app/build/outputs/crowded` and are compared with nothing.

| Rule | Test | Picture |
|---|---|---|
| R1 | `ScreenRulesTest` | |
| R2 | `AgendaScreenTest`: no brass while nothing is found; a tie waits for the speaker, with nothing in the dock. `FightScreenTest`: while the dice tumble there is no brass; nothing is chosen for the owner. `CardTest`: a ship destroyed by a card leaves the rest of the hits to its owner. `ByHandTest`: the one ship to repair is for its owner to choose; a name given to a card leaves the hits as they were placed. `BarrageTest`: ships to damage are for a player to choose, and what a rule forbids can be done anyway. `CannonTest`: each side fires or holds its fire, in Fast too. `OpeningTest`: an ambush can be left out, in Fast too, and which ship Assault Cannon takes is for its owner to choose. `NowScreenTest`: with the speaker named, everyone's done is the next thing | `secondaries-tablet`, `agenda-elect-phone`, `fight-raid-phone`, `fight-anyway-phone` |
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
| R13 | `DraftScreenTest`: a changed setting and start draft drops the picks, which undo brings back. `FightScreenTest`: start over is a new battle, and can be taken back | |
| R14 | | `design-rows-tablet`, `design-rows-phone-day`, `design-choices-phone` |
| R15 | `ScreenRulesTest` | |
| R16 | | `design-rows-phone-day`, `design-rows-tablet` |
| R17 | `DesignTest`: seat chips tell who is chosen, and one that is out cannot be; segments have one answer or none yet, and keep their places | `design-choices-phone`, `design-rows-tablet` |
| R18 | | `tools-tablet`, `corrections-tablet` |
| R19 | `NavTest`: round and phase stand on the four destinations and on every tool. `TableScreenTest`: outside a turn the stage bar still says round and phase, standing and flat | |
| R20 | `ScreenRulesTest` (no button says "Back"). `NavTest`: the back gesture and the back button both return home | `setup-open-seat-phone` |
| R21 | `ScreenRulesTest` | `now-tablet` |
| R22 | | `secondaries-tablet`, `agenda-elect-phone`, `design-choices-phone` |
| R23 | `NowScreenTest`: a phone on its side says whose turn it is and has every button in reach; eight long names can be told apart, and End turn is whole. `NewGameTest`: Start, the Players heading and two seats stand at the top, six rows at most one scroll away. `AgendaScreenTest`: on a phone Cast and Abstain are in reach whoever is elected. `SidewaysTest`: a battle on a phone on its side, through every moment, with few ships and with many, with large text | `design-frame-phone` (chevron) |
| R24 | `HandoverTest`: End turn and Pass are felt. `TickOnCallTest`: each new call is felt once. `TimerCallsTest`: a call and a signal of the timer that come together are felt as one. `DesignTest`: during a handover only the new name is there to be read out | `now-phone` (outline and arc, at rest) |
| R25 | `StageMotionTest`: the marker moves to the next phase within the time of a handover | |
| R26 | `HandoverTest`: a second tap while the turn moves on ends nobody's turn; two devices that end the same turn end one. `DesignTest`: undo waits after another device's act, and not after one's own. `TableScreenTest`: a second tap within the handover does not end the next player's turn | |
| R27 | `HandoverWithoutMotionTest`: the next name is there at once, and a finger is no quicker for it. `StageMotionTest`: whose turn it is is read out when it changes | |

## Identity and limits

A brass instrument on deep ink. No space art and no imitation of the game's frames, icons or card colours. Night is the default; Day is for lamp glare on a flat screen.

- **Signature element: the initiative ring.** Seats on a ring in turn order; the active seat is a filled arc, the next an outline, passed seats sit inward without fill. A small ring is the phone header.
- **Player colours** stand only on things that belong to a player, always with the glyph and the name. Black is a light outline with hatching. The eight glyphs are our own. Where a colour is picked its name is written too, and a line of the points chart has its colour's dashes.
- **TalkBack:** `selected` is for something that was picked. The row whose turn it is says "Their turn", and the other rows say nothing of it. A problem is announced.
- **Undo bar, little room:** the players' names are written shorter first, then, where the text is enlarged, the words smaller, then what followed from the act (after a comma) is left out, and only then the middle; whose act it was stays. With large text on a narrow screen one of Undo and Redo is its icon and word alone.
- **Type:** Barlow Condensed SemiBold for names and numerals (tabular figures), Barlow for text. Both are SIL OFL, bundled with `OFL.txt`.
- **Never:** blur, blend modes, gradients with alpha or shadows as decoration (some tablet GPUs garble blur and blend modes), long-press or swipe as the only route, sound. One exception: a turn timer the table switched on calls when time runs low or out.
- **Contrast:** text at least 4.5:1, player marks at least 3:1, on every ground in both themes. If a colour fails its test, change the colour, not the threshold.
- **Windows:** the layout follows the window's width, never the device type. Compact is below 600 dp (bottom bar, one task per screen), expanded from 840 dp (left rail, two panes); between them the compact rules with wider margins. Android 16 forces edge to edge and ignores orientation locks on large screens, so every screen handles insets and both orientations.
- **Sizes:** touch targets at least 48 dp on compact, 64 dp on expanded. In table view on expanded, what is read at a glance (active player, points, round) is at least 72 sp and seat names at least 36 sp; a name too long for its place shrinks to six tenths, then takes two lines with every word whole, rather than being cut (`NameSize`). Nowhere does a name or a card's name break inside a word or before a hyphen. With text at more than one and a half times its size, what stands beside a name goes under it, and game cards stand one under the other where two are too narrow for their names.
- **Awake:** in a game the screen stays on. After 2 minutes without a touch it dims; any touch restores it, and the touch that does so presses, drags and long-presses nothing until every finger is up. Table view dims to about a third instead of nearly nothing, because it is read from every seat. While the turn timer counts down it does not dim, and its signals restore it. Below 25 % battery and not charging, table view shows a quiet mark.
- A component that several features use is in `ui/design`; one that a single feature uses stays in that feature.

## The flow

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
| Home | The games, each with when it was last played, and what works without one; only the name until the saved games are read | app start, "All games" | Continue, New game, a row | "Round 2 · Action, Cleo's turn" on the running game; under the one that is shared, how |
| New game | One form, seats in table order | Home | Start; back keeps the form | Title; "6 players · 10 points" |
| Now | The act of this moment | first destination, always the place back leads to | the brass button moves the evening on; "All games" in its bar, and as a row once the game is over | StageBar and the stage name |
| Score | The standings and why | destination | another destination | StageBar |
| Players | Each player's sheet | destination; a row in the turn order | same; back to the list; "About <faction>" on a sheet, where the seat has a faction, opens that entry in Reference | StageBar; the glyph and name stay in the sheet's header |
| Tools | Everything looked up or rarely done | destination | a row | StageBar |
| Join a game | The address and code of a host, typed or from the invitation said yes to; below the fields, so that nothing moves them, the games found on the network, or that they are looked for; scanning with the camera is named | a row on Home, or a confirmed link | Join, and the game that is joined is shown; back | Title |
| Several devices | Whether the game is shared, the code and QR code to join it, and who plays on this device | Tools, at the top beside Table view; a row on Seats of a shared game | back; Share this game, New code, Stop sharing, Host from here and Leave stay on it | TopBar with round and phase |
| Timer | The turn timer's exceptions: the times, a bank put right, a clock started again, sound and vibration. Nothing in a game leads here by itself | the timer strip; Tools | back returns to the screen it came from | TopBar with round and phase |
| Combat, Reference | Look-ups | Now's bar; Tools; Combat also from a player's menu in the turn order | back returns to the screen they came from; in Reference the filters fold away while the keyboard is up, but for one that is on; an open entry that fills the screen closes first, by the arrow too, but for the entry a sheet led to: from that one back returns to the sheet, also after a restart | TopBar with round and phase |
| Odds | What is likely, for who wants to know | Tools; "Odds" on Combat and on Battle | back returns to where it came from; "Battle" to the sides or the battle | TopBar |
| Timeline | What happened, what was recorded wrong, and the summary | Now's bar; Tools; "Game summary" | back returns to the screen it came from | TopBar with round and phase |
| Battle | A space or ground battle rolled out by the two who fight it, on one device or on those that share the game | "Start the battle" on the battle side of Combat; in a shared game the row "Battle" on Now | Done; back keeps the battle for "Continue the battle" or "See how it ended", also after a restart | TopBar, in a game with round and phase; the battle's own round above the dice |
| Table view | Now for the middle of the table | Now's bar; Tools | "Leave", back; Score and Combat, and back leads here again | StageBar in Stand, round and phase in Flat's middle |

Rules of movement:

- A tap in a joined game that has no answer after a second says "Waiting for the other device…" above the undo bar, until it has one or the connection counts as lost.
- A joined game that has lost its host says so where a problem stands. Once the host has been gone for half a minute, "Host from here" is under it, and the same row is on Several devices: sooner it would be tapped for a gap in the Wi-Fi. It asks once and says what it replaces, and the host's return takes the question away. A host that taps "New code" says so to the joined devices: they read that it has a new code and are not offered "Host from here", which would split the game, until they have joined again, also after a restart. Why joining by hand came to nothing stands in the dock above "Join".
- Where another device comes with the game of an earlier host, and it went on there without the one that took over, that one asks "Which game goes on?" before either is replaced. Only its two buttons answer.
- An invitation link, from the camera or anywhere else, opens a dialog over whatever is shown. "Join the game" leads to Join a game, and from there to the game. The link of the game that is followed already just shows it.
- The same dialog comes after Join on Join a game when this device hosts or is connected: it says what becomes of that game. When joining comes to nothing, the address and the code of the invitation are still there for another try. Back while "Joining…" gives the joining up, and a game followed before stays as it was.
- On a device that hosts, opening another game or starting a new one asks first: "Stop sharing for another game?". Without sharing nothing is asked.
- For half a second after a delete or its undo the archive takes no taps, so that the second tap of a slow double tap does not reach what moved up.
- Deleting the game that is hosted asks first too: sharing stops; Undo brings the game back, shared again when it is opened.
- "Orrery is not on their phone yet?" on the host's screen shows the download's QR code instead of the screen, never beside the code to join; its row and back lead back. The row names the download page, for whoever would rather type it, and under it stands that iPhones cannot join and that this device is enough.
- Leave asks first: taps no longer reach the others, and coming back takes the code.
- Where a player of this device cannot be called because notifications are off, Several devices says so under "Who plays on this phone?", with "Allow notifications" to Android's settings.
- After joining a game for the first time a dialog asks "Who plays on this phone?". "Nobody", back and a tap beside it are answers too, and it does not come again for that game.
- "Who plays on this phone?" after joining is answered by its buttons alone, since it is asked only once: a tap beside it or back leaves it there.
- The question whether to count the time away says who had the move. A tap beside it does not answer it, because counted time cannot be taken back; back does.
- The sheet with advice is a window of its own, as other sheets are: a screen reader is told of it and reaches nothing behind it.
- **System back** closes the innermost thing first: menu, sheet, picker, edit mode, detail, then screen. Every sub-view with a cross or arrow has a matching `BackHandler`.
- A tool opened over a screen leaves that screen as it was: back finds the open sheet and the half-entered vote again. Going to a destination starts it afresh, but for what is half entered on Now.
- Tapping the destination you are on returns to its top (closes a ledger or sheet).
- "Keep playing" holds for that game until another seat would win it or none, also after the game was left and after a restart.
- While the keyboard is up the undo bar and the destinations make room, in table view too, and the dock of New game, in a low window its bar and those of Join a game as well. With a keyboard of keys attached Start stays, as nothing else would bring it back. A sheet in a low window leaves out its title, pinned head and docked button meanwhile, so that the field and what it finds are both in sight; back lowers the keyboard and brings them back.
- The agenda stop appears in the stage bar once the custodians are taken, or when the phase is Agenda anyway. Before that a round has three stops.
- "End game" leads to Now, where the winner and "Game summary" are, from whichever screen it was tapped on. In table view it leaves table view.
- A paused game shows "Paused" in the stage bar everywhere.
- **Pause** is in the bar of all four destinations, on a phone, and on a tablet too narrow for the words of Now's acts, in Now's menu, for a meal with the app open: without a timer that time would be the active player's. Where the timer's strip or the table view has its own, the bar has none. Playing on ends a pause, so a forgotten Resume does no harm.

Taps that must hold (`TapBudgetTest`), each target whole on the screen without scrolling:

| From | Outcome | Taps |
|---|---|---|
| Now, table view | End turn | 1 |
| Now | Pass, pick a strategy card, everyone's done | 1 |
| Score, the status screen | Score a public objective | 1 |
| A ballot | Cast a vote | 3 |
| Any screen of a game | Undo, redo (on Battle: the battle's step back, no redo) | 1 |
| The status screen | One seat scores a public and a secret, and scoring is closed | 4 |
| The status screen | Six seats score both, and the table reaches the next phase | at most 22 |
| The status screen | Six seats score a public, and scoring is closed | 7 |
| Now | Combat or rules | 1 on a tablet, 2 on a phone |
| Now, in the action phase | Combat with the player on turn against another, both sides set | 2 |
| Now | Any seat's technologies | 2 |
| Home | The first pick of a new game | 3, with the same group 4 |

## Why it stands where it stands

What a picture does not tell:

- **Turn timer:** playing with it takes no tap beyond what the app records anyway. In setup and on its tool the switch alone gives a good game; the turn and the bank are rows, the other times stand behind "More times". The times step further the longer they are (`TimerOptions`), so that no value is many taps away.
- **Pass and Abstain** stand to the left of a wider End turn or Cast, on every size.
- **Summary, time per round:** under the time per phase, from the same clocks, so pauses and time away are in neither and the rounds add up to the phases. The round in play says "so far", as of the last tap. A game of one round lists none, as the phases are that round.
- **The tablet's side pane** holds quiet rows to read, never the Score screen: no steppers and no second way to act beside the phase. In the strategy and action phases the laws in play stand under the seats, since that is when most of them bite; the seats come first, so laws may start below the fold.
- **Objectives of setup:** the cards that lie face up from setup are asked for in round 1's strategy phase, by a quiet row that goes once they are in. The scoring step offers "Reveal an objective" as long as fewer cards are entered than lie face up by then, and never says that none are face up.
- **What outlasts a look elsewhere:** what is half entered on Now (a vote, the search for an agenda) is there again after a look at any destination, the vote also in table view and after a look at Home, and a turned tablet keeps what was open or typed. A sheet or question open over an agenda is there again after the system ended the app, as long as the votes are the same.
- **Status, scoring:** the secrets stand first, though last on Score. The public cards grow by one every round and would push them out of sight. The seats are in initiative order here, because that is how they score, and in seat order on Score.
- **Status, revealing:** the card and the finished step are one act, so one undo takes back both.
- **Status, the custodians token:** while nobody has it, "Custodians token taken" stands first among the ways on from the steps at the table, and asks in place who took it. The answer is one act: the point, the same one Score gives, and the agenda phase it opens. Left alone it costs no tap; once somebody has the token it is gone. It is not offered while scoring or the reveal is still to do, since it would skip them.
- **Status, leaving:** the way out that the brass button does not take ("without agendas", "leave early") is always a row on the screen. A step ticked out of order is skipped by the stage.
- **Status, exceptions:** a step carries a line only where a faction, a law or a recorded technology changes it (who draws or gains more, what a law caps). Technologies need not be recorded, so a line never says what everybody else gets. Scoring names what happens as the phase starts. The side pane stays a bare list.
- **Secondaries:** an answered row stays where it was and keeps its height, and its answer can be changed there until the last one closes the panel; after that it is undo. What the card's player does stands there too, named, under the answers, so that none of them moves down for it. While Imperial is followed, "+1 Imperial" gives its player the point, the same one Score gives, so it is counted once.
- **Shared, somebody else's turn:** the act stays where it is and works, but is tonal and names its player, so that nobody ends a turn by habit. In the table view, where the button may be narrow, the act then stands over the name ("End turn", "Bartholomew"), and only the end of the name is ever cut. A device on which nobody in particular plays looks like a single one.
- **Undo after a pause:** a pause that has ended goes along with the act before it, so one Undo takes back the last thing the table did, and names that; one Redo brings both back. While the clock is paused, Undo ends the pause.
- **Agenda, Covert Legislation:** the vote is on names, as nobody sees the card. When it is over the app asks once which card it was; the names then become its outcomes, and the outcome does what that card does. "Card not listed" records the outcome alone. No other card asks.
- **Agenda, a rider that comes true:** the points of an Imperial Rider and the speaker token of a Politics Rider move with the outcome, without a tap. What other riders give is the table's to carry out.
- **Agenda, counted at the table:** a table that votes aloud records the outcome alone, by a row beside "Rider or prediction" until the first vote is entered. Entering the votes stays the main way, and the only one where the card rewards or punishes those who voted for it.
- **Agenda:** the outcome just recorded stands above the next search, with what its card does, because the table carries it out now; seeing it takes no extra tap. While something is typed what it does makes room.
- **Ballot, names and tally:** the tiles to vote for stand in as many columns as keep every name in whole words, down to one. Where the ballot stands still, an election's tally of more than two is beside the number pad, where all of it can be read. A low window too narrow for the tally beside the voter leaves the question out and puts the tally under the names; one too low for the whole pad puts its number beside the acts.
- **Strategy, Checks and Balances:** while the law is in play, a tap on a card asks "Leadership for whom?" and lists the others who still lack a card; where only one can get it, it is not asked. Whose pick comes next follows whoever picked.
- **What a strategy card does:** holding a card, a taken one too, opens a sheet with its primary and secondary in our words, and picks nothing. TalkBack names the hold "Read the card". The same text is in Reference.
- **Strategy cards** stand four to a line where their names fit, so that all eight are in sight on a tablet with the clock above, else two, else one.
- **Short of height** (a phone on its side, or large text): the strategy cards come before the order of the picks, and the followers of a card before what it gives them. Cards whose names would break stand one to a line.
- **Score, taking an objective back:** in the round it was scored a second tap on the name is free. In a later round a sheet names that round, with "Anyway": a scored objective stays scored, and the card still shows its ticks.
- **Score, a point that moves takes its card along:** "Move to" on a law's, a relic's or a planet's point also moves the card, where it is with whoever has the point, and one Undo takes both back. The law keeps the round it was passed in.
- **Laws, a vote recorded wrongly:** "Correct the vote" in a law's menu, or a tap on a law under "Not in play", lists every outcome with the points that change with it, and who becomes speaker. The law, whom or what it names, the point of its card and those of riders follow, and the speaker token of a Politics Rider or Public Execution, unless it has moved for another reason since; then it stays and the sheet says so. Everything played since stays, and one Undo takes it back. Only points that vote gave change; where nothing tells whether it gave one, as with a point entered by hand or put right while the law was out of play, that point stays, none is added and the row says so. The vote stays as it was recorded on the timeline and among the round's agendas, and a point counts from the round it is put right in. "Remove" is for a law that left play, and keeps its points.
- **Directives, a vote recorded wrongly:** those with points, a rider that gives some or a hand on the speaker token stand under "Directives" on Laws and are put right in the same sheet, by the scores the vote was held at. What any other directive did is on the table, so none of them is listed. The timeline goes on saying what was recorded, so the sheet marks that outcome "As recorded", and an outcome that changes nothing cannot be tapped. Laws that a directive took out of play, or left there, stay as they are, and until the agenda phase ends whoever was recorded as elected by Public Execution is still not asked to vote; the sheet says either where it applies. So does it where the speaker stays, which is also the case after a correction that moved nothing but the token.
- **Score, an objective put right in a later round:** unticked for one player and then ticked for another in the same turn, it keeps the round it was scored in, on the ledger and in "Points by round". In the status phase, or while Imperial is played, objectives are scored, so there a tick is one of this round; so it is after anything else about points, or when the new player is ticked first.
- **New game after a draft:** the finished draft fills the form in once. It gives players, factions, speaker and boxes; the points, the galactic events its boxes allow and the time stay as entered. Coming back to the form, or starting from the same draft again, keeps what was changed since.
- **New game, start over:** the form it empties is kept with the setup draft, so "Undo start over" is still there after leaving or a killed app, until a game starts.
- **New game, names:** a seat without one has an empty field; its row and the field's hint say "Player N".
- **Drawing lots:** "Random factions" is taken back by "Undo random factions" in the menu (R13). What "Pick from N" dealt is offered again when the seat's faction is cleared.
- **Galaxy and draft** opens on the map, and on the draft while one is running; back then leaves the screen. The draft's Undo names the pick it takes back.
- **Draft from New game:** the row says that a draft is for 6 players. The form's names and boxes fill a draft in which nothing was started or set by hand. Each pick starts at the top of its list, and the finished map names the players on their homes.
- **Seats, "Back to setup":** only while nothing but the game's creation is recorded, and the game is neither shared nor read-only; a game whose sharing is being tried again is shared. It opens New game filled in with this table and deletes the game, which the archive can bring back.
- **"Adjust by hand"** is the last group of a seat's ledger, not on Score.
- **Score, out of time:** "End the game now" is the last group while the rules have no end to offer. Its sheet names every player, the leader on top, since the tie break of an evening cut short is the table's own. It asks for nothing and is never brass. A winner named there is doubted on Now only when somebody gets further ahead of them.
- **Score:** "End the game" stays as a row once somebody chose to play on; it then takes the place of that group. Where it is offered because the deck is spent, it comes only once a card is due and none is left, not when the last one is turned up: in a status phase after "Scoring done". The deck's last card turned up in a status phase, also on Score, is that round's reveal and ticks the step off.
- **Game over, a score that changed:** where the winner no longer has what made them one, "Reopen game" stands on Now under their name, with what they have now. Nothing reopens by itself, and a winner the score bears out has the way back on Score alone. Taking an end back, by that row or by undo, counts as "Keep playing": the question does not come again for the same seat. An end the score no longer bears out is taken back without that, so whoever has the target now is asked about.
- **Marking a strategy card unused** in the action phase also puts a holder who had passed back in, in the same act: nobody passes before their strategic action.
- **Home:** the brass Continue lies in the running game's card, the exception in R4. A game that is hosted or followed is so again at every start, so a line under it says how it is shared, in the words of Tools, and leads to Several devices, where sharing is stopped or the game is left. Back leads home again. A game that is not shared has no such line. After a crash it is brass too, under the message.
- **Players on a tablet:** the list shows every seat's goods, technologies and planet totals beside one sheet, so a trade can be judged without two sheets side by side.
- **Flat, "Seats":** each tap moves everybody one place on. Outside the turns no seats are drawn, so the ring of them takes the panel's place while they are shifted, with what happened and "Done" in the middle; no tile acts meanwhile. Done, back, or a change of who is waited for, or of what the table is at (phase, turn, a strategy card played or done), brings the panel back. In a turn the seats are drawn already, so a tap there leaves no ring behind for what comes next.
- **Table view, the phase's time:** beside the round the bar (and Flat's middle) says how long this round's phase has run, without pauses; the time over all rounds is the summary's.
- **Flat:** the active tile holds everything that player can do. The middle holds nothing of the player's. Where a window has no room for that and a middle to read, as on a phone with the largest text, table view stands and offers no Flat; that never depends on whose turn it is.
- **Flat, what faces whom:** the middle, and outside the turns the panel that takes the screen, face whoever the table waits for: the turn, the pick, the vote, and else the speaker. Turning by hand is counted from there and holds until another is waited for. The advice sheet over an act faces the side of whoever acted.
- **Table view, strategy cards:** each seat has the numbers of its cards, framed like cards, and a used one is struck through. In Flat they stand under the glyph, so that the name keeps its width.
- **Table view, the bar:** Score and Combat are there in a word each. A phone that lies flat or on its side has no width for them, so there they are in "More", with Day and Night.
- **Table view, who is winning:** outside the turns no seat's points are in sight, so one line above the panel gives them all, the leader first, after the points to win. A window too low for it has none.
- **Combat:** the sides are asked before the units, each in one row that opens the players and then every faction, so that eight players take no more height than two. The card with the result, or with the ways to a battle, is in view at every scroll position, below what is entered: it grows with the fleets, and a stepper that is tapped several times stays under the finger. When it has grown it takes no tap for half a second.
- **Combat and Odds, two places:** the same sides, on two screens. Seeing the odds spoils the roll, so "Combat" opens the battle side, which shows no chance and no average and does not even work them out, and has no control that shows the two as equals. "Odds" is its own row under Tools, and one quiet act at the start of the line with Space and Ground on the battle side, outside a game the only way there; "Battle" in the same place leads back. System back and the arrow leave the odds for where they were opened from, and "Battle" from odds opened under Tools leads to the battle side. A battle begun or continued from the odds closes them, so back from it never brings them up. A start returns to the screen under the odds, never to them. "Stop after round" and "How it is counted" are about the odds and show only there.
- **Combat, a phone on its side:** what is entered scrolls in one column and the card stands beside it, so that the fleets have the whole height; "Odds" stands under the card at the right, away from the steppers and from the ways to a battle.
- **Combat, who attacks:** in a seat's turn, until somebody changes something, the active seat is the attacker, with a faction or without. On a device that one player has to themselves, that player's seat, where it has a faction, is on the other side, and attacks where no seat has the turn. From then on the sides stay as entered, also over later turns, and "Clear" empties them.
- **Combat, from the defender's row:** in the action phase the row of every other player still in the game has a menu with "Start a battle", in the place of its chevron; a tap on the row still opens the sheet. A menu, since a row has one tap target (R9) and the sheet has that. It opens Combat with the player on turn attacking and that player defending. What was entered stays where the sides are of these two already; else they start without units. A battle under way stays as it is, with its way back.
- **Combat, upgrades follow the game:** the unit upgrades of a side that is a player's change with that player's technologies, also after a restart, for as long as they are what the game says. Once the table sets them otherwise, they stay as set; choosing that player again takes the game's. Without being told, only the upgrades follow, not the units or what else was switched on.
- **Combat, events and laws of the game:** odds and battle count them without being switched on, with nothing to read or tap. Publicize Weapon Schematics takes Sustain Damage from war suns, Articles of War takes from mechs what else is printed on them, Age of Fighters makes all fighters the upgraded ones, and Conventions of War Abandoned triples bombardment hits. Prophecy of Ixth is on for the side of the player who holds it, and follows that law as upgrades follow technologies. Cosmic Phenomenae and Wild, Wild Galaxy change what a switch does, and its name says how where a number changes ("Nebula +3"): the app does not know where a fight is or which cards are held. "Not counted" names, of events and laws, only what is in play. A battle keeps what it was begun with.
- **Combat, the dice under a unit** are those that will be rolled: what a faction always adds or takes away is in the number. What somebody switches on, and what a unit does for the others beside it, is not.
- **Combat, sides are kept:** what was entered is there again after the process was killed, with a battle or without one.
- **Combat, odds being worked out:** the card says so, in the place of "Add units to both sides". Odds of the sides before stay where they are, dimmed, with that line under them, so that nothing moves and nobody takes them for the new ones.
- **Combat, damaged units and cargo** stand behind one row, "Before a battle", that says what was entered, on the ground without cargo and only where a unit can sustain; nobody has to open it to fight. Cargo is unknown until somebody says it is known, which is not the same as none. The odds are for whole units, so with a damaged one the odds give none and says why; a battle can still be begun.
- **Combat, the units** go up to 10 of a kind on a side, fighters and infantry to 30: more than any table has, and what a shared battle can hold.
- **Combat, the way to a battle** stands on the battle side only, in the card where the odds have their result: whoever starts to roll has not been told how it is likely to end. Where nothing can be begun the card says why. The odds begin none, but lead back to one that was left, and say that they are of the sides as entered, not of the battle as it stands.
- **Battle, the odds:** "Odds" among the acts of the bar opens the odds over the battle; back, "Battle", or "Continue the battle" returns to it. Hits half placed are still placed then, unless what was to decide has changed meanwhile. The same holds after the app was killed in the background, for the card sheet and a half typed card name too.
- **Battle, whose loss:** which ships are lost is a decision of play. The app chooses nothing, in Fast either; "Suggest" fills in an answer and still waits for the brass. Only where the hits take everything that side has is it filled in from the start.
- **Battle, a ship's fate:** taps lead a ship through what can become of it, and each says how many hits it takes. A ship that can sustain may also be given up unhurt, for one hit instead of two; that is the last choice, because it wastes a hit the fleet could have taken. TalkBack says the fate in full, and what the next tap does. A single hit goes with the finger to the next ship tapped; of more, the hint says to free one first.
- **Battle, the names:** where the game knows who fights, the dice, their results, the button and the winner go by the player, with glyph and colour; what is read out adds "(attacker)". A die is tinted in that colour while it tumbles and filled with it where it hits. Without a game, or with one player on both sides, it is "Attacker" and "Defender", as in the story of what the cards did.
- **Battle, the dice:** a phone has the dice of one side open, those thrown last, and one line for the other; both sides' dice and the ships do not fit. While hits are placed those close as well, once they lie: the ships are the task then. On an expanded window all lie open and are up to twice as large, since a tablet is read from across the table: as large as leaves none of them out of sight. They too close while hits are placed, unless the window is high enough for the ships as well. Dice lie until the next roll and say "from round 1" once the round has moved on.
- **Battle on a phone on its side:** the dice stand to the left, the ships and the dock to the right, so that the dice or their result, the ships to choose from and the button are there at once; only the ships scroll. The dice are as large as the height allows, and only counted by kind where they are too many to draw. While hits are placed the dice that made them lie open, and only ships that still stand are listed. The dock has no width for its hint, which stands above the ships it is about.
- **Battle, the suspense:** while dice tumble nothing gives the outcome away: no hit count, no next round, no ending, no brass. "Show all" stands where the brass was, and as the dice come to lie the dock takes no tap for a moment, so that a late or double tap on it rolls for nobody and puts nothing away. All this is so with the system's animations off as well, unlike the rest of the app (R27): the roll is what the players look at, asked for by a tap, and dice that lie at once look like a fault. Who wants no motion has Fast and "Show all".
- **Battle, a step back** gives the same dice again, so it corrects a slip and never buys a better roll. In a game it is the Undo of the undo bar, which names it and on this screen never takes back an act of the game; there is nothing to redo, and Undo is disabled where there is no step or the battle does not go on here. Outside a game there is no bar, and "Step back" stands with the other acts of the bar on top. "Start over" and "Fight again" can be stepped back from as well (R13).
- **Battle, the barrage** is a roll of its own before round 1, named under the round and on its button; a side without one says "no barrage". Fighters are all alike, so nobody is asked which are lost: the line under the round says how many, and how many hits found no ship. Fast stops after it, before the round: Fast saves taps and never a decision, and here a card can still save a ship and a retreat be announced. A round without a barrage stays one tap.
- **Battle, space cannon** fire before round 1, under a heading of their own and never "Round 1". One side is finished before the other fires, and each fires or holds its fire: also in Fast, since nobody has to fire. The line under the heading says how many hits they make and how many were cancelled, also by a card chosen beforehand, and then what was lost. What fires beside the ships, such as a PDS, stands in the dice as their source and below the ships as a plain row that says it cannot be hit; it is nothing to tap. A side without says "no cannon". What a lost ship carried is seen to before round 1. If a side has no ship left then, "No combat took place" and nobody has won. Holding fire is no card, so it is not among the cards played.
- **Battle, on the ground:** the same screen and the same acts, with "units" where a space battle says "ships". Before round 1 come "Bombardment" and "Space cannon", each under its own heading and left out with one tap, as space cannon are in space. A planetary shield that stops the bombardment is named in the line under the heading, since otherwise a step seems to be missing. There is no retreat, so none is offered. A bombardment at the end of a round stands under that round, not before it. Ships and structures that only fire stand below the ground forces as plain rows, while they have something to roll. The end says whose the planet is and which structures are lost with it, or replaced by the attacker's own where the L1Z1X take it. A planet that structures alone hold against every attacker is a win of the defender in the odds. Where neither side can hit any more the app decides nothing: the rules name no answer for the ground.
- **Combat, the dice under a count** are each unit's own: "5+" is one die, "3×3+ each" three for every one of them.
- **Battle, landing** is not asked for: the sides as entered are those that land. Whoever lands fewer after the bombardment takes them off by hand, under "Play a card".
- **Battle, an ambush** is a step of its own at the start of round 1, named under the round, for a side that has one. Its other answer is "No ambush", in Fast too. The line under the round says what it hit and what was lost. Nothing modifies it, so a card at that moment is for the rolls of the round. Leaving it out is no card.
- **Battle, Assault Cannon** works by itself before any dice but an attacker's ambush: the sides take turns at the start of combat, the attacker first. The line under the round says who takes a ship of whom, and the hint who has to choose it; it is asked only where the ships are not all alike. When it takes the last ship the battle is "Over before anyone rolled", and "Fight again" is absent, since other dice would change nothing.
- **Battle, what happens by itself** (repairs, an explosion) is one plain line in the same place, until the next act. A question comes only where there is more than one ship to choose from, and is answered by tapping ships, as for losses.
- **Battle, sustaining where a rule forbids it** is the last thing a tap offers, not the first, and says why beside "Take N hits anyway".
- **Battle, ships of one kind** are told apart as "Dreadnought I #2": a bare number would read as part of the name. A ship alone of its kind has none.
- **Battle, "Play a card"** is one quiet act that looks the same in every moment. The app never asks for a card, nor hints that somebody holds one: that would tell the table what is in a hand. Before the first roll of a round, while a ship that has just sustained can still be hit (an immune one does not count), "Direct Hit still possible" stands on a line of its own above it, which follows from the ships alone. In a low window it takes the place of the words on shaking the dice. The sheet says what can be done to dice, hits and ships, not which card does it. Direct Hit stands first and only when a ship has just sustained, so it takes two taps; then rolls, hits, dice, ships, ships that join, dice of a card, and retreat and end. "Played by" stays in sight while the sheet scrolls, names each side's player with their glyph where the seat is known, begins with the side of the player who has this device to themselves, and keeps what was set while the same step is due, also when the sheet is opened again. One line under it says what every player could miss: that cards for the end of a round and the start of the next both still count until somebody rolls, and that a card that does two things (a ship given up, then its hit) is played as two. Under the round it says "Not rolled yet" between two rounds, at every table. Hits and dice of a round that has closed, of the barrage or of the space cannon, say so in their heading.
- **Battle, dice of a card:** for a card that rolls dice of its own the sheet asks how many and from which number they hit. They tumble as those of ships do, in Fast not, and only when they lie does the line above them say how many hit; nothing waits for that. They lie there until the next act, and stand with every face among the cards played. They do nothing by themselves, not even to hits half placed; what they lead to is played by hand, and where they hit, a line under the dice says so and names "Play a card".
- **Battle, a stop after some rounds** is a question for the odds. The battle goes on, and says so in one line below the ships.
- **Battle, dice and ships by hand:** what a card works on is chosen first, dice or ships, of one side at a time; what can be done to them then stands below, and what was chosen stays in sight. An amount goes on one die only, and stands in a ring at its corner. For ships all acts always stand there, and those that do not fit are disabled, so that no button moves.
- **Battle, the cards played** stand under "Cards played" with the other acts of the bar, by round, with what each did. Which card it was is never asked when it is played; there it can be said afterwards, with any name. That changes nothing on the table, not even hits half placed. Direct Hit names itself.
- **Battle, a retreat** is announced below the ships. "Retreat" beside "Play a card" leads there and announces nothing. Who leaves then stands under the round. It is no question, and who stays needs no tap.
- **Battle, a retreat that was stopped** can be announced again only past one short line with "Anyway".
- **Battle, what has no room at the end:** the heading says that it is over and who won. The owner chooses what is removed where there is a choice, among the fighters and the ground forces, as with any ships. The end says what a side had no room for in one line; where nobody entered what a side carries, it asks to look instead, and nothing is removed.
- **Battle, a card that reaches back:** a card can change a round that had closed. The line under the round then says so in plain words: "Back to round 1. Defender chooses anew which ships take 3 hits." Hits that a card adds once a round is over are owed in the next, and lead back to nothing. It stays until the next act. Dice that already lay there lie still; only those rolled again tumble, and until they lie nothing is said of what they led to.
- **Battle, a card against the rules:** the sheet says why in one short line, with "Anyway" beside it (R3). It never blocks: the table may know a card the app does not.
- **Battle, one at a time:** it belongs to the game it was opened in, or to none from home, and only there does the way back to it show: "Continue the battle" with how far it has come, or "See how it ended" until it is done, also when other fleets have been entered since. Starting another takes its place, and the row that starts it says so, elsewhere too. Each game has its own sides on Combat, and so has home.
- **Battle, the last one (R13):** the battle that another took the place of, or that "Done" put away, is offered back on the battle side of its game as "Bring back the last battle", also after a restart, until it is brought back or another takes its place there. It comes with its sides, unless others have been entered since that no battle holds, and what it takes the place of can be got back the same way. It is one row, one line high under two others.
- **Battle, Done:** a battle that is over leaves its game clean sides, on the device that tapped "Done". Fleets entered there since are not that battle's and stay. A joined device clears them once the sharing device has put the battle away, and not where the Done did not count.
- **Battle, on to the planet:** a space battle that the attacker has won offers "Invade a planet". It has a line of the dock to itself; in a low window it stands beside "Play a card", wrapping where one line cannot hold them, and with large text that line scrolls with the ships. It is offered only where the result is still the battle and this device can act. It does what "Done" does and leaves the sides of the ground battle: the same players with their upgrades and what they keep for the game, the attacker's ships left that can bombard or add dice to the fight on the planet, still damaged where they were, and the mechs and infantry left that they carried, where the cargo was entered. Other ships can do nothing there and are not carried, and neither is a bonus or a reroll entered by hand. Troops of an unknown cargo, and what defends the planet, are entered there.
- **Battle, the next planet:** a battle for a planet that came from "Invade a planet" offers "Next planet" when it is over, won or lost. It does what "Done" does and leaves the sides of another planet: the troops that did not come down on the last one, where they were counted, or else none to start from; the ships that have not bombarded, since each does that once; and the same defender with no units. It is not offered once all counted troops are down, nor after "Done", a new space battle or a restart.
- **Battle, on several devices:** a battle that others begin takes nobody's screen. Now has the row "Battle" under the bar while it lasts, with how far it has come, or with what this device's own player has to do; in a low window it is one word in the bar. It is not brass: it asks for nothing. A phone calls its player only for hits to place and ships to choose, never to roll. Where the battle does not go on here, one line stands in the place of the buttons and says why: this device is cut off, or the shared game has no battle any more or another one. When the sharing device has an app too old for shared battles, the line stands quietly below the ships and on the battle side of Combat, and the battle goes on. A sheet that is open and hits that are being placed stay while others act. Out of reach, Done only leaves the screen. A battle that cannot be begun leaves the sides where they are, and says why.
- **Battle, put away by somebody else:** whoever looks at how it ended keeps that until they tap Done.
- **Battle and an update:** no battle is promised to the next version ([ARCHITECTURE.md](ARCHITECTURE.md)). While one is under way, About says beside the update that it may not be kept. One of this device alone that cannot be read is said to be gone, on the battle side where it was fought, until the app is closed after that was shown or another battle begins.
- **Battle of another version of the app:** the battle side says in its place that there is one that cannot be shown, and how it could be.
- **Correct, strategy cards:** the form names the round, since only the cards of the round in play can be put right, and says that earlier rounds stay as recorded.
- **Timeline:** the act that begins a round is the first of that round, not the last of the one before. An act is one row with the time it was done, and opens in place for "Rewind to here", so that more acts fit on the screen. The act stays: the row says how many after it are taken back, and the question names them and what stays.
