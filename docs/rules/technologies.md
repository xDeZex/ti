# Technology and research rules (4th edition, PoK, codices, Thunder's Edge)

As of 2026-12-23. Own wording throughout. Data: [`technologies.json`](../../catalog/src/main/resources/catalog/technologies.json).

**Source tags:** [LRR] Rules Reference 2.0 (PoK era), rule number given · [TE] Thunder's Edge rulebook · [wiki] fan wiki · [data] AsyncTI4 card data (community transcription) · [inferred] my reading, not found stated.

## Sources and confidence

- [LRR] https://images-cdn.fantasyflightgames.com/filer_public/51/55/51552c7f-c05c-445b-84bf-4b073456d008/ti10_pok_living_rules_reference_20_web.pdf
- [TE] https://images-cdn.fantasyflightgames.com/filer_public/ca/e7/cae7706f-cdb5-4ee1-a20c-7f76a13d135c/te_rulebook_web.pdf
- [wiki] https://twilight-imperium.fandom.com/wiki/Technology, `/wiki/Omegas`, `/wiki/Thunder's_Edge`, `/wiki/Breakthroughs`
- [data] https://github.com/AsyncTI4/TI4_map_generator_bot
- Confidence: high for core research rules (official PDFs); medium for card-driven exceptions (community transcriptions).

## The basics

- Four colors: blue (propulsion), green (biotic), yellow (cybernetic), red (warfare). Unit upgrades have no color. [LRR 90.7]
- Each prerequisite symbol needs one owned technology of that color. Unit upgrades never count. [LRR 90.7, 90.12]
- One owned technology counts once toward each card being researched and is not used up: it keeps counting for later research. [inferred from 90.12]
- **Research** checks prerequisites. **Gain** ignores them. [LRR 90.5, 90.12]
- You cannot research another faction's technology. [LRR 90.11]
- A faction unit upgrade takes the place of the generic upgrade for that unit, so that faction uses its own version (`unitUpgradeOf`). [data, inferred]

## Technology specialties

- Exhaust a planet you control with a specialty to skip one prerequisite of that color. An already exhausted planet cannot do this. [LRR 90.13–90.15]
- A planet exhausted this way is not also spent for resources or influence. [wiki]
- A planet with two specialties can cover both matching prerequisites in one exhaust. [TE]
- **Psychoarchaeology:** use specialties without exhausting, even from exhausted planets. Those planets can instead be exhausted for 1 trade good in the action phase. [data] It does not pay the Thunder's Edge expedition's specialty cost for free. [data note]
- The Propulsion/Biotic/Cybernetic/Warfare Research Facility exploration attachments add a specialty; on a planet that already has one they raise resources and influence instead. [data]

## Skipping prerequisites

| Source | Effect | Restriction |
|---|---|---|
| Technology specialty | 1 (matching color) | exhausts the planet |
| Jol-Nar *Analytical* | 1 | not on unit upgrades |
| AI Development Algorithm | 1 | unit upgrades only; exhaust |
| The Prophet's Tears (relic) | 1 | exhaust; alternative is an action card |
| Research Team agendas | 1 of the named color | owner of the attached planet; exhaust |
| Deepwrought agent | 1 | used on another player's research |
| L1Z1X *Inheritance Systems* | all | exhaust, pay 2 resources |
| Cabal *Riftmeld* | all | unit upgrade; return a captured unit of that type |
| Yin commander | counts as 1 green; may skip all on another player's technology by returning 1 infantry | commander unlocked (or borrowed through an alliance) |
| Publicize Weapon Schematics (law) | all, war suns only | applies once any player owns a war sun |

All from [data]. This list comes from a text search of official abilities, leaders, relics, cards and agendas; it may miss effects worded differently.

## Synergy (Thunder's Edge breakthroughs)

- A breakthrough links two colors. A technology or specialty of either color may count as the other, for research prerequisites and for technology objectives. [TE]
- Each item counts as only one color at a time. [TE]
- Example: red–yellow synergy lets a single red technology satisfy one yellow prerequisite, but not one yellow and one red together. [TE, inferred example]
- Nekro's breakthrough (Valefar Assimilator Z) has no synergy. [TE, data]
- The Quantumcore relic grants synergy between all colors and also grants your breakthrough. [data]
- Pairs per faction are in AsyncTI4 `breakthroughs/`; they are not part of this dataset.

