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

/** Styx and its point go to [seat], [from] the holder the screen showed; nothing when it holds Styx already. */
fun GameState.giveStyx(seat: SeatId, from: SeatId? = styxHolder()): List<GameEvent> = if (from != styxHolder()) {
    emptyList()
} else {
    styxPoint()?.let { transferPoint(it.id, seat) } ?: addPoints(seat, setup.ruleset.styx)
}

/** Nobody holds Styx any more. Nothing once it is no longer with [holder], whom the screen showed. */
fun GameState.loseStyx(holder: SeatId? = styxHolder()): List<GameEvent> =
    styxPoint()?.takeIf { it.seat == holder }?.let { losePoint(it.id) }.orEmpty()

private fun GameState.styxPoint(): Grant? =
    score.grants.lastOrNull { it.source == VpSource.Named(setup.ruleset.styx) && it.points > 0 }
