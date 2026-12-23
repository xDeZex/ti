package orrery.app.ui.score

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import orrery.app.ui.design.QuietButton
import orrery.app.ui.design.SearchField
import orrery.catalog.Objective

/** Objective cards to pick one from, stage I first, narrowed by what is typed. */
@Composable
internal fun CardSearch(
    label: String,
    cards: List<Objective>,
    title: (Objective) -> String,
    onClose: () -> Unit,
    onPick: (Objective) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    SearchField(label, query, { query = it })
    QuietButton("Close", onClose)
    cards.filter { it.name.contains(query.trim(), ignoreCase = true) }
        .sortedWith(compareBy({ it.stage }, { it.name }))
        .forEach { card ->
            QuietButton(title(card), { onPick(card) }, Modifier.fillMaxWidth())
        }
}
