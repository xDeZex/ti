package orrery.app.ui.agenda

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import orrery.app.ui.design.Chevron
import orrery.app.ui.design.ListRow
import orrery.app.ui.design.LocalExpanded
import orrery.app.ui.design.Padded
import orrery.app.ui.design.PrimaryButton
import orrery.app.ui.design.SeatChips
import orrery.app.ui.design.Section
import orrery.app.ui.design.Segments
import orrery.app.ui.design.Sheet
import orrery.game.SeatId
import orrery.game.agenda.Choice
import orrery.game.agenda.OpenAgenda
import orrery.game.agenda.onTable
import orrery.game.agenda.playRider
import orrery.game.log.Command
import orrery.game.log.GameState
import orrery.game.setup.seatsPlaying

/** What was played before the vote. A rider of either kind keeps its player from voting. */
private enum class Played(val label: String) {
    Imperial("Imperial Rider"),
    Rider("Other rider"),
    Prediction("Prediction only"),
}

/** A row of a group. */
@Composable
internal fun RiderButton(onRide: () -> Unit) = ListRow("Rider or prediction", onRide, trailing = { Chevron() })

@Composable
internal fun RiderSheet(state: GameState, open: OpenAgenda, onAct: (Command) -> Unit, onClose: () -> Unit) {
    var seat by remember { mutableStateOf<SeatId?>(null) }
    var prediction by remember { mutableStateOf<Choice?>(null) }
    var played by remember { mutableStateOf(Played.Rider) }
    val on = state.onTable()
    val rider = seat
    val outcome = prediction
    val imperial = played == Played.Imperial
    val bars = played == Played.Rider
    val awaited = when {
        rider == null -> "Choose who plays it"
        outcome == null -> "Choose the predicted outcome"
        else -> null
    }
    val add = @Composable {
        awaited?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        PrimaryButton(
            "Add",
            {
                if (rider != null && outcome != null) {
                    state.actOrClose({ playRider(rider, outcome, imperial, bars = bars, on = on) }, onAct, onClose)
                }
            },
            Modifier.fillMaxWidth(),
            enabled = awaited == null,
        )
    }
    Sheet("Rider or prediction", onClose, act = add) {
        Section("Who plays it?") {
            Padded { SeatChips(state.seatsPlaying(), { seat = it.id }, chosen = setOfNotNull(rider)) }
        }
        val perRow = if (LocalExpanded.current) 3 else 2
        Section("Predicted outcome") { Padded { Choosing(state, open, outcome, perRow) { prediction = it } } }
        Section("What is played?") {
            Padded { Segments(Played.entries, played, Played::label, { played = it }, Modifier.fillMaxWidth()) }
        }
    }
}
