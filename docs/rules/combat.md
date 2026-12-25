# Combat reference (TI4 base + Prophecy of Kings + codices + Thunder's Edge)

Data: [`units.json`](../../catalog/src/main/resources/catalog/units.json), [`combat-modifiers.json`](../../catalog/src/main/resources/catalog/combat-modifiers.json). All wording here is our own. Compiled 2026-12-23.

Confidence tags: **[R]** official rules (LRR 2.0 or Thunder's Edge rulebook), **[F]** community FAQ, **[C]** card data (AsyncTI4) or behaviour of other calculators, **[I]** our interpretation, to be verified.

## 1. Dice

- All rolls use a ten-sided die; the "0" face counts as 10. [R]
- A die hits if its result is at least the unit's value. Several burst icons mean that many dice. [R]
- Modifiers change the **result**, not the unit's value. "+1" is the same as lowering the threshold by one for hit counting, but not for effects that read the **natural** face (Jol-Nar flagship, Strike Wing Alpha II). Keep natural and modified results separately. [R]/[I]
- Modifiers add together. Do not clamp the result to 1..10; a unit may be unable to miss or unable to hit. The rules give no "natural 10 always hits" or "natural 1 always misses". [I: absence of a rule]
- Three separate roll families. An effect on one does not apply to the others unless it says so:
  1. **Combat rolls** (space and ground combat).
  2. **Unit ability rolls**: anti-fighter barrage (AFB), space cannon, bombardment. Combat-roll modifiers and rerolls never apply. [R]
  3. Other die rolls (Courageous to the End, gravity rift, infantry revival, Ambush).
- Rerolls happen straight after rolling, before anything else is resolved. The new result replaces the old. One ability cannot reroll the same die twice; different abilities can each reroll it. [R]
- Within a round of space combat the attacker makes all rolls (and rerolls) first, then the defender. For ground combat no order is given; we use the same [I]. This matters for War Funding, which rerolls the opponent's dice. [R]
- A player rolls dice grouped by combat value, lowest number first. Which unit a die belongs to matters (Thalnos, Jol-Nar flagship, unit-specific modifiers). [R]

### Per-die order of operations (recommended)
1. Decide dice count: printed dice, then extra dice (agents, galvanize, Argent, Plasma Scoring, Naaz flagship, Winnu flagship).
2. Roll.
3. Rerolls (Fire Team, Munitions, War Funding, Jol-Nar commander, Scramble, Thalnos).
4. Result modifiers (printed, round effects, per-die effects such as Hacan flagship and Heart of Ixth).
5. Count hits; add extra hits (natural 9/10 effects); double or triple (X-89 ΩΩ, Conventions Abandoned). Valkyrie Particle Weave adds its hit after the other side has rolled, so we do not double it [I].
6. On-roll side effects (Strike Wing Alpha II, Raid Formation).
7. Restrictions on assignment, then cancellation, then assignment.

## 2. Attacker, defender, timing

- The active player is the attacker. [R] The Mahact hero's forced combat: the moved ships attack. [F]
- "Before combat" effects come immediately before the AFB step. In round one, "start of combat" and "start of combat round" share a window; in the last round, "end of combat" and "end of round" share one. [R]
- We place start-of-space-combat effects (Assault Cannon, Ambush, Dimensional Splicer, Impulse Core, Mentak hero) **before AFB**, as ti4calc does. [C][I]
- When several players have abilities in the same window during the action phase, they take turns resolving one each, in initiative order starting with the active player, until all are done. In the strategy and agenda phases the order is clockwise from the speaker. [R]
- "Start of combat" abilities (non-agent) are usable only by participants. [F]

## 3. Space cannon offence (movement, step 2)

1. After ships have moved (even if none did), every player with eligible units may fire, active player first, then clockwise. [R]
2. Eligible: space cannon units in the active system; with deep range (PDS II, Hel-Titan II, Xxcha flagship and mech, Lightrail Ordnance docks), also from adjacent systems. [R]
3. Non-active players can only target the active player. The active player picks a player with ships there. [R]
4. Roll, reroll (unit ability effects only), apply modifiers (Antimass Deflectors -1, Plasma Scoring +1 die).
5. Before assignment: Graviton Laser System (exhaust before firing) forces non-fighters; Maneuvering Jets cancels 1; Sustain Damage may cancel.
6. The target chooses which own ships are destroyed. [R]
- Ships destroyed here take their excess cargo with them (capacity check, section 8).
- Experimental Battlestation and Argent/Titans-style effects sit in this window. Battlestation only targets the active player's ships, and only if ships actually moved in. [F/LRR FAQ]
- Saar Floating Factory is not a ship and cannot be hit. [F]

## 4. Space combat

Happens if two players have ships in the active system. Ground forces and structures do not take part (exceptions: Nekro flagship, Naaz mechs in space, Nomad mech sustain).

**Before round 1:** start-of-combat effects (section 2). Check whether either side has no ships left.

Each round:
1. **AFB (round 1 only).** Both sides roll simultaneously. Each hit destroys one opposing fighter; surplus hits are wasted (except Argent Raid Formation, which damages sustain ships, and Waylay, which lets hits go to any ship). The step happens even with no fighters. Sustain Damage cannot absorb a normal AFB hit. Combat ends at once if a side has no ships. [R]
2. **Announce retreats.** Defender first. If the defender announces, the attacker may not this round. Needs an eligible destination. Rout (defender) forces the attacker to announce; Intercept cancels an announcement; Skilled Retreat (start of round) ends the combat as a draw and is not a retreat. [R]
3. **Roll dice.** Attacker then defender. [R]
4. **Assign hits.** Each player cancels (Sustain Damage, Shields Holding, Titans agent, Nomad mech) then destroys own ships, one per remaining hit. Restrictions: "non-fighter if able" (L1Z1X flagship, Graviton, Impulse Core). The Yin Devotion hit and similar are assigned by the producer. Think of both sides' assignment as simultaneous. [R]/[I]
   - After assigning: Duranium Armor repairs one unit that did not sustain this round. [C]
   - Direct Hit answers a Sustain Damage use immediately. [R]
5. **Retreat.** A declared retreat happens now, unless the opponent has no ships (combat just ends). All ships with a move value go to one adjacent system with own units or a controlled planet and no enemy ships (Dark Energy Tap relaxes the first part). Fighters and ground forces that cannot move or be carried are removed. Place a command token there. [R]

**End of round** effects: Devotion, Exotrireme II self-destruct, firmament repair. **Start of round** effects: Letnev flagship repair, Morale Boost, agents, Emergency Repairs (start or end).

**End of combat:** one side or neither has ships. Survivor wins; both gone is a draw. The winner then removes fighters and ground forces above capacity. [R]

**Stalemate:** if neither side can ever win, the attacker must retreat; if it cannot, its participating units are destroyed. [R: LRR FAQ] The calculator needs this as a termination rule.

## 5. Invasion

Only the active player invades, and only after winning or skipping space combat.

1. **Start of invasion:** Bunker (-4 bombardment), Disable, Blitz.
2. **Bombardment.** The attacker assigns each bombarding unit to a planet before rolling. The planet's owner chooses which ground forces die. Surplus hits are lost. [R]
3. **Commit ground forces** (to any planets in the system, including defended ones). Parley, Ghost Squad, Ragh's Call act here. The Custodians token on Mecatol Rex costs 6 influence. [R]
4. **Space cannon defence.** Space cannon units **on the invaded planet** fire, with or without ground forces beside them, at the committed forces. No adjacent-system fire. L4 Disruptors prevents it. Attacker chooses the order of planets. Sustain can absorb. [R]
5. **Ground combat**, one planet at a time in the attacker's chosen order.
   - Start of combat: Magen ΩΩ hit, Indoctrination, Greyfire, Sol commander, Tekklar.
   - Each round: start-of-round effects (Sol agent, Morale Boost, Dunlain deploy, Proxima, Supercharge); both roll; rerolls (Fire Team); Valkyrie Particle Weave; assign hits (Sustain, then destroy own ground forces); Duranium.
   - End of round: Harrow (attacker's ships bombard again), Alarum reinforcements.
   - There is **no retreat**. Repeat until at most one side has ground forces. Both gone = draw, defender keeps the planet. [R] What happens when neither side can ever win is not said for the ground; the stalemate rule is for space.
6. **Establish control.** Attacker takes each planet where its ground forces remain; enemy structures are destroyed (Titans PDS included if not already dead). Fighters committed via the Naalu flagship return to space and do not count. [R]

### Bombardment and Planetary Shield
- A planet with a Planetary Shield unit cannot be bombarded. [R]
- War Sun (all versions) and Letnev flagship in the system remove the shield of other players' units. L1Z1X commander ignores it. Disable removes it from PDS. [R]/[C]
- X-89 is not bombardment and is not stopped by shields (older versions). [R]
- Shield also blocks Harrow. [R] Whoever may use it chooses each round, as with any bombardment.
- Harrow is attacker only; it does not let the L1Z1X bombard when defending. [F]

## 6. Sustain Damage

- Used just before assigning hits: each use cancels one hit (two with Non-Euclidean Shielding) and leaves the unit damaged. A damaged unit fights normally. [R]
- The N'orr mech's hit joins the other hits of that roll [F], and cancelling is an ability, so the attacker sustains first [I]. Non-Euclidean Shielding cancels any two hits that are there, but none that comes later [F]. So a Letnev defender's one sustain cancels a rolled hit together with one that an attacking N'orr mech throws back; a Letnev attacker has sustained before the defending mech throws one back, and takes that by itself. No official answer names the two together, so this is a **house reading**: a table that rules otherwise goes by its own.
- Works against any hit the unit could receive (combat, space cannon, bombardment on mechs). Not against AFB (ineligible), nor against "destroy" effects (Assault Cannon, Courageous, Yin flagship). [R]
- Disabled by Mentak flagship (enemy ships) and Mentak mech (enemy ground forces on the planet), by entropic scar, and by the war sun agenda for war suns.
- Damage persists between steps (space cannon damage carries into combat) until repaired. A calculator should allow pre-damaged units as input.

## 7. Where each rule lives (anomalies and variants)

| Feature | Combat effect |
|---|---|
| Nebula | Defender's ships +1 to combat rolls [R]; +3 under Cosmic Phenomenae [C] |
| Asteroid field | None (movement only); under Cosmic Phenomenae fighters without a move value sit out the combat [C] |
| Supernova | None (movement/production) |
| Gravity rift | Ships moving out of or through it roll one die each, removed on 1-3 [R]. This covers the move into the battle and also a retreat out of it [I] |
| Entropic scar (TE) | No unit abilities by or against units inside: no Sustain, AFB, space cannon, bombardment, planetary shield, deploy, production. Printed text abilities still work [R] |
| Coexistence (TE) | Arriving units do not force combat; coexisting units can be bombarded, per player; combat against them is optional and separate [R] |
| Neutral units (TE) | Fight as "another player" with no decisions; they use unit abilities automatically. Hits go in reference-card order, lowest entry first: infantry/PDS/mech/fighter, destroyer, cruiser, carrier, dreadnought, war sun, flagship [R]. The exact order among fighter, mech, PDS and infantry is a card-layout reading [I] |
| Breach (TE) | With the Rebellion flagship in an active-breach system, other players in breach systems lose unit abilities [C] |

## 8. Capacity and fleet limits

- Space-area fighters and ground forces must fit in the total capacity of own ships there; excess is removed. [R]
- **During combat** this is not enforced; the check happens when the combat ends. So fighters survive their carrier until then. [R: LRR capacity rule]
- Space docks give 3 free fighter slots (Cabal dimensional tear 6 or 12). The Saar Floating Factory has instead a capacity of its own, 4 (I) or 5 (II), which also carries ground forces. [C]
- Non-fighter ships per system may not exceed the fleet pool [R] (Letnev +2; capped at 4 under Fleet Regulations; Mahact's captured tokens count; Letnev hero lifts it for a round).
- Fighter II: each fighter beyond capacity counts as a ship against fleet; Naalu Hybrid Crystal Fighter II counts as half. Infantry that fight as ships (Alastor) do not count. [C]/[F]
- Plastic limits per colour are in `units.json` (`reinforcementLimit`, from the LRR component list); fighters and infantry can be extended with tokens. Reinforcement limits matter for Mentak hero, Yin agent and Keleres hero.
- Argent mechs can ride free.

## 9. Calculator implementation pitfalls

**Timing**
- Model combat as an explicit state machine with named windows (the `window` field in the modifiers file). Most bugs are ordering bugs.
- Pre-combat removals change later dice: Assault Cannon needs 3 non-fighter ships at that moment; Ambush ships must exist; Winnu dice count is read **at each roll**.
- Capacity is checked at the end, not after each hit.
- Hits within a step are simultaneous: a unit destroyed this round still rolled. Two-sided annihilation is a draw.
- AFB only in round 1. Do not rerun it for reinforcements arriving later.
- Retreat means the win probability is not simply "destroy everything"; let the user set a retreat policy (never, after round N, when odds fall).

**Hit assignment is a player decision**
- Provide a priority order per side, editable. A sensible default: use sustain first on the most valuable ships, then lose fighters/destroyers, keep flagship and war sun. With Direct Hit in play, sustaining is risky. With Raid Formation, Courageous, Yin flagship or Thalnos, order changes outcomes.
- Restricted hits ("non-fighter if able") must be assigned before unrestricted hits, or the defender's optimal choice is computed wrongly.
- "Opponent chooses" versus "owner chooses" differs per effect (Devotion after errata is the producer's choice; Ambush, Impulse Core, Assault Cannon are the victim's choice).

**Faction special cases**
| Faction / item | Pitfall |
|---|---|
| L1Z1X | Flagship restriction covers flagship **and dreadnought** hits, space only. Harrow repeats bombardment every ground round, including shield checks, Plasma Scoring, X-89. Mech bombards only when not fighting. Dreadnought bombard 5 to 4 with upgrade. |
| Sardakk N'orr | +1 on all combat rolls, plus +1 more from the flagship on **other** ships. No effect on AFB/bombardment/space cannon. Exotrireme II trades itself for 2 ships after a round. Valkyrie Particle Weave fires even if the triggering hits are cancelled [F]; the mech's sustain hit is immediate. |
| Winnu | Flagship dice = opposing non-fighter ships, hit on 7, can be 0. Commander +2 applies once even if several conditions hold [F]. |
| Titans of Ul | Hel-Titan is a ground force and structure: rolls combat, can sustain, shields the planet, fires space cannon. Saturn Engine II sustains. Agent cancels one hit. |
| Argent | Flagship blocks space cannon against Argent ships in the system. Raid Formation damages (not "uses sustain") so no Direct Hit. Alpha II's 9/10 kills space-area infantry before cancellation [F]. Commander/Ambuscade add one die to one unit. |
| Jol-Nar | Fragile is -1 on combat rolls only. Flagship extra hits read the natural die, so Fragile does not remove them even if the 9 misses. Mech cancels Fragile for infantry on that planet only. Commander rerolls unit ability dice. |
| Naalu | Fighters hit on 8 (7 upgraded). Flagship lets fighters invade; they die to ground hits, do not take planets alone. Current mech (TE codex) has no combat effect; older versions did. |
| Yin | Flagship death destroys all ships on both sides (draw). Devotion happens after each round; Indoctrination and Greyfire replace units before round 1. Agent revives 2 units mid-combat. |
| Mentak | Flagship/mech disable enemy sustain. Ambush before AFB. Hero rebuilds destroyed enemy ships. |
| Letnev | NES cancels 2 per sustain; flagship repairs each space round; Munitions/War Funding rerolls should be chosen per die (reroll misses, and opponent's hits). |
| Nekro | Can copy technologies (and mid-combat via Singularity); with breakthrough the flagship takes other flagship text. Allow manual overrides of any unit's abilities. Mech +2 needs an X/Y token on an opponent tech. |
| Naaz-Rokha | Mech flips: ground side 6x2 with sustain, space side 8x2 without. Flagship gives +1 die to both. Eidolon Maximum: 4x4, both ship and ground force, immune to unit-ability hits. |
| Nomad | Flagship has AFB; Cavalry gives its stats to another player's ship. Thundarian agent re-runs the whole roll step. |
| Last Bastion | Galvanize is per unit: +1 die on combat and unit ability rolls. Track it on individual units. |
| Ral Nel | Structures in the space area cannot use abilities themselves; Linkships use them. |
| Neutral | Different stats from player units (for example cruiser 6). |

**General**
- Model effects per **unit instance**, not per type (damage, galvanize, once-per-combat choices).
- Separate "destroy", "hit", "remove", "capture": only hits can be cancelled; only destroy triggers on-destroy effects; removal does not. [R]
- "Ship" and "ground force" are roles that can overlap (Alastor, Eidolon Maximum, Hel-Titan, Naalu fighters).
- Offer exact probability (Markov chain over unit states) only for plain fleets; use Monte Carlo once choices and triggers exist. Inject the random source so tests are deterministic.
- Modifier ownership is not fixed to a faction (Alliance, Mahact Imperia, Nekro, promissory notes, relics).
- Store card versions: superseded items have `current: false`.

## 10. Other open-source calculators

| Project | Licence | Notes |
|---|---|---|
| [pgsandstrom/ti4calc](https://github.com/pgsandstrom/ti4calc) (ti4battle.com) | **No licence file** (all rights reserved): read for behaviour, do not copy code | TypeScript Monte Carlo; includes TE factions; retreat is a TODO in its battle loop |
| [scottmk/ti4-reference](https://github.com/scottmk/ti4-reference) | CC BY 4.0 (repository); card text is still FFG's | Reference site, not a calculator |
| [AsyncTI4 bot](https://github.com/AsyncTI4/TI4_map_generator_bot) | Unlicense, for software and tooling only, not art; see [expansions.md](expansions.md) | Has combat modifier data |
| [yjmrobert/tirules](https://github.com/yjmrobert/tirules) | GPL-3.0 | Rules reference |

## 11. Sources

- LRR 2.0 (PoK): https://images-cdn.fantasyflightgames.com/filer_public/51/55/51552c7f-c05c-445b-84bf-4b073456d008/ti10_pok_living_rules_reference_20_web.pdf
- Thunder's Edge rulebook: https://images-cdn.fantasyflightgames.com/filer_public/ca/e7/cae7706f-cdb5-4ee1-a20c-7f76a13d135c/te_rulebook_web.pdf
- Community FAQ (unofficial, PoK era, predates TE): https://docs.google.com/document/d/1_93kw7KkzvAXoQAxRioxo7iAt-Ar6BMIxdNf4Lv25rI
- https://ti4rules.com/rules/ and https://ti4rules.com/rules/thunders-edge/ (fan site)
- https://www.tirules.com/ is on hiatus and was not usable.

## 12. Gaps

- No post-TE Living Rules Reference was found (one fan site says none is published); interactions between TE and older rules rest on the TE rulebook only.
- The fandom wiki refused the request (HTTP 403); it was not used.
- Card effects were not compared one by one with FFG card scans or codex PDFs.
- Timing items tagged [I] above need confirmation.
- Twilight's Fall is not covered.
- Galactic events other than the three with combat effects, and The Fracture's board rules, are not covered.
