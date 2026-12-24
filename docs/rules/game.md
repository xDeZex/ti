# TI4 game structure (domain reference for the companion app)

Checked 2026-12-23. Own words throughout; not rulebook text. Scope: 4th edition with Prophecy of Kings (PoK), the codices and Thunder's Edge (TE).

## Sources

- [LRR] Living Rules Reference **2.0**, dated 2020-09-22. No newer one found; it does not cover TE. Read from an unofficial mirror: https://github.com/M3dnar/ti4-faction-reference/blob/main/public/living-rules-reference.pdf
- [TE] Thunder's Edge rulebook (official): https://cdn.svc.asmodee.net/production-fantasyflightgames/uploads/2026/08/te_rulebook_web.pdf
- [TR] Community rules site: https://tirules2.com/ (pages R_agenda_phase, R_strategy_card, R_transactions, R_victory_points, R_warfare, R_construction, R_status_phase, R_legendary_planets)
- [ATI] AsyncTI4 community data: https://github.com/AsyncTI4/TI4_map_generator_bot

Confidence: **high** = read in LRR or TE rulebook; **medium** = community source or partial reading; **low** = weak; "unverified (memory)" is marked inline.

## 1. Setup facts (high, unless noted) [LRR Complete Setup, TE]

| Fact | Value |
|---|---|
| Players | 3–6 base; 7–8 with PoK components (medium) |
| Victory point target | 10, or 14, chosen by the group |
| First speaker | random |
| Objectives dealt | 5 stage I + 5 stage II, facedown; first 2 stage I revealed |
| Secret objectives | draw 2, keep 1; hold at most 3 in total, scored ones included |
| Command tokens | 3 tactic, 3 fleet, 2 strategy; 16 per player in the supply |
| Strategy cards | 8, all available |
| Trade goods / commodities | 0 to start (faction or position exceptions); commodity maximum is per faction |
| Custodians token | on Mecatol Rex |
| Action card hand limit | 7 (effects can change it) |

- Five players without hyperlane tiles: the three worse-placed home positions get starting trade goods (2, 4 and 2 in the diagram).
- Factions may override starting values (technologies, units, trade goods). Faction data is outside this file.
- TE additions: the group may put one or more **galactic events** into play; each player takes a faction **breakthrough** card; the Thunder's Edge token starts off the board, expedition side up; Mecatol Rex uses the legendary tile; Construction and Warfare use the new cards; relic deck used even without PoK.
- Separate modes with their own rules, not covered: Twilight's Fall (TE), Alliance variant (team play; 14-point track, one ally needs 14 and the other at least 10).

### Galactic events that change what an app tracks (medium, [ATI] only)

- *Civilized Society*: all public objectives faceup from setup; no limit on publics scored per status phase; reaching the target does not end the game at once, it ends after that round's status phase, highest VP wins; tie broken by influence of controlled planets plus unspent trade goods.
- *Hidden Agenda*: votes are secret and simultaneous; no talk, no transactions in the agenda phase.
- *Age of Commerce*: no neighbor requirement for transactions; no commodity cap; replenishing adds the faction value.
- *Total War*, *Zealous Orthodoxy*, *Monuments to the Ages*: add new ways to gain VP.

Design consequence: allow manual VP changes with a reason, and make end condition and objective reveal configurable.

## 2. Round state machine (high) [LRR]

```
Setup
 └─> Strategy ─> Action ─> Status ─┬─ custodians removed ─> Agenda ─> Strategy (round+1)
                                   └─ otherwise ──────────────────> Strategy (round+1)
Any state ─> GameOver (VP target reached, or no objective left to reveal)
```

State to hold: round, phase, speaker, seating order (clockwise), VP per player, strategy card holder(s), exhausted flag per card, trade goods per card, passed flag per player, active player, custodiansRemoved, revealed/remaining objectives, laws in play, command pools, trade goods, commodities.

## 3. Strategy phase (high) [LRR 84]

1. From the speaker, clockwise, each player takes one unchosen card. Trade goods on it go to that player immediately.
2. With **3 or 4 players**, after everyone has one card, repeat for a second card, again from the speaker clockwise (not reversed).
3. The speaker puts 1 trade good on every card nobody took. These accumulate across rounds.
4. Go to the action phase.

