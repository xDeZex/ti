package orrery.app.ui.galaxy

import android.content.ClipData
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.toClipEntry
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.launch
import orrery.app.ui.design.ActionPane
import orrery.app.ui.design.Chevron
import orrery.app.ui.design.DockScope
import orrery.app.ui.design.ListRow
import orrery.app.ui.design.LocalExpanded
import orrery.app.ui.design.Padded
import orrery.app.ui.design.PrimaryButton
import orrery.app.ui.design.SeatGlyph
import orrery.app.ui.design.SecondaryButton
import orrery.app.ui.design.Section
import orrery.app.ui.design.StageTitle
import orrery.app.ui.design.TwoPanes
import orrery.app.ui.design.grouped
import orrery.galaxy.Atlas
import orrery.galaxy.Draft
import orrery.galaxy.DraftResult
import orrery.galaxy.PLAYERS
import orrery.galaxy.parseMapString
import orrery.galaxy.pullList

/** The finished draft: who sits where, the board and what to take out of the boxes. */
@Composable
internal fun DraftedMap(
    atlas: Atlas,
    draft: Draft,
    result: DraftResult,
    onUndo: () -> Unit,
    onChangeSetup: () -> Unit,
    onStartGame: () -> Unit,
) {
    val map = remember(result) { atlas.parseMapString(result.mapString) }
    val pull = remember(map) { map.pullList(atlas, result.aside) }
    var selected by rememberSaveable { mutableStateOf<Int?>(null) }
    val tile = selected?.let { map.spaces[it].tile }?.let { atlas[it] }
    BackHandler(enabled = tile != null) { selected = null }

    val title: @Composable () -> Unit = { StageTitle("Draft complete") }
    val board: @Composable (Dp) -> Unit = { maxHeight ->
        Box(Modifier.grouped()) {
            HexMap(map, atlas, selected, { selected = it }, maxHeight, Modifier.fillMaxWidth())
        }
    }
    val details: @Composable () -> Unit = {
        if (tile != null) TileDetails(tile, onClose = { selected = null })
    }
    val table: @Composable () -> Unit = {
        Seats(draft)
        Section(null) {
            CopyMapString(result.mapString)
            if (result.aside.isNotEmpty()) {
                Padded { Text("Also put beside the map: tile ${result.aside.joinToString()}") }
            }
        }
        PullListSection(pull)
        Section(null) { ListRow("Change setup", onChangeSetup, trailing = { Chevron() }) }
    }
    val dock: @Composable DockScope.() -> Unit = {
        Acts({ SecondaryButton("Undo", onUndo) }) {
            PrimaryButton("Start a game with this draft", onStartGame)
        }
    }

    if (LocalExpanded.current) {
        TwoPanes(side = {
            details()
            table()
        }) {
            // The map takes what the title leaves, so all of it is in sight.
            ActionPane(dock, scrolls = false) {
                title()
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) { board(maxHeight) }
            }
        }
    } else {
        // The map is the result, so a narrow window shows it first.
        ActionPane(dock) {
            title()
            board(Dp.Infinity)
            details()
            table()
        }
    }
}

/** The players round the table from the speaker on. */
@Composable
private fun Seats(draft: Draft) = Section("Seats") {
    (0 until PLAYERS).sortedBy { draft.hand(it).position }.forEach { player ->
        val hand = draft.hand(player)
        val faction = hand.faction ?: return@forEach
        val seat = draft.settings.seat(player)
        val speaker = if (hand.position == 1) " · Speaker" else ""
        ListRow(
            "${hand.position} · ${seat.name}$speaker",
            onClick = null,
            support = "${draft.nameWithHome(faction)}, slice ${(hand.slice ?: 0) + 1}",
            leading = { SeatGlyph(seat.color) },
        )
    }
}

@Composable
private fun CopyMapString(mapString: String) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    ListRow("Copy map string", {
        scope.launch { clipboard.setClipEntry(ClipData.newPlainText("Map string", mapString).toClipEntry()) }
    }, support = mapString)
}
