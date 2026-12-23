package orrery.game.score

import orrery.game.SeatId
import orrery.game.event.GameEnded
import orrery.game.event.GameEvent
import orrery.game.event.GameReopened
import orrery.game.event.VpGranted
import orrery.game.log.Act
import orrery.game.log.GameState
import orrery.game.log.plus
import orrery.game.setup.seat

/** Points [seat] is to get, or to lose when negative. */
data class PointChange(val seat: SeatId, val points: Int, val source: VpSource)

/**
 * The grants of one act. Each is made with those before it counted, so their ids differ; a seat that is not at the
 * table is left out. With [clamp] a change moves the visible score only as far as 0 and the target allow, and one that
 * cannot move it is left out.
 */
fun GameState.grants(changes: List<PointChange>, clamp: Boolean = false): List<GameEvent> {
    var state = this
    return changes.mapNotNull { change ->
        state.grantFor(change, clamp)?.also { state += Act(0, listOf(it)) }
    }
}

/** Moves the seat's score by [change], as far as 0 and the target allow; nothing when it cannot move. */
fun GameState.adjustPoints(seat: SeatId, change: Int): List<GameEvent> =
    grants(listOf(PointChange(seat, change, VpSource.Manual())), clamp = true)

private fun GameState.grantFor(change: PointChange, clamp: Boolean): VpGranted? {
    if (seat(change.seat) == null) return null
    var points = change.points
    if (clamp) {
        val now = points(change.seat)
        val then = (now + points).coerceIn(0, setup.ruleset.config.vpTarget)
        if (then == now) return null
        // Measured from the unclamped sum, or a change at the edge would vanish in what was cut off.
        points = then - granted(change.seat)
    }
    return VpGranted(nextGrant(), change.seat, change.source, points)
}

/** [seat] wins. The phase stays as it is, so that reopening simply continues. */
fun GameState.endGame(seat: SeatId): List<GameEvent> =
    if (isOver() || seat(seat) == null) emptyList() else listOf(GameEnded(seat))

/** Takes the end back. */
fun GameState.reopenGame(): List<GameEvent> = if (isOver()) listOf(GameReopened) else emptyList()
