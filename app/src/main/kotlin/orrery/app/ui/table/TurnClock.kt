package orrery.app.ui.table

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.ClockDigits
import orrery.app.ui.design.LocalExpanded
import orrery.app.ui.design.RunningTimer
import orrery.app.ui.design.TimeLine
import orrery.app.ui.design.countdown
import orrery.app.ui.design.standing
import orrery.game.Seat
import orrery.game.SeatId
import orrery.game.log.GameState
import orrery.game.round.activeSeat
import orrery.game.round.cardsOf
import orrery.game.round.nextSeat
import orrery.game.score.points
import orrery.game.setup.isEliminated

// While somebody has the turn, theirs is the only clock that runs.

/** The countdown of the turn, [size] high; what it counts stands beside it, above [aside]. */
@Composable
internal fun TurnClock(timer: RunningTimer, size: Dp, aside: @Composable () -> Unit) = Column {
    val type = MaterialTheme.typography
    val expanded = LocalExpanded.current
    Row(
        horizontalArrangement = Arrangement.spacedBy(if (expanded) 32.dp else 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TurnDigits(timer, size)
        Column {
            TurnStanding(timer, if (expanded) type.headlineMedium else type.titleLarge)
            aside()
        }
    }
    TurnLine(timer)
}

@Composable
internal fun TurnDigits(timer: RunningTimer, size: Dp) {
    timer.countdown?.let { ClockDigits(timer.game, it, size) }
}

@Composable
internal fun TurnStanding(timer: RunningTimer, style: TextStyle) {
    timer.countdown?.let(timer.game::standing)?.let { Text(it, maxLines = 1, style = style) }
}

@Composable
internal fun TurnLine(timer: RunningTimer) {
    val height = if (LocalExpanded.current) 8.dp else 4.dp
    timer.countdown?.let {
        TimeLine(timer.game, it, Modifier.padding(vertical = height / 2), height)
    }
}

/** What a seat's tile says of its time: its bank, and nothing without a [timer]. */
@Composable
internal fun timeOf(seat: SeatId, timer: RunningTimer?): String? = timer?.let { BANK + countdown(it.bank(seat)) }

internal const val BANK = "Bank "

/** What TalkBack says of a seat's tile, as one thing; the acts under it are said for themselves. */
internal fun spoken(state: GameState, seat: Seat, time: String?): String {
    val standing = when {
        state.isEliminated(seat.id) -> "eliminated"
        seat.id == state.activeSeat() -> "their turn"
        seat.id in state.round.passed -> "passed"
        seat.id == state.nextSeat() -> "next"
        else -> null
    }
    val points = state.points(seat.id).let { if (it == 1) "1 point" else "$it points" }
    if (state.isEliminated(seat.id)) return listOfNotNull(seat.name, standing, points).joinToString()
    val cards = state.cardsOf(seat.id).map {
        "${it.initiative} ${it.name}" + if (it.id in state.round.played) " (used)" else ""
    }
    val clock = time?.replaceFirstChar(Char::lowercase)
    return (listOfNotNull(seat.name, standing, points) + cards + listOfNotNull(clock)).joinToString()
}

/** On the name of whoever has the turn: a turn that moves is said, and not only a name. */
internal fun Modifier.turnOf(seat: Seat): Modifier = semantics {
    liveRegion = LiveRegionMode.Polite
    contentDescription = "${seat.name}'s turn"
}