| Players | Cards each | Cards left over |
|---|---|---|
| 3 | 2 | 2 |
| 4 | 2 | 0 |
| 5 | 1 | 3 |
| 6 | 1 | 2 |
| 7 | 1 | 1 |
| 8 | 1 | 0 |

No other strategy-phase rule for 7–8 players was found (medium).

Cards are in [`strategy-cards.json`](../../catalog/src/main/resources/catalog/strategy-cards.json).

### Initiative order (high) [LRR 48]

- Lowest card number first; unchosen cards are ignored.
- With two cards, only the lower number counts.
- Naalu's "0" token gives initiative 0.
- Order drives action-phase turns and status-phase steps. It is **not** the order for voting or for secondaries.

## 4. Action phase (high) [LRR 3, 82]

Turns go in initiative order, looping and skipping passed players, until all have passed. Each turn is exactly one of:

- **Strategic action**: resolve the primary of one of your unexhausted strategy cards. Then each other player, clockwise from your left, may resolve the secondary (usually by spending 1 strategy-pool token). Then the card is exhausted. Passed players may still use secondaries.
- **Tactical action**: spend a tactic-pool token to activate a system, then movement, space combat, invasion, production (space cannon windows inside).
- **Component action**: an "Action:" ability on a card or faction sheet.
- **Pass**: allowed only once all your strategy cards are exhausted (both, at 3–4 players). Forced if you cannot act. A passed player gets no more turns this phase. On the passing turn you may still make transactions and use start-of-turn abilities.

If everyone else has passed, the remaining player takes consecutive turns.

**TE, end of turn** [TE]: a player may commit to the Thunder's Edge expedition by paying one unclaimed cost: 5 resources, 5 influence, 3 trade goods, 2 action cards, 1 unscored secret objective, or exhausting a technology-specialty planet. Six slices; one player may claim several (different costs). First claim grants the player's breakthrough. Claiming the last slice places the Thunder's Edge planet on the board (chosen by that player); whoever holds the most slices puts that many infantry there (tie: the final claimer chooses). On gaining a breakthrough, if the Fracture is not in play, roll a d10: 1 or 10 brings it in.

**TE, Mecatol Rex legendary ability** "The Galactic Council" (medium, [ATI], [TR]): exhaust at end of your turn and discard 1 secret objective to draw 1.

## 5. Status phase (high) [LRR 81]

1. **Score objectives**, in initiative order: each player up to 1 public and 1 secret. Public objectives require controlling every planet in your home system.
2. **Reveal** 1 public objective (speaker). All stage I before any stage II. If none is left to reveal, the game ends.
3. Each player draws 1 action card (initiative order).
4. Remove all command tokens from the board.
5. Each gains 2 command tokens and may redistribute all pools.
6. Ready all exhausted cards, including strategy and legendary ability cards.
7. Repair damaged units.
8. Return strategy cards. If the custodians token has been removed, go to agenda; otherwise start the next round.

Faction and technology effects change the counts in steps 3 and 5; let the app override them.

With 2 revealed at setup and 1 per round, the deck of 10 runs out at the status phase of round 9, unless effects reveal extra objectives.

## 6. Agenda phase

### Trigger (high) [LRR 27]
Before committing ground forces in an invasion of Mecatol Rex, the active player may spend 6 influence to remove the custodians token; they must then land at least one ground force. They gain 1 VP. The agenda phase applies from that same round on, permanently. Ground forces cannot land on Mecatol Rex while the token is there.

### Sequence (high) [LRR 8]
Two agendas, one after the other, then ready planets. For each:

1. Speaker draws and reads the top agenda (some are discarded and replaced when they have no legal target).
2. "When revealed" and "after revealed" abilities, including **riders** and other predictions, are played before any vote.
3. **Voting**: starts with the player to the speaker's left, clockwise; the speaker votes last.
4. Tally; the speaker resolves the winning outcome.
5. Prediction rewards resolve after the outcome (in speaker order, medium [TR]).

After both: every player readies their exhausted planets (not other cards; medium [TR]), then the next round begins.

### Voting rules (high) [LRR 8]
- Votes come from exhausting planets; each gives its full influence value. Trade goods cannot be spent on votes.
- A player backs one outcome per agenda, including any bonus votes. Abstaining is allowed.
- Outcomes are For/Against, or an elected player (self allowed), planet (must be controlled by someone), or other object the card names (law, strategy card, scored secret objective).
- Planets exhausted on the first agenda stay exhausted for the second.
- Tie, or no votes at all: the speaker chooses among the tied outcomes. This is not a vote, so it applies even if the speaker cannot vote.

