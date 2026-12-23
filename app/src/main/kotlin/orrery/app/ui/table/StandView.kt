package orrery.app.ui.table

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import orrery.app.ui.design.LocalExpanded
import orrery.app.ui.design.PrimaryButton
import orrery.app.ui.design.QuietButton
import orrery.app.ui.design.SeatGlyph
import orrery.app.ui.design.SeatTile
import orrery.game.Seat
import orrery.game.clock.seatTime
import orrery.game.log.Command
import orrery.game.log.GameState
import orrery.game.round.activeSeat
import orrery.game.round.endTurn
import orrery.game.round.nextSeat
import orrery.game.round.pass
import orrery.game.round.play
import orrery.game.round.seatsInOrder
import orrery.game.round.unplayedCards
import orrery.game.score.points
import orrery.game.setup.isEliminated
import orrery.game.setup.nameOf
import orrery.game.setup.seat

/** One reading direction, for a screen that stands: the active seat as large as it fits, and everyone's points. */
@Composable
internal fun StandView(state: GameState, now: Long, onAct: (Command) -> Unit) {
    val active = state.activeSeat()?.let(state::seat) ?: return
    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp)) {
        if (maxWidth > maxHeight) {
            Row(Modifier.fillMaxSize(), Arrangement.spacedBy(24.dp)) {
                Column(Modifier.weight(3f).fillMaxHeight(), Arrangement.SpaceBetween) {
                    Turn(state, active, now)
                    TurnButtons(state, active, onAct)
                }
                Seats(state, now, Modifier.weight(2f).fillMaxHeight())
            }
        } else {
            Column(Modifier.fillMaxSize(), Arrangement.spacedBy(8.dp)) {
                Turn(state, active, now)
                Seats(state, now, Modifier.weight(1f))
                TurnButtons(state, active, onAct)
            }
        }
    }
}

@Composable
private fun Turn(state: GameState, active: Seat, now: Long) = Column {
    val expanded = LocalExpanded.current
    val type = MaterialTheme.typography
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        SeatGlyph(active.color, Modifier.size(if (expanded) 96.dp else 56.dp))
        Text(
            active.name,
            color = MaterialTheme.colorScheme.primary,
            autoSize = if (expanded) TextAutoSize.StepBased(72.sp, 220.sp) else TextAutoSize.StepBased(40.sp, 96.sp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = type.displayLarge.copy(lineHeight = 1.em),
        )
    }
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        val glance = if (expanded) type.displayLarge.copy(fontSize = 72.sp, lineHeight = 80.sp) else type.displaySmall
        Text("${state.points(active.id)} VP", style = glance)
        Text(spell(state.seatTime(active.id, now)), style = glance)
        Text("Round ${state.round.number}", style = glance)
    }
}

@Composable
private fun Seats(state: GameState, now: Long, modifier: Modifier) =
    Column(modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(4.dp)) {
        val expanded = LocalExpanded.current
        val type = MaterialTheme.typography
        state.seatsInOrder().forEach { seat ->
            val out = state.isEliminated(seat.id)
            SeatTile(
                seat,
                active = seat.id == state.activeSeat(),
                passed = seat.id in state.round.passed,
                Modifier.fillMaxWidth(),
                out = out,
            ) {
                if (!out) {
                    Text(
                        spell(state.seatTime(seat.id, now)),
                        style = if (expanded) type.headlineSmall else type.titleMedium,
                    )
                }
                Text("${state.points(seat.id)}", style = if (expanded) type.displayMedium else type.headlineMedium)
            }
        }
    }

@Composable
private fun TurnButtons(state: GameState, active: Seat, onAct: (Command) -> Unit) =
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val unplayed = state.unplayedCards(active.id)
        if (unplayed.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                unplayed.forEach { card ->
                    QuietButton("Play ${card.name}", { onAct { play(card.id) } }, Modifier.weight(1f))
                }
            }
        }
        val tall = Modifier.height(if (LocalExpanded.current) 96.dp else 72.dp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            QuietButton("Pass", { onAct { pass(active.id) } }, tall.weight(1f))
            PrimaryButton(
                state.nextSeat()?.let { "Next: ${state.nameOf(it)}" } ?: "End turn",
                { onAct { endTurn(active.id) } },
                tall.weight(2f),
                MaterialTheme.typography.headlineMedium,
            )
        }
    }
