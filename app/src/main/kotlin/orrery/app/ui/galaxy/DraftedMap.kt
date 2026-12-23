package orrery.app.ui.galaxy

import android.content.ClipData
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.toClipEntry
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import orrery.app.ui.design.PrimaryButton
import orrery.app.ui.design.QuietButton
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
    expanded: Boolean,
    onBack: () -> Unit,
    onLeave: () -> Unit,
    onStartGame: () -> Unit,
) {
    val map = remember(result) { atlas.parseMapString(result.mapString) }
    val pull = remember(map) { map.pullList(atlas, result.aside) }
    var selected by rememberSaveable { mutableStateOf<Int?>(null) }
    val windowHeight = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }

    val table: @Composable () -> Unit = {
        Seats(draft)
        PrimaryButton("Start a game with this draft", onStartGame, Modifier.fillMaxWidth())
        CopyMapString(result.mapString)
        if (result.aside.isNotEmpty()) Text("Also put beside the map: tile ${result.aside.joinToString()}")
        PullListSection(pull)
        QuietButton("Change setup", onLeave)
    }
    val board: @Composable () -> Unit = {
        HexMap(
            map,
            atlas,
            selected,
            { selected = it },
            maxHeight = if (expanded) windowHeight - 200.dp else Dp.Infinity,
            modifier = Modifier.fillMaxWidth(),
        )
        selected?.let { map.spaces[it].tile }?.let { atlas[it] }?.let { TileDetails(it, onClose = { selected = null }) }
    }
    // The map is the result, so a narrow window shows it first.
    if (expanded) {
        Columns(true, {
            QuietButton("Back", onBack)
            table()
        }, board)
    } else {
        QuietButton("Back", onBack)
        board()
        table()
    }
}

/** The players round the table from the speaker on. */
@Composable
private fun Seats(draft: Draft) {
    val seated = (0 until PLAYERS).sortedBy { draft.hand(it).position }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        seated.forEach { player ->
            val hand = draft.hand(player)
            val faction = hand.faction ?: return@forEach
            val speaker = if (hand.position == 1) " · Speaker" else ""
            Column {
                Text(
                    "${hand.position} · ${draft.settings.name(player)}$speaker",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text("${draft.nameWithHome(faction)}, slice ${(hand.slice ?: 0) + 1}")
            }
        }
    }
}

@Composable
private fun CopyMapString(mapString: String) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    QuietButton("Copy map string", {
        scope.launch { clipboard.setClipEntry(ClipData.newPlainText("Map string", mapString).toClipEntry()) }
    }, Modifier.fillMaxWidth())
    SelectionContainer { Text(mapString) }
}
