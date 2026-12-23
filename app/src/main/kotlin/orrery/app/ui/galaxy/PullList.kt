package orrery.app.ui.galaxy

import androidx.compose.runtime.Composable
import orrery.app.ui.design.ListRow
import orrery.app.ui.design.Section
import orrery.galaxy.PullList

/** The tiles to take out, box by box. */
@Composable
internal fun PullListSection(list: PullList) {
    Section("Tiles to take out: ${list.count}") {
        list.boxes.forEach { box ->
            Ids("${box.box.label} (${box.ids.size})", box.ids)
        }
        if (list.unknown.isNotEmpty()) Ids("Not in the catalog (${list.unknown.size})", list.unknown)
    }
}

@Composable
private fun Ids(title: String, ids: List<String>) = ListRow(title, onClick = null, support = ids.joinToString())
