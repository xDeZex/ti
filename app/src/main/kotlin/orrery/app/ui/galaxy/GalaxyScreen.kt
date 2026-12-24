package orrery.app.ui.galaxy

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import orrery.app.DraftSeed
import orrery.app.DraftedTable
import orrery.app.table
import orrery.app.ui.design.LocalLow
import orrery.app.ui.design.Segments
import orrery.app.ui.design.TopBar
import orrery.app.ui.design.grouped
import orrery.app.ui.design.sideMargin
import orrery.catalog.Catalog
import orrery.galaxy.Atlas

/**
 * [saved] is what [onDraft] was given last, so that the draft is there again. [draftFirst] opens on it, not the map,
 * and so does a draft that is running; [seed] is what the setup form that asked for it gives a draft not yet touched.
 */
@Composable
fun GalaxyScreen(
    catalog: Catalog,
    onBack: () -> Unit,
    saved: String? = null,
    onDraft: (String) -> Unit = {},
    onStartGame: (DraftedTable) -> Unit = {},
    draftFirst: Boolean = false,
    seed: DraftSeed? = null,
) {
    val atlas = remember(catalog) { Atlas(catalog) }
    // Whether the draft is what was opened, so that nothing of the galaxy was seen before it.
    val direct = rememberSaveable { draftFirst || DraftState.read(saved)?.running == true }
    var drafting by rememberSaveable { mutableStateOf(direct) }
    // Keeps each of the two while the other is in front of it.
    val kept = rememberSaveableStateHolder()
    if (drafting) {
        kept.SaveableStateProvider("draft") {
            val toMap = { drafting = false }
            // Back leads to what was seen before the draft: the map, or the screen that asked for the draft.
            DraftScreen(atlas, saved, seed, onDraft, toMap, onBack = if (direct) onBack else toMap) {
                onStartGame(it.table(catalog))
            }
        }
    } else {
        kept.SaveableStateProvider("map") { MapScreen(atlas, onBack, onMode = { drafting = it }) }
    }
}

/** The top that the map and the draft share, so that changing between them moves nothing. */
@Composable
internal fun GalaxyTop(drafting: Boolean, onMode: (Boolean) -> Unit, onBack: () -> Unit) {
    val title: @Composable () -> Unit = { TopBar("Galaxy and draft", onBack) }
    val modes: @Composable (Modifier) -> Unit = { modifier ->
        Segments(
            listOf(false, true),
            drafting,
            { if (it) "Draft" else "Map" },
            onMode,
            modifier.padding(horizontal = sideMargin()).widthIn(max = 640.dp).fillMaxWidth().grouped(),
        )
    }
    // A low window has the width for both on one line, but not the height for two.
    if (LocalLow.current) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { title() }
            modes(Modifier.weight(1f))
        }
    } else {
        Column {
            title()
            modes(Modifier.padding(bottom = 8.dp))
        }
    }
}
