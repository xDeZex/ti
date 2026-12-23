package orrery.game.sheet

import orrery.catalog.VpSourceId
import orrery.game.SeatId
import orrery.game.event.GameEvent
import orrery.game.log.GameState
import orrery.game.score.Grant
import orrery.game.score.VpSource
import orrery.game.score.addPoints
import orrery.game.score.losePoint
import orrery.game.score.transferPoint

// Cards that are worth a point while held. The sheet says who has the card, the ledger who has the point, and one act
// says both; a card on a sheet without its point, as in older games, stays as it is.

/** The point of a card [seat] takes: moved from whoever has it, else given; nothing when the seat has it already. */
internal fun GameState.pointGained(seat: SeatId, source: VpSourceId?): List<GameEvent> {
    if (source == null) return emptyList()
    val live = livePoints(source)
    if (live.any { it.seat == seat }) return emptyList()
    return live.lastOrNull()?.let { transferPoint(it.id, seat) } ?: addPoints(seat, source)
}

/** The point of a card [seat] no longer has; another seat's stays. */
internal fun GameState.pointLost(seat: SeatId, source: VpSourceId?): List<GameEvent> =
    source?.let { id -> livePoints(id).filter { it.seat == seat }.flatMap { losePoint(it.id) } }.orEmpty()

private fun GameState.livePoints(source: VpSourceId): List<Grant> =
    score.grants.filter { it.source == VpSource.Named(source) && it.points > 0 }
