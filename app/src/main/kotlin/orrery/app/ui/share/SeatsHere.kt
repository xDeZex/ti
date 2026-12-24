package orrery.app.ui.share

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import orrery.app.Claims
import orrery.app.ui.design.Chevron
import orrery.app.ui.design.ListRow
import orrery.app.ui.design.OrreryIcons
import orrery.app.ui.design.Padded
import orrery.app.ui.design.PrimaryButton
import orrery.app.ui.design.SeatChips
import orrery.app.ui.design.SecondaryButton
import orrery.app.ui.design.Section
import orrery.app.ui.design.grouped
import orrery.app.wakesOnTouch
import orrery.game.Seat
import orrery.game.SeatId

/** Marks the cue that there is more to scroll to. */
internal const val MORE_BELOW = "more below"

/** Asked once after joining a game. Whatever closes it is an answer, and it can be changed under Several devices. */
@Composable
fun SeatsPrompt(seats: List<Seat>, elsewhere: Set<SeatId>, onAnswer: (Set<SeatId>) -> Unit) {
    var chosen by rememberSaveable { mutableStateOf(emptyList<Int>()) }
    val answer = { onAnswer(chosen.map(::SeatId).toSet()) }
    AlertDialog(
        onDismissRequest = answer,
        modifier = Modifier.wakesOnTouch().padding(horizontal = 16.dp).grouped(),
        // The platform tries a narrower window first at every layout: names wrap otherwise there, and the scroll jumps.
        properties = DialogProperties(usePlatformDefaultWidth = false),
        title = { Text(question()) },
        text = {
            val scroll = rememberScrollState()
            Column {
                Column(Modifier.weight(1f, fill = false).verticalScroll(scroll), Arrangement.spacedBy(16.dp)) {
                    Text("It says when it is their turn. Everyone can still tap everything.")
                    Seats(seats, chosen.map(::SeatId).toSet(), elsewhere) { now -> chosen = now.map { it.index } }
                }
                // As on a sheet: a line and a chevron while more names are below.
                if (scroll.canScrollForward) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    Icon(
                        OrreryIcons.ChevronDown,
                        null,
                        Modifier.size(16.dp).align(Alignment.CenterHorizontally).testTag(MORE_BELOW),
                    )
                }
            }
        },
        confirmButton = { PrimaryButton("Done", answer, enabled = chosen.isNotEmpty()) },
        dismissButton = { SecondaryButton("Nobody", { onAnswer(emptySet()) }) },
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    )
}

/** Leads to the question below from where it may be looked for first. */
@Composable
fun SeatsElsewhere(onOpen: () -> Unit) = Section(null) {
    ListRow(question(), onOpen, support = "Under Several devices", trailing = { Chevron() })
}

/** The same question, to be answered anew at any time. For [onAllowCalls] see [DevicesScreen]. */
@Composable
internal fun SeatsHere(
    seats: List<Seat>,
    claims: Claims,
    onClaim: (Set<SeatId>) -> Unit,
    modifier: Modifier,
    onAllowCalls: (() -> Unit)?,
) {
    val silent = onAllowCalls.takeIf { claims.mine.isNotEmpty() }
    Section(question(), modifier) {
        Padded {
            Seats(seats, claims.mine, claims.elsewhere, onClaim)
            Paragraph(
                when {
                    claims.mine.isEmpty() -> "Nobody in particular: it is the shared table."

                    silent != null ->
                        "It says when it is their turn, but only while Orrery is open. Everyone can still tap everything."

                    else -> "It says when it is their turn. Everyone can still tap everything."
                },
            )
        }
        silent?.let { ListRow("Allow notifications", it, support = "To be called while Orrery is not open") }
    }
}

@Composable
private fun Seats(seats: List<Seat>, mine: Set<SeatId>, elsewhere: Set<SeatId>, onChange: (Set<SeatId>) -> Unit) =
    SeatChips(
        seats,
        { onChange(if (it.id in mine) mine - it.id else mine + it.id) },
        chosen = mine,
        hint = { "on another device".takeIf { _ -> it.id in elsewhere } },
        description = { if (it.id in elsewhere) "${it.name}, on another device" else it.name },
    )

@Composable
private fun question(): String = "Who plays on this ${deviceWord()}?"

/** Android's own line between a phone and a tablet, whichever way it is held. */
@Composable
internal fun deviceWord(): String = if (LocalConfiguration.current.smallestScreenWidthDp >= 600) "tablet" else "phone"
