package orrery.app.ui.galaxy

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import kotlinx.coroutines.launch
import orrery.app.ui.design.ListRow
import orrery.app.ui.design.LocalExpanded
import orrery.app.ui.design.OrreryIcons
import orrery.app.ui.design.Padded
import orrery.app.ui.design.ScrollingPane
import orrery.app.ui.design.Section
import orrery.app.ui.design.TextAction
import orrery.app.ui.design.Window
import orrery.app.ui.design.fieldColors
import orrery.app.ui.design.tappable
import orrery.galaxy.Atlas
import orrery.galaxy.Tile
import orrery.galaxy.parseMapString
import orrery.galaxy.pullList

/** Far more than a map string needs; much longer text would not fit in the saved state. */
private const val MAP_STRING_LIMIT = 2000

@Composable
internal fun MapScreen(atlas: Atlas, onBack: () -> Unit, onMode: (Boolean) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    val map = remember(text) { atlas.parseMapString(text) }
    val pull = remember(map) { map.pullList(atlas) }
    var showPull by rememberSaveable { mutableStateOf(false) }
    // The text may have changed under a restored position.
    val selection = rememberBoardSelection(atlas) { map.spaces.getOrNull(it) }
    val tile = selection.tile
    val window = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.toSize().toDpSize() }

    // The window, not the page, decides where the details go: they are pinned outside the page.
    Window {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            GalaxyTop(drafting = false, onMode, onBack)
            BoxWithConstraints(Modifier.weight(1f)) {
                // The page's padding is what the map cannot use of this height.
                val mapHeight = maxHeight - 32.dp
                ScrollingPane { expanded ->
                    val input: @Composable () -> Unit = {
                        MapStringInput(
                            text,
                            onChange = {
                                text = it.take(MAP_STRING_LIMIT)
                                selection.position = null
                            },
                        ) {
                            if (map.spaces.isNotEmpty()) {
                                ListRow(
                                    if (showPull) "Hide pull list" else "Pull list",
                                    { showPull = !showPull },
                                    trailing = {
                                        Icon(OrreryIcons.ChevronDown, contentDescription = null, Modifier.size(20.dp))
                                    },
                                )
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
                            HexBoard(map, atlas, selection, maxHeight, modifier)
                        }
                    }
                    if (expanded) {
                        Row(horizontalArrangement = Arrangement.spacedBy(48.dp)) {
                            Column(Modifier.width(360.dp), Arrangement.spacedBy(24.dp)) {
                                input()
                                if (tile != null) TileDetails(tile, onClose = { selection.position = null })
                            }
                            galaxy(Modifier.weight(1f), mapHeight)
                        }
                    } else {
                        input()
                        galaxy(Modifier.fillMaxWidth(), Dp.Infinity)
                    }
                }
            }
            if (!LocalExpanded.current && tile != null) {
                TileSheet(tile, maxHeight = window.height * 0.45f, onClose = { selection.position = null })
            }
        }
    }
}

/** The details pinned under the page, which scrolls above them, so the map stays usable. */
@Composable
private fun TileSheet(tile: Tile, maxHeight: Dp, onClose: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.heightIn(max = maxHeight)) {
            HorizontalDivider()
            // Another tile starts at its top.
            key(tile.id) {
                TileDetails(
                    tile,
                    onClose,
                    Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 24.dp, vertical = 16.dp),
                )
            }
        }
    }
}

@Composable
private fun MapStringInput(text: String, onChange: (String) -> Unit, rows: @Composable () -> Unit) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val paste: () -> Unit = {
        scope.launch {
            val clip = clipboard.getClipEntry()?.clipData
            clip?.getItemAt(0)?.text?.let { onChange(it.toString()) }
        }
    }
    Section("Map string", action = { TextAction("Paste", paste) }) {
        Padded {
            OutlinedTextField(
                value = text,
                onValueChange = onChange,
                modifier = Modifier.fillMaxWidth().tappable(),
                label = { Text("Map string") },
                maxLines = 3,
                colors = fieldColors(),
            )
        }
        rows()
    }
}