## The Technology strategy card (initiative 7)

| Use | Cost | Result |
|---|---|---|
| Primary (holder) | free | research 1 |
| Primary, extra | 6 resources | research 1 more |
| Secondary (others, clockwise) | 1 strategy-pool command token + 4 resources | research 1 |

[LRR 91.2–91.3, data for "strategy pool"]

- The two primary researches happen one after the other, so the first can serve as a prerequisite for the second. [inferred]
- **Minister of Sciences:** its owner pays no resources for either ability. [data] Command token cost is unaffected. [inferred]
- **Jol-Nar *Brilliant*:** after paying the token for the secondary, may resolve the primary instead. [data]
- **Jol-Nar breakthrough:** may exhaust a specialty planet instead of paying resources, then must research that color. [data]
- **Deepwrought commander / Jol-Nar agent:** reduce the resource cost (by 1 / by 1 per infantry removed). [data]

## Faction exceptions

- **Nekro:** cannot research; anything that would research gives 3 command tokens instead. It gains technology through its abilities (destroying units, predicting agendas, hero, etc.). [data]
- **Valefar Assimilator X / Y (Nekro):** instead of gaining another faction's technology, place the token on it and the assimilator takes its text. One token per technology. [data] Unit upgrades can be copied, basic faction-sheet units cannot; a same-type upgrade replaces the earlier one using the same token; the copied color and type count for objectives. [LRR 90.16–90.22] Whether a copy counts as a prerequisite is moot for research, since Nekro cannot research.
- **Valefar Assimilator Z (breakthrough):** token goes on a faction sheet and copies flagship text; it is not a technology. [data]
- **Firmament / Obsidian:** two double-sided technologies (`flipSideId`). The Obsidian sides cannot be researched, but effects that say "gain" can still grant them. [TE]
- **Keleres in Thunder's Edge:** I.I.H.Q. Modernization became the breakthrough; Executive Order replaces it, and Agency Supply Network was reworded. [wiki]
- **Deepwrought:** *Radical Advancement* swaps a technology upward; its hero can purge a technology name from the whole game; its breakthrough lets others buy research that Deepwrought copies. [data] An app must allow technologies to be removed and purged.
- **Jol-Nar Research Agreement:** its holder also gains a non-faction technology Jol-Nar researches. [data]
- **Sardakk breakthrough:** winning a combat can research a unit upgrade. [data]

## Other ways to research or gain (not exhaustive)

Focused Research, Technology Rider, Divert Funding (swaps one technology), Reveal Prototype; Enigmatic Device; Book of Latvinia (up to 2 without prerequisites); Ixthian Artifact and Wormhole Research agendas; Research Grant Reallocation (gain any technology, lose fleet tokens per prerequisite); Anti-Intellectual Revolution penalizes research. [data] Some galactic events also add research.

## Which version is current

| Card | Versions, oldest first | Current |
|---|---|---|
| X-89 Bacterial Weapon | base → Ω (Codex I) → ΩΩ (Codex IV) | ΩΩ `x89c4` |
| Magen Defense Grid | base → Ω (Codex I) → ΩΩ (Codex IV) | ΩΩ `md` |
| Magmus Reactor | base → Ω (Codex I) | Ω `mr` |
| Wormhole Generator | base → Ω (Codex I) | Ω `wg` |
| Yin Spinner | base → Ω (Codex I) | Ω `yso` |
| Agency Supply Network | Codex III → Thunder's Edge | `asn` |
| I.I.H.Q. Modernization | Codex III technology → Thunder's Edge breakthrough | `executiveorder` in its place |

[wiki `/wiki/Omegas`; TE confirms that its components replace earlier codex ones]

Without Thunder's Edge: Keleres uses `iihq` and `asn_c3`, and there are no breakthroughs, synergy or TE factions. The `current` flag assumes Thunder's Edge.

## Gaps

- No official Thunder's Edge era Rules Reference was found or checked; the LRR cited predates it.
- Card summaries were not compared with physical cards or official card images.
- Out of scope: Twilight's Fall mode.
- tirules.com returned only near-empty pages to plain fetches, so it was not used.
