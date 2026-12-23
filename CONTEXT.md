# Orrery glossary

The code uses these words.

| Word | Meaning |
|---|---|
| Seat | A place at the table, numbered clockwise from 0. Holds a player name, colour and faction |
| Speaker | The seat holding the speaker token |
| Eliminated | A seat out of the game. It keeps its place, points and history and takes no further part; the others are the seats playing |
| Initiative | Turn order derived from strategy cards |
| Act | One thing a person did in the app; undone as one |
| Event | One fact inside an act (`TurnEnded`, `VpGranted`) |
| Log | A game's ordered records: acts, undo and redo markers |
| Grant | One entry in the VP ledger: seat, source, points |
| Track | The way a seat's score has come: a mark for every step, with when it was made |
| Advice | A typed warning about an act that looks against the rules; never an error |
| Ruleset | The boxes, VP target and galactic events of one game; answers "which cards, how many picks, which limits" |
| Catalog | All game facts, loaded from data files |
| Sheet | What the app tracks for one seat beyond turns and VP |
| Panel | The part of the Now screen for one phase |
