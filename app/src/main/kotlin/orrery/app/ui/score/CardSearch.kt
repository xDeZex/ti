package orrery.app.ui.score

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import orrery.app.ui.design.QuietButton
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
    OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), label = { Text(label) })
    QuietButton("Close", onClose)
    cards.filter { it.name.contains(query.trim(), ignoreCase = true) }
        .sortedWith(compareBy({ it.stage }, { it.name }))
        .forEach { card ->
            QuietButton(title(card), { onPick(card) }, Modifier.fillMaxWidth())
        }
}
