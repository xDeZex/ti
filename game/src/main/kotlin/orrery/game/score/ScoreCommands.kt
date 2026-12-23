package orrery.game.score

import orrery.game.SeatId
import orrery.game.event.GameEvent
import orrery.game.event.VpGranted
import orrery.game.log.GameState

/** Moves the seat's score by [change], as far as 0 and the target allow; nothing when it cannot move. */
fun GameState.adjustPoints(seat: SeatId, change: Int): List<GameEvent> {
    val now = points(seat)
    val then = (now + change).coerceIn(0, setup.ruleset.config.vpTarget)
    if (then == now) return emptyList()
    // Measured from the unclamped sum, or a tap at the edge would vanish in what was cut off.
    return listOf(VpGranted(nextGrant(), seat, VpSource.Manual(), then - granted(seat)))
}
