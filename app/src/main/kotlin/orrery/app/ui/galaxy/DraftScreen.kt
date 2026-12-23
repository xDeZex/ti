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
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import kotlin.random.Random
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import orrery.app.ui.design.Window
import orrery.galaxy.Atlas
import orrery.galaxy.Draft
import orrery.galaxy.DraftSettings
import orrery.galaxy.PLAYERS
import orrery.galaxy.Pick
import orrery.galaxy.draft
import orrery.galaxy.result
import orrery.game.Seat
import orrery.game.setup.defaultSeats

/** A draft that a new one replaced, so that it can be had back. */
@Serializable
internal data class Kept(val settings: DraftSettings, val picks: List<Pick>)

/** Everything the draft screen has to remember; the draft itself is dealt again from it. */
@Serializable
internal data class DraftState(
    val settings: DraftSettings,
    val picks: List<Pick> = emptyList(),
    val started: Boolean = false,
    /** The setup shown over a started draft, which stays as it is until another one is started. */
    val editing: DraftSettings? = null,
    val previous: Kept? = null,
) {
    /** What the setup shows. */
    val setup: DraftSettings get() = editing ?: settings

    /** Whether the setup over a started draft would deal another one; names are not dealt. */
    val dealsAnew: Boolean get() = editing != null && editing.copy(names = settings.names) != settings

    fun change(to: DraftSettings): DraftState = if (started) copy(editing = to) else copy(settings = to)

    /** Back to the draft as it was dealt, under the names as typed now. */
    fun resume(): DraftState = copy(settings = settings.copy(names = setup.names), editing = null)

    fun start(): DraftState = if (dealsAnew) {
        val old = if (picks.isEmpty()) previous else Kept(resume().settings, picks)
        DraftState(setup, started = true, previous = old)
    } else {
        resume().copy(started = true)
    }

    fun picked(all: List<Pick>): DraftState = copy(picks = all, previous = null)

    fun restore(): DraftState = previous?.let {
        DraftState(it.settings.copy(names = settings.names), it.picks, started = true)
    } ?: this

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

/** Draft player [player], counted from 0, with the glyph and colour that go with them through the draft. */
internal fun DraftSettings.seat(player: Int): Seat = defaultSeats(PLAYERS)[player].copy(name = name(player))

/** A draft for six players on one device. */
@Composable
internal fun DraftScreen(
    atlas: Atlas,
    saved: String?,
    onDraft: (String) -> Unit,
    onMap: () -> Unit,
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
