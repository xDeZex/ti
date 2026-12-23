package orrery.app.ui.galaxy

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import kotlinx.coroutines.launch
import orrery.app.DraftedTable
import orrery.app.table
import orrery.app.ui.design.LocalExpanded
import orrery.app.ui.design.Page
import orrery.app.ui.design.QuietButton
import orrery.app.ui.design.Window
import orrery.app.ui.design.tappable
import orrery.catalog.Catalog
import orrery.galaxy.Atlas
import orrery.galaxy.Tile
import orrery.galaxy.parseMapString
import orrery.galaxy.pullList

/** Far more than a map string needs; much longer text would not fit in the saved state. */
private const val MAP_STRING_LIMIT = 2000

/** [saved] is what [onDraft] was given last, so that the draft is there again. */
@Composable
fun GalaxyScreen(
    catalog: Catalog,
    onBack: () -> Unit,
    saved: String? = null,
    onDraft: (String) -> Unit = {},
    onStartGame: (DraftedTable) -> Unit = {},
) {
    val atlas = remember(catalog) { Atlas(catalog) }
    var drafting by rememberSaveable { mutableStateOf(false) }
    // Keeps each of the two while the other is in front of it.
    val kept = rememberSaveableStateHolder()
    if (drafting) {
        BackHandler { drafting = false }
        kept.SaveableStateProvider("draft") {
            DraftScreen(atlas, saved, onDraft, onBack = { drafting = false }) { onStartGame(it.table(catalog)) }
        }
    } else {
        kept.SaveableStateProvider("map") { MapScreen(atlas, onBack, onDraft = { drafting = true }) }
    }
}

@Composable
private fun MapScreen(atlas: Atlas, onBack: () -> Unit, onDraft: () -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    // The board position whose tile is shown.
    var selected by rememberSaveable { mutableStateOf<Int?>(null) }
    val map = remember(text) { atlas.parseMapString(text) }
    val pull = remember(map) { map.pullList(atlas) }
    var showPull by rememberSaveable { mutableStateOf(false) }
    val tile = selected?.let { map.spaces.getOrNull(it)?.tile }?.let { atlas[it] }
    BackHandler(enabled = tile != null) { selected = null }
    val window = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.toSize().toDpSize() }

    // The window, not the page, decides where the details go: they are pinned outside the page.
    Window {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f)) {
                Page { expanded ->
                    val input: @Composable () -> Unit = {
                        QuietButton("Back", onBack)
                        Text("Galaxy map", style = MaterialTheme.typography.headlineMedium)
                        QuietButton("Draft", onDraft)
                        MapStringInput(
                            text,
                            onChange = {
                                text = it.take(MAP_STRING_LIMIT)
                                selected = null
                            },
                        ) {
                            if (map.spaces.isNotEmpty()) {
                                QuietButton(if (showPull) "Hide pull list" else "Pull list", { showPull = !showPull })
                            }
                        }
                        if (pull.unknown.isNotEmpty()) {
                            Text(
                                "Unknown tiles: ${pull.unknown.joinToString()}",
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                        if (map.spaces.isNotEmpty() && showPull) PullListSection(pull)
                    }
                    val galaxy: @Composable (Modifier, Dp) -> Unit = { modifier, maxHeight ->
                        if (map.spaces.isEmpty()) {
                            Text("Paste a map string to see the galaxy.", modifier)
                        } else {
                            HexMap(map, atlas, selected, { selected = it }, maxHeight, modifier)
                        }
                    }
                    if (expanded) {
                        Row(horizontalArrangement = Arrangement.spacedBy(48.dp)) {
                            Column(Modifier.width(360.dp), Arrangement.spacedBy(16.dp)) {
                                input()
                                if (tile != null) TileDetails(tile, onClose = { selected = null })
                            }
                            // The page's padding is what the map cannot use of the window's height.
                            galaxy(Modifier.weight(1f), window.height - 96.dp)
                        }
                    } else {
                        input()
                        galaxy(Modifier.fillMaxWidth(), Dp.Infinity)
                    }
                }
            }
            if (!LocalExpanded.current && tile != null) {
                TileSheet(tile, maxHeight = window.height * 0.45f, onClose = { selected = null })
            }
        }
    }
}

/** The details pinned under the page, which scrolls above them, so the map stays usable. */
@Composable
private fun TileSheet(tile: Tile, maxHeight: Dp, onClose: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.heightIn(max = maxHeight)) {
            HorizontalDivider()
            // Another tile starts at its top.
            key(tile.id) {
                TileDetails(
                    tile,
                    onClose,
                    Modifier
                        .verticalScroll(rememberScrollState())
                        .navigationBarsPadding()
                        .padding(horizontal = 24.dp, vertical = 16.dp),
                )
            }
        }
    }
}

@Composable
private fun MapStringInput(text: String, onChange: (String) -> Unit, actions: @Composable () -> Unit) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    OutlinedTextField(
        value = text,
        onValueChange = onChange,
        modifier = Modifier.fillMaxWidth().tappable(),
        label = { Text("Map string") },
        maxLines = 3,
    )
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        QuietButton("Paste", {
            scope.launch {
                val clip = clipboard.getClipEntry()?.clipData
                clip?.getItemAt(0)?.text?.let { onChange(it.toString()) }
            }
        })
        actions()
    }
}
