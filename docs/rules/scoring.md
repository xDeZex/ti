# Victory points: rules reference

Own wording throughout. Checked 2026-12-23. Covers base, Prophecy of Kings (PoK), codices and Thunder's Edge (TE).
Objective cards: [`objectives.json`](../../catalog/src/main/resources/catalog/objectives.json). Every other source: [`vp-sources.json`](../../catalog/src/main/resources/catalog/vp-sources.json) (ids used below).

Confidence tags: **[R]** read in an official rulebook (PoK Living Rules Reference 2.0 or TE rulebook); **[D]** from card data (AsyncTI4) and/or a fan wiki; **[C]** community ruling (tirules2), not official.

## Winning

- The target is 10 VP, or 14 if the table uses the other side of the track. The game ends the moment someone reaches it. A player cannot go above the target. [R]
- Simultaneous arrival: earliest in initiative order wins; with no strategy cards in hand, the player nearest the speaker clockwise (speaker included). [R]
- Objective deck runs out (a reveal is due and none is left): most VP wins, ties to the earliest in initiative order. [R]
- "Most" or "fewest" VP effects apply to everyone tied. [R]
- Simultaneous point changes: initiative order in the action phase, speaker order in the agenda phase. [C]
- TE alliance variant: 14-point track; an alliance wins when one partner has 14 and the other at least 10. A partner's planets do not count for your objectives or the Imperial point. [R]

## Objective setup and reveal

- 5 stage I and 5 stage II publics are placed face down; 2 stage I are turned up at setup. [R]
- Each status phase reveals one more, after scoring. No stage II until all stage I are up. [R]
- So rounds 1-3 reveal the other three stage I, rounds 4-8 the five stage II, and the round 9 status phase ends the game after its scoring step (unless extra cards or effects intervened). Derived from the two rules above.
- `incentive` adds an extra public from the unused cards. `neuraloop` can replace a newly revealed public with any objective.
- Each player is dealt 2 secrets and keeps 1. [R]

## Scoring objectives

- Stage I = 1 VP, stage II = 2 VP, secret = 1 VP. Each objective can be scored once per player; several players may score the same public. [R]
- **Status phase:** in initiative order, each player scores at most 1 public and 1 secret. The condition must hold (or the cost be paid) at that step. [R]
- **Action phase:** any number of objectives per turn, but only one during or after each combat. Space and ground combat in one tactical action are separate combats. Bombardment and space cannon are outside combat; anti-fighter barrage is inside. [R for the limit, C for the step classification]
- **Agenda phase:** no numeric limit; score when the condition is met. [R]
- **Home system:** publics require controlling every planet in your own home system, except for the Clan of Saar (Nomadic). Secrets do not. [R for publics, D for secrets]
  - Coexisting (TE) on your home planets still allows public scoring; Wild, Wild Galaxy with a planetless home system still allows it. [R for the latter, C/D for the former]

### Secret objective limits

- Max 3 secrets per player, scored and unscored together. Drawing a 4th means returning an unscored one and shuffling. [R]
- Relic **The Obsidian** (PoK, id `obsidian`): draw 1 secret on gaining it, and your limit becomes 4. [D]
- **Firmament faction (TE):** may also score secrets that other players have already scored. These give no VP (a plot card instead) and ignore both the limit and the per-round cap. They do count as scored objectives for unlocking the hero. The ability is gone once the faction turns into the Obsidian. [D: ability data, wiki FAQ]
- Otherwise a scored secret is out of reach for everyone else: there is one card of each. An eliminated player's secrets, scored or not, are shuffled back into the deck, so those can be scored again. [R]
- **Firmament commander:** planets in systems with your ships count as yours for scoring secrets. [D]
- `classified`: the chosen secret turns public and stops counting against its owner's 3. [C]
- **TE expedition:** one of its costs is discarding an unscored secret. [R] TE Mecatol Rex's legendary ability (The Galactic Council) can trade one secret for a new draw at the end of your turn. [D]
- Ways to get more secrets: Imperial primary (without Mecatol) or secondary [R]; agendas Archived Secret and Search Warrant, action card Impersonation, exploration Derelict Vessel, the `obsidian` relic [D].
- TE action card Black Market Dealings lets unscored secrets change hands. [D]

## Mecatol Rex

- **Custodians** (`custodians`): before committing ground forces to Mecatol Rex, pay 6 influence and then land at least one. +1 VP, once per game. The agenda phase exists from that round on. Until removed nobody can land. [R]
- **Imperial primary** (`imperial`, initiative 8): first score 1 public you qualify for (needs your home system, does not use up your status-phase public), then +1 VP if you control Mecatol Rex, otherwise draw a secret. The choice is not free: controlling Mecatol Rex means you take the point. [R, C]
  - The Mecatol point does not require your home system. Coexisting on Mecatol Rex is not control for it. [C]
