package orrery.app.ui.home

import orrery.game.GameId
import orrery.game.log.GameState

/** A saved game in the list. [lastPlayed] is in epoch milliseconds, null when the file could not be read at all. */
data class GameEntry(val id: GameId, val game: GameState, val lastPlayed: Long?)
