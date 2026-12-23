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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.ClockDigits
import orrery.app.ui.design.LocalExpanded
import orrery.app.ui.design.RunningTimer
import orrery.app.ui.design.TimeLine
import orrery.app.ui.design.countdown
import orrery.app.ui.design.standing
import orrery.game.SeatId
import orrery.game.clock.seatTime
import orrery.game.log.GameState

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

/** What a seat's tile says of its time: its bank where there is a [timer], else how long it has had the move. */
@Composable
internal fun timeOf(state: GameState, seat: SeatId, now: Long, timer: RunningTimer?): String =
    if (timer == null) spell(state.seatTime(seat, now)) else "Bank ${countdown(timer.bank(seat))}"
