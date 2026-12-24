package orrery.app.ui.frontier

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.ListRow
import orrery.app.ui.design.OrreryIcons
import orrery.app.ui.design.Padded
import orrery.app.ui.design.SeatChips
import orrery.app.ui.design.SeatGlyph
import orrery.app.ui.design.Section
import orrery.app.ui.design.unlessReadOnly
import orrery.game.Seat
import orrery.game.frontier.claimSlice
import orrery.game.frontier.expedition
import orrery.game.log.Command
import orrery.game.log.GameState
import orrery.game.setup.isEliminated
import orrery.game.setup.seatsPlaying

/** A tap on a slice asks who, right under it, and a tap on the player claims it. Back closes the question. */
@Composable
internal fun Expedition(state: GameState, onAct: (Command) -> Unit) {
    val slices = state.expedition()
    // The id of the slice that is asking who claims it.
    var asking by rememberSaveable { mutableStateOf<String?>(null) }
    BackHandler(enabled = asking != null) { asking = null }

    Text(
        "${slices.count { it.claimant != null }} of ${slices.size} slices claimed. " +
            "One may be claimed at the end of a turn.",
        style = MaterialTheme.typography.bodyLarge,
    )
    Section("Slices") {
        slices.forEach { (slice, claimant) ->
            val id = slice.id
            val ask = unlessReadOnly { asking = if (asking == id.value) null else id.value }
            ListRow(
                slice.name,
                onClick = ask,
                support = slice.cost,
                trailing = {
                    Holder(claimant, claimant != null && state.isEliminated(claimant.id))
                    if (ask != null) Icon(OrreryIcons.ChevronDown, contentDescription = null, Modifier.size(20.dp))
                },
                selected = asking == id.value,
            )
            if (asking == id.value) {
                Padded {
                    SeatChips(
                        state.seatsPlaying().filter { it != claimant },
                        onChoose = { seat ->
                            asking = null
                            onAct { claimSlice(seat.id, id, from = claimant?.id) }
                        },
                        description = { "${it.name} claims ${slice.name}" },
                    )
                }
            }
        }
    }
}

/** Who has a slice, with their glyph, or that nobody has. An eliminated seat is [out] and says so. */
@Composable
private fun Holder(seat: Seat?, out: Boolean) {
    val type = MaterialTheme.typography
    if (seat == null) {
        Text("Free", style = type.bodyLarge)
        return
    }
    // A long name leaves the slice its width.
    Row(Modifier.widthIn(max = 160.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        SeatGlyph(seat.color, Modifier.size(20.dp))
        Column {
            Text(seat.name, maxLines = 2, overflow = TextOverflow.Ellipsis, style = type.titleMedium)
            if (out) Text("Eliminated", style = type.bodyMedium)
        }
    }
}
