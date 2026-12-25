package orrery.app.ui.now

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import orrery.app.ui.design.Chevron
import orrery.app.ui.design.LocalReadOnly
import orrery.app.ui.design.MenuAct
import orrery.app.ui.design.RowMenu
import orrery.app.ui.design.SeatRow
import orrery.app.ui.design.SeatState
import orrery.app.ui.design.Section
import orrery.app.ui.design.touchTarget
import orrery.game.Seat
import orrery.game.SeatId
import orrery.game.clock.onTheMove
import orrery.game.log.GameState
import orrery.game.round.Phase
import orrery.game.round.activeSeat
import orrery.game.round.cardsOf
import orrery.game.round.nextSeat
import orrery.game.round.picksToCome
import orrery.game.round.seatsInOrder
import orrery.game.round.zeroToken
import orrery.game.score.finalStandings
import orrery.game.score.isOver
import orrery.game.score.points
import orrery.game.setup.isEliminated

/**
 * Every seat in turn order with its points and what decides its place: its strategy cards, and which of them are used.
 * The eliminated ones come last. Whoever's turn or pick it is has the brass outline. A game that is over
 * lists them by their points. With [onAttack], the row of each player the active seat can fight has a menu that starts a
 * battle against them.
 */
@Composable
internal fun SeatOrder(
    state: GameState,
    onPlayer: ((SeatId) -> Unit)?,
    onAttack: ((SeatId) -> Unit)? = null,
    title: String? = state.seatsTitle(),
) {
    val seats = if (state.isOver()) state.finalStandings().map { it.seat } else state.seatsInOrder()
    val active = state.onTheMove()
    val next = state.nextSeat() ?: state.picksToCome().firstOrNull { it != active }
    val row = remember { BringIntoViewRequester() }
    var size by remember { mutableStateOf(IntSize.Zero) }
    val foes = if (onAttack == null || LocalReadOnly.current) emptySet() else state.foes()
    FollowActive(seats.indexOfFirst { it.id == active }, row) { size }
    Section(title) {
        seats.forEach { seat ->
            SeatRow(
                seat,
                state.standing(seat.id, active, next),
                if (seat.id == active) Modifier.bringIntoViewRequester(row).onSizeChanged { size = it } else Modifier,
                support = state.holdings(seat.id),
                points = state.points(seat.id),
                onClick = onPlayer?.let { open -> { open(seat.id) } },
                trailing = when {
                    seat.id in foes -> ({ BattleMenu(seat.name) { onAttack?.invoke(seat.id) } })

                    onPlayer == null -> null

                    // As wide as the menus of the other rows, so that the points stand in one column.
                    foes.isNotEmpty() -> ({ Box(Modifier.size(touchTarget()), Alignment.Center) { Chevron() } })

                    else -> ({ Chevron() })
                },
                pointsDescription = true,
            )
        }
    }
}

@Composable
private fun BattleMenu(name: String, onAttack: () -> Unit) =
    RowMenu(name, listOf(MenuAct("Start a battle", run = onAttack)))

/** Who the active seat can start a battle against: in the action phase, everybody else who is still in the game. */
private fun GameState.foes(): Set<SeatId> {
    val active = activeSeat()
    if (isOver() || round.phase != Phase.Action || active == null) return emptySet()
    return seatsInOrder().map { it.id }.filterTo(mutableSetOf()) { it != active && !isEliminated(it) }
}

/** Keeps the active row in sight, and the one after it, in a list that is longer than the screen. */
@Composable
private fun FollowActive(index: Int, row: BringIntoViewRequester, size: () -> IntSize) = LaunchedEffect(index) {
    if (index < 0) return@LaunchedEffect
    withFrameNanos {} // The row is laid out by then.
    row.bringIntoView(size().run { Rect(0f, 0f, width.toFloat(), height * 2f) })
}

private fun GameState.seatsTitle() = when {
    isOver() -> "Points"
    round.phase == Phase.Action -> "Turn order"
    else -> "Players"
}

private fun GameState.standing(seat: SeatId, active: SeatId?, next: SeatId?): SeatState = when {
    isEliminated(seat) -> SeatState.Out
    seat == active -> SeatState.Active
    seat == next -> SeatState.Next
    seat in round.passed && !isOver() -> SeatState.Passed
    else -> SeatState.Waiting
}

private fun GameState.holdings(seat: SeatId): String? {
    if (isEliminated(seat)) return null
    val token = "0 token".takeIf { seat == zeroToken() }
    val cards = cardsOf(seat).map { "${it.initiative} ${it.name}" + if (it.id in round.played) " (used)" else "" }
    return (listOfNotNull(token) + cards).joinToString(" · ").ifEmpty { null }
}
