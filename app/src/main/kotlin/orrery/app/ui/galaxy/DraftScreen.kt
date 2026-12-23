package orrery.app.ui.galaxy

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.random.Random
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import orrery.app.ui.design.Page
import orrery.app.ui.design.Window
import orrery.app.ui.design.tappable
import orrery.galaxy.Atlas
import orrery.galaxy.Draft
import orrery.galaxy.DraftSettings
import orrery.galaxy.PLAYERS
import orrery.galaxy.Pick
import orrery.galaxy.Slice
import orrery.galaxy.draft
import orrery.galaxy.result

/** Everything the draft screen has to remember; the draft itself is dealt again from it. */
@Serializable
internal data class DraftState(
    val settings: DraftSettings,
    val picks: List<Pick> = emptyList(),
    val started: Boolean = false,
) {
    fun write(): String = json.encodeToString(this)

    companion object {
        val Saver = Saver<DraftState, String>({ it.write() }, { json.decodeFromString(it) })

        // What a newer app wrote is read as far as it goes.
        private val json = Json {
            ignoreUnknownKeys = true
            coerceInputValues = true
        }

        /** What [write] wrote; null when there is nothing or it cannot be read. A pick that no longer fits is not made. */
        fun read(text: String?): DraftState? = try {
            text?.let { json.decodeFromString<DraftState>(it) }
        } catch (_: IllegalArgumentException) {
            null
        }
    }
}

internal fun newSeed(): Long = Random.nextLong(1, 1_000_000)

/** A draft for six players on one device. */
@Composable
internal fun DraftScreen(
    atlas: Atlas,
    saved: String?,
    onDraft: (String) -> Unit,
    onBack: () -> Unit,
    onStartGame: (Draft) -> Unit,
) {
    var state by rememberSaveable(stateSaver = DraftState.Saver) {
        mutableStateOf(DraftState.read(saved) ?: DraftState(DraftSettings(newSeed())))
    }
    // Kept as it goes, so that neither leaving nor a killed process loses it.
    LaunchedEffect(state) { onDraft(state.write()) }
    val dealt = remember(state.settings) { atlas.draft(state.settings) }
    val draft = remember(dealt, state.picks) { state.picks.fold(dealt) { draft, pick -> draft?.pick(pick) } }

    val running = draft?.takeIf { state.started }
    val leave = { state = state.copy(picks = emptyList(), started = false) }

    Window {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f)) {
                // Setup, picking and the result each start at their top.
                key(running == null, running?.complete) {
                    Page { expanded ->
                        val result = running?.result(atlas)
                        if (running == null) {
                            DraftSetup(atlas, state.settings, draft, expanded, onBack, {
                                state = state.copy(settings = it)
                            }) { state = state.copy(started = true) }
                        } else if (result == null) {
                            DraftPicks(atlas, running, expanded, onBack, {
                                state = state.copy(picks = running.pick(it).picks)
                            }, leave)
                        } else {
                            DraftedMap(atlas, running, result, expanded, onBack, leave) { onStartGame(running) }
                        }
                    }
                }
            }
            if (running != null) TurnBar(running, onUndo = { state = state.copy(picks = running.undo().picks) })
        }
    }
}

/** Whose turn it is and the way back, always in sight however far the page has scrolled. */
@Composable
private fun TurnBar(draft: Draft, onUndo: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                val turn = draft.turn
                if (turn == null) {
                    Heading("Draft complete")
                } else {
                    Heading("${draft.settings.name(turn)}'s turn")
                    Text("Pick ${draft.picks.size + 1} of ${PLAYERS * 3} · round ${draft.round} of 3")
                }
            }
            PickButton("Undo", draft.picks.isNotEmpty(), onUndo)
        }
    }
}

/** Two columns on a wide window, one above the other on a narrow one. */
@Composable
internal fun Columns(expanded: Boolean, first: @Composable () -> Unit, second: @Composable () -> Unit) {
    if (expanded) {
        Row(horizontalArrangement = Arrangement.spacedBy(48.dp)) {
            Column(Modifier.width(360.dp), Arrangement.spacedBy(16.dp)) { first() }
            Column(Modifier.weight(1f), Arrangement.spacedBy(16.dp)) { second() }
        }
    } else {
        first()
        second()
    }
}

@Composable
internal fun Heading(text: String) {
    Text(text, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
}

/** A choice that stays in place, greyed, once it cannot be made. */
@Composable
internal fun PickButton(text: String, enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    OutlinedButton(onClick, modifier.tappable(height = 56.dp), enabled = enabled) {
        val color = MaterialTheme.colorScheme.onSurface
        Text(
            text,
            color = if (enabled) color else color.copy(alpha = 0.5f),
            style = MaterialTheme.typography.titleMedium,
        )
    }
}

/** A slice with its sums and what each of its tiles holds. */
@Composable
internal fun SliceCard(atlas: Atlas, index: Int, slice: Slice, action: @Composable () -> Unit = {}) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.fillMaxWidth().padding(16.dp), Arrangement.spacedBy(4.dp)) {
            Text(
                "Slice ${index + 1}",
                Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                "Resources ${slice.resources} · Influence ${slice.influence}",
                style = MaterialTheme.typography.titleMedium,
            )
            // Blue tiles first; the places on the map are another matter.
            slice.tiles.mapNotNull { atlas[it] }.sortedBy { it.type }.forEach { tile ->
                val planets = tile.planets.map { "${it.name} ${it.resources}/${it.influence}" }
                val rest = tile.system.wormholes.map { "${it.name.lowercase()} wormhole" } +
                    tile.system.anomalies.map { words(it.name) }
                Text("${tile.id}: " + (planets + rest).joinToString().ifEmpty { "Empty space" })
            }
            action()
        }
    }
}
