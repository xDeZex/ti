package orrery.app

import orrery.game.GameId
import orrery.game.log.GameState

/**
 * A saved game in a list. [game] is null when nothing of the game can be read. [lastPlayed] is in epoch milliseconds,
 * null when no record could be read.
 */
data class GameEntry(val id: GameId, val game: GameState?, val lastPlayed: Long?)
