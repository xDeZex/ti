package orrery.game.frontier

import orrery.game.SeatId
import orrery.game.event.GameEvent
import orrery.game.log.GameState
import orrery.game.score.Grant
import orrery.game.score.VpSource
import orrery.game.score.addPoints
import orrery.game.score.losePoint
import orrery.game.score.transferPoint

// Who holds Styx is not stored here: its point in the ledger says so, also when it was given on the score screen.

/** Who holds Styx; null while nobody does. */
fun GameState.styxHolder(): SeatId? = styxPoint()?.seat

/** Styx and its point go to [seat], from whoever had them; nothing when it holds Styx already. */
fun GameState.giveStyx(seat: SeatId): List<GameEvent> =
    styxPoint()?.let { transferPoint(it.id, seat) } ?: addPoints(seat, setup.ruleset.styx)

/** Nobody holds Styx any more. */
fun GameState.loseStyx(): List<GameEvent> = styxPoint()?.let { losePoint(it.id) }.orEmpty()

private fun GameState.styxPoint(): Grant? =
    score.grants.lastOrNull { it.source == VpSource.Named(setup.ruleset.styx) && it.points > 0 }
