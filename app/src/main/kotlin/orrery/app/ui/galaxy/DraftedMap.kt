package orrery.app.ui.galaxy

import android.content.ClipData
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
    val selection = rememberBoardSelection(atlas) { map.spaces[it] }
    val tile = selection.tile
    val homes = remember(draft) {
        (0 until PLAYERS).associate { checkNotNull(draft.hand(it).position) to draft.settings.seat(it) }
    }

    val title: @Composable () -> Unit = { StageTitle("Draft complete") }
    val board: @Composable (Dp) -> Unit = { maxHeight ->
        HexBoard(map, atlas, selection, maxHeight, homes = homes)
    }
    val details: @Composable () -> Unit = {
        if (tile != null) TileDetails(tile, onClose = { selection.position = null })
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
    val last = draft.lastPick()
    // Beside the brass one a phone has no room to say what it takes back, so the line above it does. A tablet's map
    // has no height to give for that line.
    val undo = if (LocalExpanded.current && last != null) "Undo: $last" else "Undo"
    val dock: @Composable DockScope.() -> Unit = {
        Acts({ SecondaryButton(undo, onUndo) }) {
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
        ActionPane(dock, hint = last?.let { "Undo takes back: $it" }) {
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
