# Map, systems and planets

Data: [`planets.json`](../../catalog/src/main/resources/catalog/planets.json), [`systems.json`](../../catalog/src/main/resources/catalog/systems.json). Rules are paraphrased; this is not card or rulebook text.

## Anomalies

| Anomaly | Effect |
|---|---|
| Asteroid field | Ships cannot move into or through it. |
| Supernova | Ships cannot move into or through it. |
| Nebula | Enter only as the active system; no passing through. A ship starting its movement there has move 1 (boosts apply). Defender gets +1 to space combat rolls. |
| Gravity rift | +1 move for a ship leaving or passing through; roll a die per such ship, 1-3 removes it and what it carries. TE: one rift gives its bonus to a ship only once. |
| Entropic scar (TE) | Unit abilities cannot be used by or against units inside. Wormholes placed there are discarded. Status phase, first step: ships here let their owner pay 1 strategy-pool token for a faction tech. |

A system can be more than one anomaly and can also hold planets.

## Wormholes

Systems with the same wormhole type are adjacent. Alpha and beta are the basic ones; delta links the Creuss gate and Creuss home; gamma (PoK) comes from exploration tokens and the Wormhole Nexus; epsilon (TE) links the Crimson Rebellion's gate tile 94 and home tile 118. The Nexus starts on its gamma-only face (82a) and flips to the alpha/beta/gamma face (82b). Tokens placed during play (including a two-sided alpha/beta ion storm) are game state.

## Mecatol Rex and legendary planets

A custodians token blocks landing on Mecatol Rex until 6 influence is paid; this gives 1 VP and adds the agenda phase. With TE, tile 112 (legendary) replaces tile 18.

A legendary planet brings a separate ability card, exhausted and readied on its own; it stays exhausted when it changes hands. The abilities are in `planets.json`: Hope's End, Primor, Mallice, Mirage (PoK); Custodia Vigilia (Codex III / TE Keleres); Mecatol Rex, Thunder's Edge, Styx, Ordinian, Avernus, Emelpar, Faunus, Garbozia, Industrex, Tempesta (TE); Ordinian Rex (Codex IV scenario only). Nano-Forge can make another planet legendary, without an ability card.

## Thunder's Edge additions

- **Expedition:** the Thunder's Edge token has six slices. At the end of a turn a player may claim one by paying its cost: 5 resources; 5 influence; 3 trade goods; 2 action cards; 1 unscored secret objective; or exhausting a technology-specialty planet. A player's first slice grants their breakthrough.
- **Planet:** the last claimant places it in a system without a planet, supernova or printed wormhole, outside the Fracture. The player with most slices places that many infantry there (last claimant breaks ties).
- **Breakthroughs:** faction cards, each with synergy between two technology colours.
- **The Fracture:** off-board tiles (125-127). On gaining a breakthrough while it is absent, roll a die; 1 or 10 brings it in. Ingress tokens make a system adjacent to every egress system in the Fracture. Its planets start guarded by neutral units; taking a planet card with a relic icon from the deck gives a relic. Styx is also legendary (1 VP while held).
- **Space stations:** Tsion, Oluz, Revelation, The Watchtower. Control passes when you are the only player with ships there, and stays after you leave. No units or structures on them; not planets for objectives or elections, though their influence counts for votes. Card gained exhausted, spent like a planet. Each adds 1 commodity value; holders can trade with each other without being neighbours; can be exhausted to turn commodities into trade goods.
- **Dual traits:** count as both; choose one deck when exploring.
- **Coexist:** more than one player's units on a planet without combat; one player holds control. An app must allow units from non-controllers.
- **Also:** new home tiles 92-96 and 118, tiles 97-117, hyperlanes 119-124, galactic events. Planet-like cards off the board: five Deepwrought oceans, The Triad relic, Avernus.

## Map by player count (standard setup)

