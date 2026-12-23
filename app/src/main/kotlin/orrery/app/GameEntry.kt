package orrery.app

import orrery.game.GameId
import orrery.game.log.GameState

/**
 * A saved game in a list. [game] is null when nothing of the game can be read. [lastPlayed] is in epoch milliseconds,
 * null when no record could be read. A [damaged] game cannot be read to its end, so [game] may be behind what was
 * played; statistics leave it out.
 */
data class GameEntry(val id: GameId, val game: GameState?, val lastPlayed: Long?, val damaged: Boolean = game == null)