- TE's Mecatol Rex tile is also a legendary planet, which matters for legendary-planet objectives and the `shard` relic. [R]

## Other ways to gain or lose VP

| id | Source | VP | Notes |
|---|---|---|---|
| `sftt` | Support for the Throne | +1 / -1 | Held faceup from another player. Lost when you activate a system with their units, or they are eliminated |
| `imp_rider` | Imperial Rider | +1 | Correct agenda prediction |
| `mutiny` | Mutiny | +1 / -1 | Only those who voted For are affected |
| `seed_empire` | Seed of an Empire | +1 | Leaders (For) or trailers (Against) |
| `censure` | Political Censure | +1 / -1 | Lost if the card moves away from you or the law leaves play |
| `shard` | Shard of the Throne relic | +1 / -1 | Follows the card; taken by capturing your legendary or home planet |
| `emphidia` | Crown of Emphidia relic | +1 | End of status phase with the Tomb of Emphidia; purged |
| `bookoflatvinia` | Book of Latvinia | +1 | All four specialty types; purged |
| `thesilverflame` | The Silver Flame (TE) | +1 | Die roll of 10, else home system purged and no more publics |
| `styx` | Styx legendary ability (TE) | +1 / -1 | Follows control of Styx |

Base-game law agendas removed when playing with PoK [C, confirmed by the PoK agenda deck list in data]: `holy_planet_of_ixth`, `shard_of_the_throne_law`, `crown_of_emphidia_law` (each +1 and transferable).

A point gained from a law stays if the law is later discarded. [R] If `shard_of_the_throne_law`, `holy_planet_of_ixth` or `crown_of_emphidia_law` is re-elected via Miscount Disclosed, the old holder keeps the point and the new one gains one. [C]

### Factions, promissory notes, breakthroughs, plots

No official faction ability, promissory note, leader, breakthrough or plot card was found that awards VP directly (text search of the official entries in the data). Indirect ones: the Firmament items above, and the generic cards in the table.

### TE expedition, breakthroughs, The Fracture

The expedition, placing Thunder's Edge and gaining breakthroughs give no VP. [R] In The Fracture only Styx carries a point. A player who coexists on Styx does not get it. [D] Space stations are not planets and do not count for objectives. [R]

### Optional galactic events (TE)

Only when in play [D]: `ge_total_war`, `ge_monuments`, `ge_zealous_orthodoxy` add VP sources; `ge_civilized_society` reveals all publics at setup, lifts the public limit and moves the game end to the end of the status phase.

## How VP can be lost or moved

- Losable: `sftt`, `censure`, `shard`, `styx`, Mutiny (Against wins), the three removed laws, monuments.
- Permanent: objectives, custodians, Imperial, Imperial Rider, Seed of an Empire, one-shot relics.
- No rule found for going below 0 VP. An app should clamp at 0 and treat that as an assumption (unverified, from memory of the track starting at 0).

## Notes for the app

- Model VP as a ledger of events (source id, player, +/-, round) so losses and transfers can be undone and audited.
- Store the target (10/14), the active expansions and the active galactic events per game.
- Scored-objective count matters beyond VP: many faction heroes unlock at 3. [D]

## Sources

- LRR 2.0: https://images-cdn.fantasyflightgames.com/filer_public/51/55/51552c7f-c05c-445b-84bf-4b073456d008/ti10_pok_living_rules_reference_20_web.pdf
- TE rulebook: https://images-cdn.fantasyflightgames.com/filer_public/ca/e7/cae7706f-cdb5-4ee1-a20c-7f76a13d135c/te_rulebook_web.pdf
- https://github.com/AsyncTI4/TI4_map_generator_bot
- https://twilight-imperium.fandom.com/wiki/Objectives , /Analysis_of_Point_Sources , /The_Firmament_/_The_Obsidian , /Twilight%27s_Fall
- https://tirules2.com/R_objective_cards , /C_objectives , /C_agendas , /R_victory_points , /R_imperial , /R_status_phase (community; tirules.com itself is on hiatus)

## Gaps

- No post-TE Living Rules Reference was found or read; core rules come from the PoK LRR 2.0 plus the TE rulebook. Any later official FAQ or errata is unchecked.
- tirules2 and the wiki are community sources; its older rulings cite PoK-era FAQs.
- Codex rulebooks (including the Codex IV scenario) were not read; codex cards come from the data repo and wiki.
- Twilight's Fall has its own rulebook, not read. Its VP differences are not covered.
- The Silver Flame outcome for the Saar, and Valefar Assimilator with Adapt New Strategies, rest on community rulings.
