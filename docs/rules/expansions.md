# Twilight Imperium 4th edition: content, expansions and legal

Researched 2026-12-23. All wording is ours; no card or rulebook text is copied. Names and numbers are facts from the cited sources.

> **Read section 3.1 first.** Fantasy Flight's published fan-content guidelines say **no software apps** may use their intellectual property, even non-commercial ones that follow every other rule.

Confidence: **High** = read in an official FFG document. **Medium** = community data or a secondary source. **Low** = inference or unconfirmed.

Source keys:
- CDN = `https://cdn.svc.asmodee.net/production-fantasyflightgames/uploads/2026/08/` (the "2026/08" is the upload path, not the publication date)
- TE-RB = CDN `te_rulebook_web.pdf`
- TF-RB = CDN `te_twilights_fall_rulebook_web.pdf`
- LRR = CDN `ti10_pok_living_rules_reference_20_web.pdf`
- ASYNC = https://github.com/AsyncTI4/TI4_map_generator_bot, commit `c4201ed` (2026-12-22), under `src/main/resources/data/`

## 1. Releases

| Release | Date | Adds | Replaces / removes | Confidence |
|---|---|---|---|---|
| Base game (4th ed.) | Aug 2017 (Gen Con) | 17 factions, 3–6 players, 51 system tiles, agendas, action cards, objectives, technology | n/a | High for content, Medium for date |
| Codex I "Ordinian" (free print-and-play) | 2020, about April–May | Action cards (20 physical cards, 17 names); a scenario | Omega (Ω) versions of 3 faction techs (Wormhole Generator, Magmus Reactor, Yin Spinner), Magen Defense Grid, X-89 Bacterial Weapon, 5 promissory notes (War Funding, Greyfire Mutagen, Stymie, Acquiescence, Cybernetic Enhancements); Diplomacy card erratum | High content, Medium date |
| Prophecy of Kings (PoK) | Nov 2020 | 7 factions, 40 system/hyperlane tiles, up to 8 players, leaders, mechs, exploration and relic fragments, relics, legendary planets, more action cards, agendas, objectives, technologies, promissory notes | Removes 13 base agendas and adds 13 (ASYNC deck diff). The base action, objective and technology decks are only added to | High content, Medium date and removals |
| Codex II "Affinity" | 2021, about April | Faction and Alliance reference cards; relics JR-XS455-O, Dynamis Core, Nano-Forge; Alliance (team) variant; community maps | — | High |
| Codex III "Vigil" | 2022, about April | Council Keleres faction; 6 exploration cards | Revised Xxcha hero; Yin agent, commander and hero; Naalu agent, commander and mech; 3 secret objectives | High |
| Codex IV "Liberation" | June 2025 | Relics Circlet of the Void, Book of Latvinia, Neuraloop; 4 galactic events (Minor Factions, Total War, Age of Commerce, Age of Exploration); Liberation of Ordinian scenario; an RPG adventure | — | High |
| "Codex 4.5" technology update | June 2025 | — | Newer (ΩΩ) versions of Magen Defense Grid and X-89 | High |
| Thunder's Edge (TE) | 24 Oct 2025 | See section 2; includes all Codex gameplay content in revised form; Twilight's Fall mode | Revised Construction and Warfare cards, new Mecatol Rex tile, component swaps | High |

**Later releases:** none found. FFG's TI4 news category has nothing after the TE release post (24 Oct 2025), and web searches found no 2026 expansion, codex or announcement. (Medium: absence of evidence.)

**Living Rules Reference (LRR):** latest is **v2.0, dated 22 Sep 2020** (PoK era). It does **not** cover TE; TE rules live in TE-RB (which also overrides some older rulings). FFG's product pages still link v2.0. The fan site tirules2.com says the same (checked there Nov 2026). (High that v2.0 is the newest linked; Medium that no other exists.)

