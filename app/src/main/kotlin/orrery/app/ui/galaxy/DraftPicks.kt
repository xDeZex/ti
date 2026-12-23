package orrery.app.ui.galaxy

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.QuietButton
import orrery.galaxy.Atlas
import orrery.galaxy.Draft
import orrery.galaxy.Faction
import orrery.galaxy.FactionPick
import orrery.galaxy.PLAYERS
import orrery.galaxy.Pick
import orrery.galaxy.PositionPick
import orrery.galaxy.SlicePick

/** Whose turn it is and what is left to take. */
@Composable
internal fun DraftPicks(
    atlas: Atlas,
    draft: Draft,
    expanded: Boolean,
    onBack: () -> Unit,
    onPick: (Pick) -> Unit,
    onLeave: () -> Unit,
) {
    val name = draft.settings::name
    val status: @Composable () -> Unit = {
        QuietButton("Back", onBack)
        Text("Order: ${draft.order.joinToString { name(it) }}, then back and forth")
        Hands(draft)
        QuietButton("Change setup", onLeave)
    }
    val choices: @Composable () -> Unit = {
        Heading("Table position")
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            (1..PLAYERS).forEach { position ->
                val label = if (position == 1) "1 · Speaker" else "$position"
                Choice(draft, PositionPick(position), label, onPick)
            }
        }
        Heading("Faction")
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            draft.pool.forEach { FactionChoices(draft, it, onPick) }
        }
        Heading("Slice")
        draft.slices.forEachIndexed { index, slice ->
            SliceCard(atlas, index, slice) { Choice(draft, SlicePick(index), "Take slice ${index + 1}", onPick) }
        }
    }
    Columns(expanded, status, choices)
}

/** A button for [pick], which names who has it once it is gone. */
@Composable
private fun Choice(draft: Draft, pick: Pick, label: String, onPick: (Pick) -> Unit) {
    val taker = draft.takenBy(pick)
    val text = if (taker == null) label else "$label · ${draft.settings.name(taker)}"
    PickButton(text, draft.allows(pick), { onPick(pick) })
}

/** One button for [faction]; for one that borrows and is still free, one for each home it may choose. */
@Composable
private fun FactionChoices(draft: Draft, faction: Faction, onPick: (Pick) -> Unit) {
    val lenders = draft.lendersOf(faction)
    if (lenders.isEmpty() || draft.takenBy(FactionPick(faction.id)) != null) {
        Choice(draft, FactionPick(faction.id), faction.name, onPick)
    } else {
        lenders.forEach {
            Choice(draft, FactionPick(faction.id, it.id), "${faction.name}, home of ${it.name}", onPick)
        }
    }
}

/** The faction's name, with whose home it plays on if that is another's. */
internal fun Draft.nameWithHome(faction: Faction): String {
    val lender = homeOf(faction)?.takeIf { it != faction } ?: return faction.name
    return "${faction.name}, home of ${lender.name}"
}

/** What each player holds, in picking order. */
@Composable
private fun Hands(draft: Draft) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        draft.order.forEach { player ->
            val hand = draft.hand(player)
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
                Text(draft.settings.name(player), style = MaterialTheme.typography.titleMedium)
                val held = listOfNotNull(
                    hand.position?.let { "position $it" },
                    hand.faction?.let(draft::nameWithHome),
                    hand.slice?.let { "slice ${it + 1}" },
                )
                Text(held.joinToString().ifEmpty { "nothing yet" }, Modifier.weight(1f))
            }
        }
    }
}
