package orrery.app.ui.players

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.QuietButton
import orrery.app.ui.design.ScrollingPane
import orrery.app.ui.design.SeatGlyph
import orrery.app.ui.design.SeatTile
import orrery.app.ui.design.label
import orrery.app.ui.design.tappable
import orrery.game.Seat
import orrery.game.SeatId
import orrery.game.log.Command
import orrery.game.log.GameState
import orrery.game.round.activeSeat
import orrery.game.setup.isEliminated
import orrery.game.sheet.Counter
import orrery.game.sheet.count
import orrery.game.sheet.ownedTechs

/**
 * The seats and their sheets: one at a time on a narrow window, two side by side on a wide one. [initial] is the seat
 * to open on, for whoever came here by tapping one.
 */
@Composable
fun PlayersScreen(state: GameState, onAct: (Command) -> Unit, initial: SeatId? = null) = ScrollingPane { expanded ->
    if (expanded) TwoSeats(state, onAct, initial) else OneSeat(state, onAct, initial)
}

@Composable
private fun OneSeat(state: GameState, onAct: (Command) -> Unit, initial: SeatId?) {
    var open by rememberSaveable { mutableStateOf(initial?.index) }
    val seat = open?.let { state.setup.seats.getOrNull(it) }
    BackHandler(enabled = seat != null) { open = null }
    if (seat == null) {
        state.setup.seats.forEach { SeatEntry(state, it) { open = it.id.index } }
    } else {
        QuietButton("All players", { open = null })
        Text(seat.name, style = MaterialTheme.typography.headlineLarge)
        key(seat.id) { SheetView(state, seat, onAct) }
    }
}

@Composable
private fun SeatEntry(state: GameState, seat: Seat, onOpen: () -> Unit) {
    SeatTile(
        seat,
        active = seat.id == state.activeSeat(),
        passed = seat.id in state.round.passed,
        Modifier.fillMaxWidth().clickable(onClick = onOpen),
        out = state.isEliminated(seat.id),
    ) {
        val goods = state.count(seat.id, Counter.TradeGoods)
        val techs = state.ownedTechs(seat.id).size
        Text("$goods TG · $techs tech", style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun TwoSeats(state: GameState, onAct: (Command) -> Unit, initial: SeatId?) {
    var left by rememberSaveable { mutableStateOf(initial?.index ?: 0) }
    var right by rememberSaveable { mutableStateOf(if (left == 1) 0 else 1) }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(32.dp)) {
        SeatColumn(state, left, "Left", { left = it }, onAct, Modifier.weight(1f))
        SeatColumn(state, right, "Right", { right = it }, onAct, Modifier.weight(1f))
    }
}

@Composable
private fun SeatColumn(
    state: GameState,
    shown: Int,
    side: String,
    onShow: (Int) -> Unit,
    onAct: (Command) -> Unit,
    modifier: Modifier,
) {
    val seat = state.setup.seats.getOrNull(shown) ?: return
    Column(modifier, Arrangement.spacedBy(16.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            state.setup.seats.forEach {
                FilterChip(
                    selected = it.id == seat.id,
                    onClick = { onShow(it.id.index) },
                    label = { Text(state.label(it), style = MaterialTheme.typography.titleMedium) },
                    modifier = Modifier
                        .tappable()
                        .semantics { contentDescription = "$side: ${it.name}" },
                    leadingIcon = { SeatGlyph(it.color) },
                )
            }
        }
        key(seat.id) { SheetView(state, seat, onAct) }
    }
}
