package orrery.app.ui.galaxy

import androidx.compose.runtime.saveable.Saver
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import orrery.app.DraftSeed
import orrery.galaxy.Boxes
import orrery.galaxy.DraftSettings
import orrery.galaxy.PLAYERS
import orrery.galaxy.Pick

/** A slice, a faction and a position. */
private const val PICKS_EACH = 3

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
    /** What a setup form filled in last: as long as that is what is shown, another form may fill it in anew. */
    val fromForm: DraftSettings? = null,
) {
    /** Started, and not every pick made. */
    val running: Boolean get() = started && picks.size < PLAYERS * PICKS_EACH

    /** What the setup shows. */
    val setup: DraftSettings get() = editing ?: settings

    /** Whether the setup over a started draft would deal another one; names are not dealt. */
    val dealsAnew: Boolean get() = editing != null && editing.copy(names = settings.names) != settings

    /** With the names and boxes of a setup form, unless a draft was started or anything here was set by hand. */
    fun filled(form: DraftSeed): DraftState {
        val untouched = settings == DraftSettings(settings.seed) || settings == fromForm
        if (started || picks.isNotEmpty() || !untouched) return this
        val names = List(PLAYERS) { form.names.getOrElse(it) { "" } }
        val to = settings.copy(
            names = if (names.all(String::isEmpty)) emptyList() else names,
            boxes = Boxes(form.pok, form.thundersEdge),
        )
        return copy(settings = to, fromForm = to)
    }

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