### Laws and directives (high) [LRR 7]
- **Directive**: one-off effect, then discarded.
- **Law**: "For" or an election keeps it in play permanently (common area or a player's area, which makes that player its owner). "Against" resolves and discards it. A discarded law stops applying; VP already gained from a law are kept.

### Transactions here (high) [LRR 94]
During each agenda a player may make one transaction with each other player; neighbors not required.

### What TE changes (medium)
The TE rulebook text mentions no change to the agenda sequence or voting. TE-related details: space stations can be exhausted for votes but cannot be elected ([TR]); agenda effects from Keleres "Executive Order" referring to "this agenda phase" carry to the round's or next agenda phase ([TE]); *Hidden Agenda* event (above); *The Triad* relic and Deepwrought ocean cards ready with planets ([TR]). Deepwrought, Keleres, Argent, Nekro, Xxcha and others have faction exceptions; keep voting order and vote counts editable.

## 7. Speaker (high) [LRR 80]

- Random at setup.
- Changes mainly through Politics: its holder gives the token to anyone who is not the current speaker. Takes effect at once; other cards or faction effects can also move it (medium).
- If nobody takes Politics or uses it, the speaker stays; the token does not rotate.
- Speaker: picks first, reveals objectives and agendas, votes last, breaks vote ties.
- If eliminated, the token passes to the left.

## 8. Command tokens, trade goods, transactions (high) [LRR 20, 21, 93, 94]

- Pools: **tactic** (activate systems), **fleet** (limits non-fighter ships per system; token sits ship side up), **strategy** (pay for secondaries). Redistribution happens in status step 5, and by the old Warfare or new Warfare primary.
- A token due in a system that already has yours goes back to reinforcements instead.
- **Trade goods**: spend as 1 resource or 1 influence (not votes), or where an effect asks for them. No cap. Spendable at any time.
- **Commodities**: capped at the faction value; no use of their own; become trade goods when received from another player. Same physical token, other side.
- **Transactions**: on the active player's turn, that player may make one with each neighbor (any time in the turn, even mid-combat). Exchangeable: trade goods, commodities, relic fragments, and at most 1 promissory note each way. Not action cards (Hacan excepted) or relics. May be one-sided; cannot be undone. None in the strategy or status phases (medium [TR]).
- TE: space stations let their controllers transact with each other without being neighbors, and can be exhausted to turn commodities into trade goods (medium, [TE] layout was hard to read).

## 9. Victory and game end (high) [LRR 61, 98]

- The game ends **immediately** when a player reaches the target (10 or 14). VP cannot exceed it.
- If several would reach it at the same moment: earliest in initiative order; if no strategy cards are held (agenda or strategy phase), nearest the speaker going clockwise, speaker included.
- If an objective must be revealed and none remains: most VP wins; tie goes to the earliest in initiative order. (At status step 2 players still hold their cards.)
- Because status scoring runs in initiative order, an earlier player can win before a later one scores.
- VP can be lost (e.g. *Support for the Throne* returned). Each objective scores once per player. In action or agenda phase there is no count limit, but only one objective per combat.
- Other VP sources to allow for: custodians, Imperial, agendas, relics, promissory notes, TE legendary planet Styx.
- *Civilized Society* overrides the end rule (section 1).

## 10. Elimination (high) [LRR 33]

A player with no ground forces, no unit with PRODUCTION and no controlled planet is out: their components and promissory notes leave or return, speaker passes left. Their strategy cards return to the common area even if exhausted, the agenda and action cards they hold are discarded, and their secret objectives are shuffled back into the deck.

## Gaps

- No official LRR covering TE exists as far as found; an LRR newer than 2.0 could not be ruled out. Fantasy Flight's product page yielded no PDF links and the fandom wiki refused automated fetches.
- New TE Construction and Warfare wording not checked against the cards.
- Galactic events and the Galactic Council ability come from community data only.
- TE rulebook PDF extracts poorly; a TE rule shown only in diagrams could be missed.
- Agenda deck contents (which cards PoK/codex remove) and per-faction exceptions are not covered.
- Tactical action sub-steps are summarised only.
- Codex changes to components other than strategy cards are not covered.
