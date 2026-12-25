package orrery.game.round

import orrery.catalog.VpSourceId
import orrery.game.SeatId
import orrery.game.event.GameEvent
import orrery.game.log.GameState
import orrery.game.log.after
import orrery.game.score.addPoints
import orrery.game.score.custodiansTaken
import orrery.game.score.isOver

/**
 * The status phase ends with [seat] having taken the custodians token: its point, the same [addPoints] gives, and the
 * agenda phase it opens in one act, so that one undo takes back both. Nothing once somebody has the token.
 */
fun GameState.takeCustodians(seat: SeatId): List<GameEvent> {
    if (round.phase != Phase.Status || isOver() || custodiansTaken()) return emptyList()
    val point = addPoints(seat, VpSourceId("custodians"))
    return if (point.isEmpty()) point else point + after(point).finishStatus()
}
