package orrery.app.ui.score

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import orrery.app.ui.design.IconAction
import orrery.app.ui.design.ListRow
import orrery.app.ui.design.OrreryIcons
import orrery.app.ui.design.SearchField
import orrery.app.ui.design.Section
import orrery.app.ui.design.grouped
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

/**
 * Lies over the screen on a scrim; the cross, back and a tap beside it close it. A window of its own, because what
 * opens it sits inside a scrolling column, and it takes the insets itself so that the keyboard does not cover it.
 */
@Composable
internal fun Sheet(
    title: String,
    onClose: () -> Unit,
    glyph: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            // The window fills the screen, so the platform sees no tap outside it.
            Box(Modifier.matchParentSize().pointerInput(onClose) { detectTapGestures { onClose() } })
            Surface(
                Modifier.safeDrawingPadding().padding(16.dp).widthIn(max = 640.dp).fillMaxWidth().grouped(),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.background,
            ) {
                Column(Modifier.padding(16.dp), Arrangement.spacedBy(8.dp)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        glyph?.invoke()
                        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                        IconAction(OrreryIcons.Close, "Close", onClose)
                    }
                    Column(
                        Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                        Arrangement.spacedBy(16.dp),
                        content = content,
                    )
                }
            }
        }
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
