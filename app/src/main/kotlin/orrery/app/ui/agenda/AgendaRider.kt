package orrery.app.ui.agenda

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import kotlinx.serialization.json.Json
import orrery.app.ui.design.Chevron
import orrery.app.ui.design.ListRow
import orrery.app.ui.design.LocalExpanded
import orrery.app.ui.design.Padded
import orrery.app.ui.design.PrimaryButton
import orrery.app.ui.design.SeatChips
import orrery.app.ui.design.Section
import orrery.app.ui.design.Segments
import orrery.app.ui.design.Sheet
import orrery.app.ui.design.isTextLarge
import orrery.catalog.speakerRider
import orrery.game.SeatId
import orrery.game.agenda.Choice
import orrery.game.agenda.OpenAgenda
import orrery.game.agenda.onTable
import orrery.game.agenda.playRider
import orrery.game.log.Command
import orrery.game.log.GameState
import orrery.game.setup.seatsPlaying

/** What was played before the vote. A rider of any kind keeps its player from voting. */
private enum class Played(val label: String) {
    Imperial("Imperial Rider"),
    Politics("Politics Rider"),
    Rider("Other rider"),
    Prediction("Prediction only"),
}

/** A rider as it is made up. */
@Stable
private class RiderDraft {
    var seat by mutableStateOf<SeatId?>(null)
    var prediction by mutableStateOf<Choice?>(null)
    var played by mutableStateOf(Played.Rider)

    companion object {
        /** What was made up for another [agenda] is not brought back. */
        fun saver(agenda: String) = listSaver<RiderDraft, String?>(
            save = {
                listOf(agenda, it.seat?.index?.toString(), Json.encodeToString(it.prediction), it.played.name)
            },
            restore = { (of, seat, prediction, played) ->
                if (of != agenda) return@listSaver null
                RiderDraft().also {
                    it.seat = seat?.let { index -> SeatId(index.toInt()) }
                    it.prediction = prediction?.let { text -> Json.decodeFromString<Choice?>(text) }
                    it.played = Played.valueOf(checkNotNull(played))
                }
            },
        )
    }
}

/** Whether the sheet for a rider on [open] is up. A rider that is added changes the agenda, which closes it. */
@Composable
internal fun rememberRiding(open: OpenAgenda): MutableState<Boolean> {
    val agenda = open.toString()
    val saver = Saver<MutableState<Boolean>, String>(
        save = { agenda.takeIf { _ -> it.value } },
        restore = { of -> mutableStateOf(true).takeIf { of == agenda } },
    )
    return rememberSaveable(agenda, saver = saver) { mutableStateOf(false) }
}

/** A row of a group. */
@Composable
internal fun RiderButton(onRide: () -> Unit, modifier: Modifier = Modifier) =
    ListRow("Rider or prediction", onRide, modifier, trailing = { Chevron() })

@Composable
internal fun RiderSheet(state: GameState, open: OpenAgenda, onAct: (Command) -> Unit, onClose: () -> Unit) {
    val agenda = open.toString()
    val draft = rememberSaveable(agenda, saver = RiderDraft.saver(agenda)) { RiderDraft() }
    val on = state.onTable()
    val rider = draft.seat
    val outcome = draft.prediction
    val played = draft.played
    val imperial = played == Played.Imperial
    val name = if (played == Played.Politics) state.setup.ruleset.speakerRider() else ""
    val bars = played != Played.Prediction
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
                    state.actOrClose({ playRider(rider, outcome, imperial, name, bars, on) }, onAct, onClose)
                }
            },
            Modifier.fillMaxWidth(),
            enabled = awaited == null,
        )
    }
    Sheet("Rider or prediction", onClose, act = add) {
        Section("Who plays it?") {
            Padded { SeatChips(state.seatsPlaying(), { draft.seat = it.id }, chosen = setOfNotNull(rider)) }
        }
        val perRow = if (LocalExpanded.current) 3 else 2
        Section("Predicted outcome") { Padded { Choosing(state, open, outcome, perRow) { draft.prediction = it } } }
        Section("What is played?") {
            Padded {
                // No more beside each other than leave their words whole.
                val across = (if (LocalExpanded.current) 4 else 2) / (if (isTextLarge()) 2 else 1)
                Played.entries.chunked(across).forEach { row ->
                    val held = played.takeIf { it in row }
                    Segments(row, held, Played::label, { draft.played = it }, Modifier.fillMaxWidth())
                }
            }
        }
    }
}