**Errata in LRR v2.0** (affected components; an app's data should hold the corrected behaviour): Bribery, Devotion (Yin), Diplomacy, Direct Hit, Harrow (L1Z1X), Hegemonic Trade Policy (Winnu), Hyper Metabolism, Matriarch (Naalu), Political Favor (Xxcha), Unstable Planet, Veto. Codex I/III/4.5 then supersede some components further. (High)

**TE-era official errata or FAQ:** no separate FFG document found. TE-RB has a "Clarifications" section (High). Community rulings: https://ti4rules.com/rules/thunders-edge/ and https://tirules2.com/ (Medium).

Sources: TE-RB, LRR, CDN `codex_45_technology_card_updates.pdf`, `ti_codex_1_rules_compressed.pdf`, `ti_codex_ii_rules_web.pdf`, `ti_codex_volume_3_vigil_v2_1-compressed.pdf`, `ti_codex_4_rules.pdf`; https://www.fantasyflightgames.com/product/prophecy-of-kings/ ; https://www.fantasyflightgames.com/product/thunders-edge/ ; https://www.fantasyflightgames.com/category/twilight-imperium-fourth-edition/ ; https://en.wikipedia.org/wiki/Twilight_Imperium (base and PoK dates); ASYNC `decks/`.

## 2. Thunder's Edge: what an app must model

Sources unless marked: TE-RB (High). Names and lists from ASYNC (Medium).

### 2.1 Factions
TE adds six faction choices by the box's count: five new ones plus the Council Keleres (formerly Codex III).

| Faction | Commodities | Tracking an app needs |
|---|---|---|
| Last Bastion | 1 | Galvanize tokens (8), Helios tokens/cards |
| The Deepwrought Scholarate | 3 | Ocean cards (5), coexisting units |
| The Firmament / The Obsidian | 3 | **Two-sided faction**: it can flip to Obsidian mid-game, changing abilities, techs, leaders, breakthrough and home system. Plot cards (5) are hidden information. Puppeted players |
| The Crimson Rebellion | 2 | Breach tokens (7, active/inactive), Sever, detached home system behind The Sorrow |
| The Ral Nel Consortium | 4 | Structures carried by ships |
| Council Keleres | from Codex III | Takes one of three variants with an unused faction's home system |

Totals: 17 base + 7 PoK + Keleres + 5 new = **30 factions** (Obsidian is the flip side, not a 31st). Model faction state as able to change during a game.

Other faction components from TE: Embers of Muaat get an Avernus planet token, Nekro gets "Z" assimilator tokens and Helios pieces, Empyrean gets void tether tokens.

### 2.2 Breakthroughs and synergy
- One faction-specific card per faction, including all base and PoK factions (ASYNC has 31 entries, counting both Firmament and Obsidian).
- Usually first gained by claiming your first expedition slice; other effects can also grant it (for example the Thunder's Edge legendary ability).
- Most give **synergy** between two technology colours: for research prerequisites and technology objectives, a tech or specialty of one colour may count as the other, never both at once. Nekro's has no synergy.
- App model: `breakthrough: owned?` per player, plus a synergy colour pair that the tech and objective calculators apply as a choice.
- Whenever a breakthrough is gained and the Fracture is not yet out, a d10 is rolled; **1 or 10** brings it in.

### 2.3 Thunder's Edge expedition
- When a turn ends, its player may claim one unclaimed slice of six by paying its cost. Costs: 5 resources; 5 influence; 3 trade goods; 2 action cards; 1 unscored secret objective; exhaust 1 technology-specialty planet.
- Each slice is claimed once; a player may take several over the game.
- When all six are claimed, the last claimant places the planet Thunder's Edge in a system without a planet, supernova or printed wormhole (never in the Fracture). The player with most slices places that many infantry there; ties are picked by the last claimant.
- App model: six slots with owner, completion state, planet location.
- Thunder's Edge is legendary. FFG's announcement describes 5 resources and an ability that grants your breakthrough if missing and an extra end-of-turn action once per round. Influence 1 (ASYNC `planets/thundersedge.json`). (https://www.fantasyflightgames.com/thunders-edge-announcement/)

### 2.4 The Fracture
- Three extra system tiles placed off one edge of the board (position depends on player count), guarded by neutral units; not adjacent to what they touch.
- Reached through **ingress tokens**: an ingress system is adjacent to every egress system in the Fracture, but ingresses are not adjacent to each other, nor egresses to each other.
- Ingress placement: from a breakthrough roll, the roller places up to 3 per synergy colour in systems with matching specialties (max 6, one per system). Otherwise (other abilities, or a breakthrough without synergy) one per specialty colour, up to 4. Then one more in the Thunder's Edge system, or Mecatol Rex if the expedition is unfinished.
- Every Fracture planet has a relic icon. **Styx** is legendary and worth 1 VP while held, so VP tracking needs a revocable point.

### 2.5 Neutral units
Non-player pieces with their own stat card; another player rolls for them; the speaker makes any forced decision. They use unit abilities but take no turns. A combat calculator needs a "neutral" side.

### 2.6 Space stations
Systems with a station instead of, or beside, planets. Control comes from being the only player with ships there and persists after leaving. Each has a planet-like card (spend resources/influence) but is not a planet: no units or structures on it, no voting, no objectives. Each station adds 1 to commodity value, lets station holders trade with each other without being neighbours, and can be exhausted to turn commodities into trade goods. With PoK, a station-only system gets a frontier token.

App impact: commodity limit is derived state; transaction eligibility has a new rule.

### 2.7 Entropic scars and other map rules
- **Entropic scar** (new anomaly): unit abilities do not work by or against units inside; wormholes cannot be placed there; as the status phase opens, ships here let their owner buy a faction tech for 1 strategy-pool token.
- **Dual-trait planets** count as both traits; with PoK, explore from either one deck.
- **Dual-specialty planets** can satisfy either or both prerequisites.
- **Coexist**: several players' ground units share a planet without combat; one controls it, the coexisting player counts it only for objectives. Planet state must allow a controller plus other occupants.
- **Gravity rift change**: the movement bonus applies once per rift per ship.
- TE system tiles are numbered 92–128.

### 2.8 Relics
TE relic cards (7 new; the box also holds the 3 Codex IV relics as relic cards and the 3 Codex II relics among its codex cards):

| Relic | Effect, in short |
|---|---|
| Heart of Ixth | Exhaust to shift a die result by 1 |
| Lightrail Ordnance | Space docks get space cannon that reaches adjacent systems |
| Metali Void Armaments | Grants an anti-fighter barrage |
| Metali Void Shielding | One non-fighter ship may sustain damage |
| The Quantumcore | Gain your breakthrough; synergy across all colours |
| The Silver Flame | One-shot d10 gamble: a 10 gives 1 VP, else you lose your home system and public objective scoring; can be traded |
| The Triad | Acts as a spendable planet card that grows with fragment variety |

Relic deck size: 13 with base+TE, 23 with PoK+TE (ASYNC lists 10 with base+TE, without the Codex II three). Relics are used even without PoK.

### 2.9 Galactic events
Optional setup modifiers: chosen or drawn after the speaker is determined; several may be combined. 20 cards. Model them as composable rule modifiers, because several change scoring, setup, voting or unit rules.

| Event | Gist |
|---|---|
| Age of Commerce | Trade without adjacency, no commodity cap, technology can be shared |
| Age of Exploration | Relics need fewer fragments; new tiles can be discovered |
| Age of Fighters | Everyone starts with upgraded fighters; lost non-fighters are gone for good |
| Advent of the War Sun | Everyone starts with War Sun (Muaat compensated) |
| Call of the Void | Bonuses for moving into the Fracture |
| Civilized Society | All public objectives open from the start; **different end-game and tiebreak** |
| Conventions of War Abandoned | Much deadlier bombardment; planets can be purged; new elimination rule |
| Cosmic Phenomenae | Every anomaly behaves differently |
| Cultural Exchange Program (needs PoK) | Leaders are redistributed at random |
| Dangerous Wilds | Neutral defenders on hazardous planets; tech reward for taking them |
| Hidden Agenda | Secret voting, table silence in agenda phase |
| Mercenaries for Hire | Buy unused factions' alliance abilities |
| Minor Factions | Unused factions' home systems on the map, grant alliance cards |
| Monuments to the Ages | Buildable monuments that accumulate VP |
| Rapid Mobilization | Accelerated start, Fracture in play |
| Stellar Atomics | One-use planet wipe per player, costs agenda participation |
| Total War | Destroying units yields commodities convertible to VP |
| Weird Wormholes | Ships may mutate when using wormholes |
| Wild, Wild Galaxy | Buffed action cards |
| Zealous Orthodoxy | First to 2 secrets: +1 VP and their alliance ability goes to everyone |

(ASYNC `galactic_events/te_galactic_events.json`.) Without TE, only the four Codex IV events are used (Minor Factions, Total War, Age of Commerce, and with PoK Age of Exploration). Cultural Exchange Program is removed without PoK. Age of Exploration and Wild, Wild Galaxy may be played without PoK, ignoring PoK parts.

### 2.10 Changed strategy cards
Initiative numbers are unchanged. (ASYNC `strategy_cards/te.json`, checked against `pok.json`; Medium.)
- **Construction (4)**: primary is now either one structure or one space dock's production, then one more structure. The secondary no longer puts your command token in the chosen system.
- **Warfare (6)**: primary is a tactical action that places no command token, even in an already activated system, with token redistribution before and after (replaces "take back a token and redistribute"). Secondary: produce in your home system.
- Diplomacy keeps the Codex I erratum. The other cards are unchanged.

A turn tracker must allow a tactical action inside a strategy action.

### 2.11 Changed, replaced or removed components
From the TE integration instructions (High):
- Add from Codex content: 20 action cards, 3 relics, 6 exploration cards, Keleres (sheet, mech, 5 leaders, 1 promissory note, 2 techs), Custodia Vigilia.
- Replace: 3 faction techs, 5 promissory notes, all Magen Defense Grid and X-89 copies, 1 mech (Naalu), 6 leaders, 3 secret objectives.
- Replace: Construction, Warfare, Mecatol Rex tile (now legendary), all faction and Alliance reference cards.
- With PoK: the Jol-Nar leader named Ta Zern is renamed to Agnlan Oln (Ta Zern becomes a Deepwrought leader).
- Without PoK: leave out leaders, mechs, exploration cards and Cultural Exchange Program.
- ASYNC additionally marks TE revisions of the Xxcha hero and Naalu agent beyond Codex III (Medium).
- **New cards:** 20 action cards; new promissory notes, planets and legendary abilities. TE-RB's integration steps name **no removed agendas** and no new agenda deck (High for the integration text).

Deck sizes per ASYNC (Medium): action cards 80 base, 100 with Codex I, 120 PoK, 120 base+TE, 140 PoK+TE; agendas 50; public objectives 10+10 base, 20+20 PoK; secrets 20 base, 40 PoK.

### 2.12 Interaction with Prophecy of Kings
- TE does **not** require PoK (it requires the base game). Breakthroughs, expedition, Fracture, stations, scars, relics and galactic events work without it.
- Codex IV's four galactic events need neither TE nor, except Age of Exploration, PoK.
- PoK-only: leaders, mechs, exploration, frontier tokens. The 4-player hyperlane layout requires PoK; TE-RB also gives a 5-player hyperlane layout.
- The Alliance variant: teams of two, 4/6/8 players, 14 VP for one ally and at least 10 for the other.

### 2.13 Twilight's Fall (TF-RB; High, names Medium)
A separate mode in the TE box. Treat it as a second ruleset, not a toggle on the normal one.
- Each player runs a **Mahact King** (8 colour sheets). Faction cards are only drafted to set seating, home system and starting units.
- No technology deck or starting technology. Players collect **abilities** (87, coloured, count as technologies), **unit upgrades** (31) and **genomes** (31, exhaustible) by **splicing**: a draft of participants+1 cards, starting with the initiator and passing to the right. Setup begins with an inaugural splice.
- Each King has 2 faction technologies (16 total) that can be taken instead of a splice card.
- **Paradigms** (31): mostly one-shot powers.
- Own action deck (50) and own strategy cards: 1 Lux, 2 Noctis, 3 Tyrannus, 4 Civitas, 5 Amicus, 6 Calamitas, 7 Magus, 8 Aeterna.
- **No agenda phase.** A Benediction phase replaces it: the holder of the benediction token (the "tyrant") draws 3 of the 10 **edicts** and resolves one; skipped if nobody is tyrant.
- Unit capture rules.
- Variant **Veiled Heart**: gained cards stay face down until revealed.
- Playable without PoK using the mech-less side of the sheets.

### 2.14 Suggested setup toggles
Recommendation (our design judgment, not from a source):

1. **Ruleset**: Standard or Twilight's Fall.
2. **Expansions**: PoK on/off, TE on/off (independent).
3. **Codex content** (only when TE is off): Codex I, II, III, IV, 4.5 separately or as one "latest codices" switch. With TE on it is implied.
4. **Player count** 3–8 (7–8 need PoK; FFG's TE page lists 3–6 for TE itself, so verify against the box for 7–8).
5. **Victory point target** 10 or 14 (standard LRR option; from our general knowledge, not re-checked).
6. **Galactic events**: zero or more.
7. **Team play**: Alliance variant.
8. **Veiled Heart** (Twilight's Fall only).

Do **not** make the Fracture, stations, scars or Thunder's Edge placement toggles: they arise from the map and play.

Data design: give every component a source (`base`, `pok`, `codex1`…`te`, `tf`) and a "supersedes" link, so the active set is computed from the toggles. ASYNC does this with `source` and replacement fields.

## 3. Legal notes (not legal advice)

### 3.1 Fantasy Flight fan-content policy
Document: "Guidelines for Community Use of Our Intellectual Property", Asmodee North America, PDF created 21 Aug 2024.
URL: https://images-cdn.fantasyflightgames.com/filer_public/51/c8/51c8035b-240e-4a12-8ab6-a7b34b97c819/ip_policy_2024_aug20.pdf (answered 503 on 2026-12-23; read through the Internet Archive copy at `https://web.archive.org/web/2024id_/<that URL>`). No newer version found. (High for content, Medium that it is still the current one; FFG's current legal page did not link it.)

In our words:
- It is **not a licence**; FFG may tell anyone to stop. They answer no permission requests.
- Their definition of intellectual property is broad: brands, setting, art, text, graphic design **and game mechanics**.
- Free sharing only. No sales, donations, Patreon, paywalls or sponsorship.
- Credit the game and copyright owner; label the work unofficial and unaffiliated; use the game's name only descriptively, not as the leading title or in a domain.
- No substantial copying of game material; no digital versions of the game or its decks.
- **No apps**: they do not allow their IP in software applications of any kind, even if every other rule is met.
- Commentary (articles, video, podcasts) is treated more freely.

**What that means for this project:** a public Android companion app is squarely what the "no apps" rule names. Community TI4 apps and tools exist, but that shows tolerance, not permission. The risk is a takedown request (repo and releases). Ways to lower, not remove, the risk: no art, logos, icons or card/rule text; own wording only; neutral app name that is not "Twilight Imperium …"; clear "unofficial, not affiliated" notice with copyright credit; no money in any form; keep game data in a separable module that could be removed or supplied by the user. General copyright principle (from our background knowledge, not researched for this file): rules and facts as such are weakly protected compared with their wording and art, but that does not bind FFG's policy stance or cover trademarks.

### 3.2 Community data repositories
Checked on GitHub 2026-12-23. A licence on a repo covers only what its author owns; it **cannot** license FFG's card text, names-as-brands or art.

| Repository | Licence | Use for us |
|---|---|---|
| [AsyncTI4/TI4_map_generator_bot](https://github.com/AsyncTI4/TI4_map_generator_bot) | Unlicense, explicitly **software and tooling only, not art** | Best data source (all expansions, very current). Take ids, names and numbers; write our own descriptions. Its JSON contains card text: do not copy it |
| [TI4-Online/TI4-TTPG](https://github.com/TI4-Online/TI4-TTPG) | Unlicense with the same art exclusion (by the LICENSE head) | Reference for data; same caveat |
| [acodcha/ti4-adjutant](https://github.com/acodcha/ti4-adjutant) | CC BY 4.0 (attribution required); disclaims FFG's content | Summaries reusable with credit; check they are not FFG wording |
| [gavinwirtz-sudo/Twilight-Imperium-4th-Ed-Single-Player-Html](https://github.com/gavinwirtz-sudo/Twilight-Imperium-4th-Ed-Single-Player-Html) | MIT | Code only; FFG content disclaimed |
| [brettspielpony/TwilightImperiumGameTracker](https://github.com/brettspielpony/TwilightImperiumGameTracker) | MIT | Old (2023) |
| [Lazik10/TwilightImperiumUltimate](https://github.com/Lazik10/TwilightImperiumUltimate) | GPL-3.0 | Copyleft: do not copy code unless we go GPL |
| [markmiltenburg/RoboDane](https://github.com/markmiltenburg/RoboDane) | GPL-3.0 | Same |
| [KeeganW/ti4](https://github.com/KeeganW/ti4), [AsyncTI4/ti4_web_new](https://github.com/AsyncTI4/ti4_web_new), [heisenbugged/ti4-lab](https://github.com/heisenbugged/ti4-lab), [paxmagnifica/ti4-companion](https://github.com/paxmagnifica/ti4-companion), [pgsandstrom/ti4calc](https://github.com/pgsandstrom/ti4calc), [bern/ti4lookup](https://github.com/bern/ti4lookup), [SaturnNitrik/extracomputer](https://github.com/SaturnNitrik/extracomputer), [ti4rules/ti4rules.github.io](https://github.com/ti4rules/ti4rules.github.io) | **No licence file found** at the repo root | All rights reserved: look, do not copy |

## 4. Gaps and not verified
- TI fandom wiki refused fetching (HTTP 402); nothing here relies on a page of it that was read.
- tirules.com loaded but yielded no usable text; tirules2.com and ti4rules.com were only skimmed.
- No LRR or official FAQ covering TE; card-level TE rulings not collected.
- Full lists not extracted here: every TE action card, tile, planet (values), station, leader, promissory note and breakthrough effect. ASYNC has them.
- Whether TE changes any agenda or objective beyond the codex ones: only the integration text and ASYNC decks were checked.
- Exact PoK and base component counts beyond those stated; PoK agenda removals not confirmed in an FFG document.
- Exact days for base, PoK and Codex I–III releases (Codex dates come from PDF metadata and copyright years).
- Twilight's Fall card contents, and its setup for 7–8 players, not examined.
