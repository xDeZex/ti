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
| Decision | One thing the turn timer waits for: a turn, a pick, a secondary, a vote, or what the whole table does together |
| Allowance | The time one decision has before it costs anything; what is left of it is gone |
| Bank | A seat's extra time for the whole game, which runs once an allowance is used up |
| Fight | A space or ground battle being played out, one step at a time; the screen calls it "Battle" |
| Squad | The ships, or on a planet the ground forces, of one kind on one side of a fight, each with its own state |
| Salvo | The dice one side rolled at one time: for combat, a barrage, bombardment, space cannon or an ambush |
| Guns | What fires in a fight without taking part in its combat: a PDS in range, or the ships that bombard a planet. Nothing hits it there |
| Exchange | The last roll of a fight and all that came of it. Until somebody rolls again, all of it can still change |
| Moment | The number of a state of a fight, one more with every command that did something. A command names the one it was made for, and does nothing at any other |
| Aftermath | What the cards in play do to ships in a fight without anyone playing them: a barrage's losses, a repair, an explosion, the ship Assault Cannon takes. Only which ship is ever asked for |
| Hold | What one side has in space that something must carry, and what can: fighters, ground forces, the room of ships and of an own space dock. It matters after space cannon fire and when the fighting is over, not in combat |
| Play | What a card or an ability does to a fight, entered by hand; every one is kept in the fight |
| Losses | Which ships their owner lets sustain a hit or be destroyed |
| Course | A fight's start and the acts since, from which every state it has been through follows, so that a step can be taken back. Kept until the battle is done |
