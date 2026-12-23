# TI4 domain reference

Researched 2026-12-23. Covers base game, Prophecy of Kings (PoK), Codex I–IV and Thunder's Edge (TE), for use offline by app designers and implementers. All rule and card descriptions are in our own words.

**Read first:** [expansions.md](expansions.md) §3.1. Fantasy Flight's community-use policy rules out software apps that use their IP, mechanics included. The legal rules in [CLAUDE.md](../../CLAUDE.md#legal-rules) are the limits the app keeps to.

## Files

| File | Holds |
|---|---|
| [game.md](game.md) | Setup, phases, player order, speaker, agenda phase, game end |
| [scoring.md](scoring.md) | Every way to gain or lose victory points |
| [expansions.md](expansions.md) | Releases, what TE changed, setup toggles, legal notes, licences of data repos |
| [factions.md](factions.md) | Faction table and special cases |
| [technologies.md](technologies.md) | Research rules |
| [combat.md](combat.md) | Combat sequence, modifiers, calculator pitfalls |
| [map.md](map.md) | Anomalies, wormholes, legendary planets, attachments |

The datasets are in [`catalog/src/main/resources/catalog/`](../../catalog/src/main/resources/catalog/).

| Dataset | Items |
|---|---|
| `strategy-cards.json` | 11 (8 current, 3 superseded) |
| `objectives.json` | 80: 20 stage I, 20 stage II, 40 secret |
| `vp-sources.json` | 24 |
| `factions.json` | 33: 30 factions, Keleres as 3 variants, Obsidian as a flip side |
| `technologies.json` | 104 (95 current) |
| `units.json` | 128 |
| `combat-modifiers.json` | 193 |
| `planets.json` | 151 (planets, space stations, planet-like cards) |
| `systems.json` | 149 |

Each JSON file is `{"_meta": …, "items": [...]}`. `_meta` holds sources, confidence and field notes; each markdown file states its own.

## Loading conventions

- Ids are those of [AsyncTI4](https://github.com/AsyncTI4/TI4_map_generator_bot), except a few local ones marked `idSource: "local"`. Its Unlicense covers its software, not Fantasy Flight's text or art.
- Items marked `current: false` are superseded; hide them by default.
- Keleres: `factions.json` has `keleresm`, `keleresx`, `keleresa`; units and technologies use `keleres` (the items' `ruleFactionId`).
- `units.json` uses `factionId: "neutral"` for units that belong to no faction.
- Some combat modifier values are symbolic strings, not numbers.
- Cross-references between factions, technologies, units, planets and systems were checked by script; only the two cases above do not resolve directly.

## How far to trust it

- **Strong:** unit stats, planet values, objective names and points, technology names, colours and prerequisites (compared with a second source).
- **Medium:** summaries of abilities, leaders, promissory notes and combat modifiers. They paraphrase community data and were not checked against printed cards.
- No Living Rules Reference covering TE was found; the latest is PoK 2.0 (2020). TE rules rest on its rulebook and community sources.
- **Uncertain, so editable in the app and never a block:** every TE card value, the effects of galactic events, starting trade goods with five players, and the two planets below.

## Open conflicts and gaps (check against physical components)

- Custodia Vigilia: 2/3 in the data, a wiki says the TE reprint is 2/2.
- Tiamat: 1/2 in the data, some sources say 2/1.
- Cosmic Phenomenae nebula bonus: card data says +3 (used), modifier data says +2.
- The new TE Construction and Warfare effects come from community data, not a card scan.
- Not itemised: agenda and action card decks as datasets (only those that affect combat or VP), exploration deck, Firmament/Obsidian plots, hyperlane connections, Twilight's Fall (a separate mode).
- Stopping VP at a floor of 0 is our assumption; no rule was found.

Per-topic gaps are at the end of each file or in its `_meta`.