| Players | Blue + red dealt per player | Extra tiles next to Mecatol | Hyperlanes |
|---|---|---|---|
| 3 | 6 + 2 | - | - |
| 4 | 5 + 3 | - | TE variant (with PoK): 3 + 2 and two clusters of six hyperlanes: 119A-124A, and a second set (the text names no tiles; probably 83A-88A) |
| 5 | 4 + 2 | 1 red | PoK variant: 3 + 2, 83A-88A, no extra tile (TE: 119A-124A) |
| 6 | 3 + 2 | - | - |
| 6 large (PoK) | 6 + 3 | - | - |
| 7 (PoK) | 4 + 2 | 2 red, 3 blue | 83A-88A |
| 7 alt | 3 + 2 | - | 83B-86B, 88B, 90B |
| 8 (PoK) | 4 + 2 | 2 red, 2 blue | - |
| 8 alt | 3 + 2 | - | 83B, 85B, 87A, 88A, 89B, 90B |

The standard galaxy is three rings around Mecatol Rex. The large 6-player and the standard 7- and 8-player maps have four; the alternate 7- and 8-player maps have three, with homes and some tiles outside them. In the standard 6-player map the homes are the six corners of the third ring. The other home positions are diagrams (PoK Living Rules Reference p. 6, Thunder's Edge rulebook p. 7) and are not captured here.

## What an app should track

Per planet card: controller; ready/exhausted; attachments; legendary ability ready/exhausted; destroyed/purged. Per system: tokens (frontier, wormhole, ingress, custodians, Mirage, Thunder's Edge). Per player: space stations, breakthrough and synergy, trade goods, commodities.

Rules: a newly gained planet card is exhausted. Attachments stay with the planet when it changes hands and leave only if it is purged. Exhausting spends resources or influence, or (specialty planets) covers a technology prerequisite, not both. Effective value = printed + attachments.

### Attachments from exploration (PoK)

| Card | Deck | Resources | Influence | Other |
|---|---|---|---|---|
| Dyson Sphere | cultural | +2 | +1 | |
| Paradise World | cultural | | +2 | |
| Tomb of Emphidia | cultural | | +1 | Works with the Crown of Emphidia relic |
| Demilitarized Zone | cultural | | | Removes units/structures; nothing may be placed there; tradeable in the agenda phase |
| Mining World | hazardous | +2 | | |
| Rich World | hazardous | +1 | | |
| Lazax Survivors | hazardous | +1 | +2 | |
| Warfare Research Facility | hazardous | (+1) | (+1) | Red specialty; if the planet already has one, +1/+1 instead |
| Biotic / Cybernetic / Propulsion Research Facility | industrial | (+1) | (+1) | Green / yellow / blue, same rule |

### Other things that change a planet

| Source | Effect |
|---|---|
| Nano-Forge (relic) | +2/+2 and legendary; non-home, non-legendary planet |
| Terraform (Titans promissory) | +1/+1, all three traits; non-home, not Mecatol Rex |
| Geoform (Titans hero) | Elysium +3/+3 and Space Cannon 5 (x3); Elysium is readied |
| Helios space dock (Last Bastion) | +1 resources, +2 once upgraded, while the dock is there |
| Stellar Converter (relic) | Planet and its attachments are purged |
| Nekro Virus Helios cards (TE) | not verified; check before modelling |
| Base-game-only agendas (not in the PoK agenda deck per the dataset) | Core Mining +2 res; Senate Sanctuary +2 inf; Terraforming Initiative +1/+1; Research Teams (ignore one prerequisite); Holy Planet of Ixth (1 VP, no production); Demilitarized Zone |

## Sources and confidence

- https://images-cdn.fantasyflightgames.com/filer_public/ca/e7/cae7706f-cdb5-4ee1-a20c-7f76a13d135c/te_rulebook_web.pdf (official TE; high)
- https://images-cdn.fantasyflightgames.com/filer_public/51/55/51552c7f-c05c-445b-84bf-4b073456d008/ti10_pok_living_rules_reference_20_web.pdf (official PoK reference 2.0; high, but may be superseded by later living-rules versions)
- https://twilight-imperium.fandom.com/wiki/Anomalies , /Planets , /Systems , /Tiles_List , /Legendary_Planets (fan wiki; medium)
- https://github.com/AsyncTI4/TI4_map_generator_bot (attachment values, abilities; medium-high)

## Gaps

- Custodia Vigilia: 2/3 in the Codex III printing, 2/2 in the Thunder's Edge one, by three fan sources and no card anyone has seen.
- Hyperlane lane geometry and Fracture ingress placement details are not in the data.
- Later FFG errata or living-rules updates after these documents were not searched.
