package orrery.app.ui.score

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.ListRow
import orrery.app.ui.design.SearchField
import orrery.app.ui.design.Section
import orrery.app.ui.design.Sheet
import orrery.app.ui.design.isCrowded
import orrery.catalog.Objective
import orrery.game.log.GameState
import orrery.game.score.unrevealed

/** The next public card, searched for in a sheet; the status step opens it through Nav as Score does itself. */
@Composable
fun RevealPicker(state: GameState, onPick: (Objective) -> Unit, onClose: () -> Unit) {
    Sheet("Reveal an objective", onClose) {
        CardRows("Search objectives", state.unrevealed(), { "${it.name} · stage ${it.stage}" }, onPick)
    }
}

/** A search field and the cards it leaves as rows, stage I first. */
@Composable
internal fun CardRows(
    label: String,
    cards: List<Objective>,
    title: (Objective) -> String,
    onPick: (Objective) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val found = cards.filter { it.name.contains(query.trim(), ignoreCase = true) }
        .sortedWith(compareBy({ it.stage }, { it.name }))
    // Over the keyboard of a phone on its side there is no height for a match under the field: it stands beside it. One
    // layout for both, or the field would lose the focus as the keyboard comes.
    val beside = isCrowded()
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        maxItemsInEachRow = if (beside) 2 else 1,
    ) {
        Box(Modifier.weight(1f)) { SearchField(label, query, { query = it }) }
        if (found.isNotEmpty()) {
            Box(Modifier.weight(1f)) {
                Section(null) {
                    found.forEach { card -> ListRow(title(card), { onPick(card) }, support = card.condition) }
                }
            }
        }
    }
}
