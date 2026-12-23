package orrery.app.ui.score

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import orrery.app.ui.design.ListRow
import orrery.app.ui.design.SearchField
import orrery.app.ui.design.Section
import orrery.app.ui.design.Sheet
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
    SearchField(label, query, { query = it })
    val found = cards.filter { it.name.contains(query.trim(), ignoreCase = true) }
        .sortedWith(compareBy({ it.stage }, { it.name }))
    if (found.isNotEmpty()) {
        Section(null) {
            found.forEach { card -> ListRow(title(card), { onPick(card) }, support = card.condition) }
        }
    }
}
