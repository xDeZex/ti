# Factions

Data: [`factions.json`](../../catalog/src/main/resources/catalog/factions.json) (checked 2026-12-23; sources, confidence and gaps in `_meta`). Summaries are our own words, not rules text.

30 factions: 17 base, 7 Prophecy of Kings, Council Keleres (Codex III, revised in Thunder's Edge; 3 setup variants) and 5 more from Thunder's Edge (the Obsidian is the Firmament's other side, not a separate pick). Thunder's Edge's own count of six new factions includes Keleres. The file has 33 items: Keleres ×3 and the Obsidian as its own entry.

| id | Faction | Set | Commodities | Home tile | Starting tech |
|---|---|---|---|---|---|
| arborec | The Arborec | Base | 3 | 05 | md |
| ghost | The Ghosts of Creuss | Base | 4 | 51 | gd |
| hacan | The Emirates of Hacan | Base | 6 | 16 | st, amd |
| jolnar | The Universities of Jol-Nar | Base | 4 | 12 | amd, st, nm, ps |
| l1z1x | The L1Z1X Mindnet | Base | 2 | 06 | ps, nm |
| letnev | The Barony of Letnev | Base | 2 | 10 | amd, ps |
| mentak | The Mentak Coalition | Base | 2 | 02 | ps, st |
| muaat | The Embers of Muaat | Base | 4 | 04 | ps |
| naalu | The Naalu Collective | Base | 3 | 09 | st, nm |
| nekro | The Nekro Virus | Base | 3 | 08 | dxa, vax, vay |
| saar | The Clan of Saar | Base | 3 | 11 | amd |
| sardakk | Sardakk Norr | Base | 3 | 13 | none |
| sol | The Federation of Sol | Base | 4 | 01 | amd, nm |
| winnu | The Winnu | Base | 3 | 07 | Pick any 1 technology that has no prerequisites. |
| xxcha | The Xxcha Kingdom | Base | 4 | 14 | gls |
| yin | The Yin Brotherhood | Base | 2 | 03 | st |
| yssaril | The Yssaril Tribes | Base | 3 | 15 | nm |
| argent | The Argent Flight | PoK | 3 | 58 | Pick 2 of Neural Motivator, Sarween Tools and Plasma Scoring. |
| cabal | The Vuil'raith Cabal | PoK | 2 | 54 | sar |
| empyrean | The Empyrean | PoK | 4 | 56 | det |
| mahact | The Mahact Gene-Sorcerers | PoK | 3 | 52 | pi, bs |
| nomad | The Nomad | PoK | 4 | 53 | sr |
| naaz | The Naaz-Rokha Alliance | PoK | 3 | 57 | pa, aida |
| titans | The Titans of Ul | PoK | 2 | 55 | amd, sdn |
| keleresm | The Council Keleres - Mentak | Codex III | 2 | 02 | Pick 2 non-faction technologies that other players own. |
| keleresx | The Council Keleres - Xxcha | Codex III | 2 | 14 | Pick 2 non-faction technologies that other players own. |
| keleresa | The Council Keleres - Argent | Codex III | 2 | 58 | Pick 2 non-faction technologies that other players own. |
| bastion | Last Bastion | TE | 1 | 92 | Pick 1 blue or yellow technology that has no prerequisites. |
| deepwrought | The Deepwrought Scholarate | TE | 3 | 95 | Research 2 technologies during setup, one after the other, meeting prerequisites as usual. |
| firmament | The Firmament | TE | 3 | 96a | Pick 1 green or yellow technology that has no prerequisites. |
| obsidian | The Obsidian | TE | 3 | 96b | none |
| crimson | The Crimson Rebellion | TE | 2 | 118 | Pick 1 blue or red technology that has no prerequisites. |
| ralnel | The Ral Nel Consortium | TE | 4 | 93 | Pick 1 red or green technology that has no prerequisites. |

## Special cases an app must handle

**Setup**
- Keleres: one per game; the variant's source faction (Mentak, Xxcha or Argent) must be absent; starting tech is chosen from what others own, so resolve it last.
- Creuss (gate tile 17, home 51) and Crimson Rebellion (The Sorrow 94, home 118) have a map tile separate from the home system.
- Deepwrought researches twice (prerequisites apply); Winnu and several TE factions choose; Sardakk has none; Crimson also starts with its breakthrough, and rolls for the Fracture for it during setup (tirules2.com/R_breakthroughs).
- Nekro holds both Valefar Assimilators from the start and never researches.
- Obsidian cannot be picked. Muaat starts with a war sun, Nomad with its flagship, Naaz-Rokha with a mech.

**Mid-game identity changes**
- Firmament to Obsidian: same player, new sheet, leaders, home planets, promissory note, mech, flagship, technologies and breakthrough side.
- Unit cards that change: upgrades, Naaz-Rokha mech sides and Eidolon Maximum, Mentak Corsair, Nekro's copied technology and flagship text.

**Turn order, speaker, agenda**
- Naalu acts first via the zero token (its promissory note can move that to another player).
- Argent votes first, also as speaker, and gets bonus votes. Nekro does not vote. Xxcha can replace agendas. Keleres can suspend laws and can force an out-of-phase agenda.
- Ral Nel's hero un-passes; Yssaril and Keleres get extra turns or actions; Winnu's hero and Hacan's Datahub affect strategy cards.

**Counters and scoring**
- Command tokens: Sol gains 3 per status phase; Letnev fleet limit +2; Mahact holds opponents' tokens; Hacan and Jol-Nar follow strategy cards differently.
- VP: Saar scores without its home; Firmament gets plot cards, not points, from others' secrets.
- Trackers: Titans sleepers, Cabal captured units, Empyrean void tethers, Crimson breaches, Bastion galvanize, Deepwrought oceans and coexistence, plots.

**Versions that replace older ones** (of units and technologies the data also holds the older one, marked as not current): Naalu agent and mech, Xxcha hero, Jol-Nar commander (Agnlan Oln), Keleres technologies.

**Other data shapes:** Nomad has 3 agents; Empyrean has 2 promissory notes.

**Twilight's Fall** is a separate variant mode in Thunder's Edge using Mahact King sheets; it is not part of this list.
