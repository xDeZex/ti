package orrery.app.ui.galaxy

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import orrery.app.ui.design.grouped
import orrery.galaxy.Atlas
import orrery.galaxy.GalaxyMap
import orrery.galaxy.Space
import orrery.galaxy.Tile
import orrery.game.Seat

/** The board position that is marked, and the [tile] there whose details are shown. */
internal class BoardSelection(state: MutableState<Int?>, val tile: Tile?) {
    var position by state
}

/** A selection that is saved, and that back clears while it shows a tile. [space] looks a position up. */
@Composable
internal fun rememberBoardSelection(atlas: Atlas, space: (Int) -> Space?): BoardSelection {
    val state = rememberSaveable { mutableStateOf<Int?>(null) }
    val tile = state.value?.let { space(it)?.tile }?.let { atlas[it] }
    BackHandler(enabled = tile != null) { state.value = null }
    return BoardSelection(state, tile)
}

/** The [HexMap] as a group of its own, marking what [selection] holds. */
@Composable
internal fun HexBoard(
    map: GalaxyMap,
    atlas: Atlas,
    selection: BoardSelection,
    maxHeight: Dp,
    modifier: Modifier = Modifier,
    homes: Map<Int, Seat> = emptyMap(),
) {
    Box(modifier.grouped()) {
        HexMap(map, atlas, selection.position, { selection.position = it }, maxHeight, Modifier.fillMaxWidth(), homes)
    }
}
