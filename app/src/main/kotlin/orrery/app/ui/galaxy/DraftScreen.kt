package orrery.app.ui.galaxy

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import kotlin.random.Random
import orrery.app.DraftSeed
import orrery.app.ui.design.Window
import orrery.galaxy.Atlas
import orrery.galaxy.Draft
import orrery.galaxy.DraftSettings
import orrery.galaxy.PLAYERS
import orrery.galaxy.draft
import orrery.galaxy.result
import orrery.game.Seat
import orrery.game.setup.defaultSeats

internal fun newSeed(): Long = Random.nextLong(1, 1_000_000)

/** Draft player [player], counted from 0, with the glyph and colour that go with them through the draft. */
internal fun DraftSettings.seat(player: Int): Seat = defaultSeats(PLAYERS)[player].copy(name = name(player))

/** A draft for six players on one device. */
@Composable
internal fun DraftScreen(
    atlas: Atlas,
    saved: String?,
    seed: DraftSeed?,
    onDraft: (String) -> Unit,
    onMap: () -> Unit,
    onBack: () -> Unit,
    onStartGame: (Draft) -> Unit,
) {
    var state by rememberSaveable(stateSaver = DraftState.Saver) {
        val kept = DraftState.read(saved) ?: DraftState(DraftSettings(newSeed()))
        mutableStateOf(seed?.let(kept::filled) ?: kept)
    }
    // Kept as it goes, so that neither leaving nor a killed process loses it.
    LaunchedEffect(state) { onDraft(state.write()) }
    val dealt = remember(state.settings) { atlas.draft(state.settings) }
    val draft = remember(dealt, state.picks) { state.picks.fold(dealt) { draft, pick -> draft?.pick(pick) } }
    val running = draft?.takeIf { state.started && state.editing == null }
    val changeSetup = { state = state.copy(editing = state.settings) }
    val undo = { state = state.copy(picks = state.picks.dropLast(1)) }

    // One step back, for the arrow and the system alike. Composed ahead of the content, whose own handlers go first.
    val back = { if (state.editing != null) state = state.resume() else onBack() }
    BackHandler(onBack = back)

    Window {
        Column(Modifier.safeDrawingPadding()) {
            GalaxyTop(drafting = true, onMode = { if (!it) onMap() }, onBack = back)
            Box(Modifier.weight(1f)) {
                // Setup, picking and the result are called from places of their own, so each starts at its top.
                val result = running?.let { remember(it) { it.result(atlas) } }
                if (running == null) {
                    val preview = remember(state.setup) { atlas.draft(state.setup) }
                    DraftSetup(atlas, state, preview) { state = it }
                } else if (result == null) {
                    DraftPicks(
                        atlas,
                        running,
                        onPick = { state = state.picked(running.pick(it).picks) },
                        onUndo = undo,
                        onUndoNew = if (state.previous == null) null else ({ state = state.restore() }),
                        onChangeSetup = changeSetup,
                    )
                } else {
                    DraftedMap(atlas, running, result, undo, changeSetup) { onStartGame(running) }
                }
            }
        }
    }
}
