package orrery.app.rules

import android.net.Uri
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import okio.buffer
import okio.sink
import orrery.app.AppState
import orrery.app.Device
import orrery.app.Picker
import orrery.app.Screen
import orrery.app.SharingState
import orrery.app.Sight
import orrery.app.homeWith
import orrery.app.openSeat
import orrery.app.outside
import orrery.app.ui.archive.finished
import orrery.app.ui.archive.running
import orrery.app.ui.archive.save
import orrery.app.ui.galaxy.MAP_STRING
import orrery.app.ui.galaxy.finishDraft
import orrery.app.ui.galaxy.hasNode
import orrery.app.ui.galaxy.openDraft
import orrery.app.ui.galaxy.openGalaxy
import orrery.app.ui.galaxy.pickFirst
import orrery.app.update.UpdateState
import orrery.app.update.release
import orrery.testkit.CATALOG
import orrery.testkit.game

// What is seen outside a game, and the reference that is read in one too.

internal fun home() = listOf(
    Sight("no game yet", { homeWith() }),
    Sight("a running game", { homeWith(running) }),
    Sight("only a finished game", { homeWith(finished) }),
    Sight("many games and an update", { homeWith(finished, running, running) }, UpdateState.Available(release(57))),
    Sight("after a crash", {
        val device = Device()
        device.start(game()).navigator.home()
        device.start(crashedAt = 1_000)
    }),
    // The running game's card and what stands beside it scroll as one.
).map { it.copy(rests = false) }

internal fun about() = mapOf(
    "idle" to UpdateState.Idle,
    "checking" to UpdateState.Checking,
    "up to date" to UpdateState.UpToDate,
    "an update" to UpdateState.Available(release(57, notes = "Faster start")),
    "downloading" to UpdateState.Downloading(release(57), 40),
    "ready to install" to UpdateState.ReadyToInstall(release(57)),
    "installing" to UpdateState.Installing(release(57)),
    "a failed check" to UpdateState.Failed("No connection.", null),
    "a failed download" to UpdateState.Failed("No connection.", release(57)),
).map { (name, update) -> Sight(name, outside(Screen.About), update) } + Sight(
    "ready to install while a game is shared",
    outside(Screen.About),
    UpdateState.ReadyToInstall(release(57)),
    sharing = SharingState.Hosting("K7QM-2XRP", listOf("192.168.1.2:4711"), guests = 1),
)

internal fun setup(): List<Sight> {
    val new = outside(Screen.Setup)
    val again = { _: Picker -> homeWith(running).apply { navigator.open(Screen.Setup) } }
    return listOf(
        Sight("untouched", new),
        Sight("the players of last time", again),
        Sight("the players of last time taken", again) { press("Anna, Ben, Cleo") },
        Sight("an open seat", new) { openSeat(1) },
        Sight("a faction to choose", new) {
            openSeat(1)
            pressDescribed("Faction of player 1: none")
        },
        Sight("a checklist", new) {
            openSeat(1)
            pressDescribed("Faction of player 1: none")
            press("The Federation of Sol")
            pressDescribed("Setup checklist of player 1")
        },
        Sight("lots to draw", new) { press("Draw lots") },
        Sight("factions dealt to pick from", new) {
            press("Draw lots")
            press("Pick from 3")
        },
        Sight("events to choose", new) {
            press("Thunder's Edge")
            press("Galactic events: none")
        },
        Sight("advice against eight players", new) { pressDescribed("8 players") },
        Sight("the timer on", new) { press("Turn timer") },
        Sight("every time of the timer", new) {
            press("Turn timer")
            press("More times")
        },
        Sight("filled in by a draft", { homeWith() }) {
            openDraft()
            finishDraft()
            press("Start a game with this draft")
        },
    )
}

internal fun archive(): List<Sight> {
    val games = { _: Picker -> homeWith(finished, running).apply { navigator.open(Screen.Archive) } }
    return listOf(
        Sight("empty", outside(Screen.Archive)),
        Sight("games", games),
        Sight("the menu of a game", games) { openRowMenu() },
        Sight("a deleted game and an unreadable one", {
            val device = Device()
            device.start().apply {
                save(finished)
                save(running)
                runBlocking { delete(savedGames().first().id, Dispatchers.Unconfined) }
                device.addUnreadableGame()
                navigator.open(Screen.Archive)
            }
        }),
        Sight("a longer copy in a file", ::withLongerCopy) { press("Import games") },
    )
}

/** The document the picker gives has one tap more of the game than this device. */
private fun withLongerCopy(picker: Picker): AppState {
    val device = Device()
    val app = device.start().apply { save(running) }
    val id = app.savedGames().single().id
    val document = File.createTempFile("games", ".orrery").apply { deleteOnExit() }
    document.sink().buffer().use { app.export(listOf(id), it) }
    device.shorten(id)
    picker.picked = Uri.fromFile(document)
    app.navigator.open(Screen.Archive)
    return app
}

internal fun maps() = listOf(
    Sight("no map yet", outside(Screen.Galaxy)),
    Sight("a map", { homeWith() }) { openGalaxy(MAP_STRING) },
    Sight("a map with a tile and the pull list", { homeWith() }) {
        openGalaxy(MAP_STRING)
        press("Pull list")
        onNodeWithContentDescription("tile 18", substring = true).pressed()
    },
)

internal fun drafts(): List<Sight> {
    fun draft(name: String, then: ComposeContentTestRule.() -> Unit = {}) = Sight("draft, $name", { homeWith() }) {
        openDraft()
        then()
    }

    fun ComposeContentTestRule.changeSeed() {
        press("Start draft")
        pickFirst(5)
        press("Change setup")
        onNode(hasSetTextAction() and hasText("Seed")).performTextReplacement("8")
    }
    return listOf(
        draft("setup"),
        draft("too few factions left") {
            press("Banned factions")
            CATALOG.factions.map { it.name }.filter { hasNode(it) }.forEach { press(it) }
            onNodeWithText("Ban fewer: six factions are needed.").assertExists()
        },
        draft("a slice to pick") { press("Start draft") },
        draft("a faction to pick") {
            press("Start draft")
            press("Faction")
        },
        draft("a position to pick") {
            press("Start draft")
            pickFirst(5)
            press("Position")
        },
        draft("its setup again") {
            press("Start draft")
            press("Change setup")
        },
        draft("its setup changed") { changeSeed() },
        draft("in place of another") {
            changeSeed()
            press("Start draft")
        },
        draft("complete") { finishDraft() },
        draft("complete, with a tile") {
            finishDraft()
            onNodeWithContentDescription("Centre: tile 112", substring = true).pressed()
        },
    )
}

internal fun join(): List<Sight> {
    fun join(name: String, sharing: SharingState = SharingState.Alone(), then: ComposeContentTestRule.() -> Unit = {}) =
        Sight(name, outside(Screen.Join), sharing = sharing, then = then)

    val filled: ComposeContentTestRule.() -> Unit = {
        type("Address", "192.168.1.20:47800")
        type("Code", "K7QM-2XRP")
    }
    return listOf(
        join("nothing typed"),
        join("filled in", then = filled),
        join("joining", SharingState.Joining),
        join("joining beside a followed game", SharingState.Following(connected = true, joining = true)),
        join("a problem", SharingState.Alone("The host does not answer."), filled),
    )
}

// In a game and outside one.

internal fun reference(app: (Picker) -> AppState) = listOf(
    Sight("the search", app),
    Sight("an entry", app) {
        onNode(hasSetTextAction()).performTextInput("leadership")
        press("Leadership")
    },
    Sight("nothing found", app) { onNode(hasSetTextAction()).performTextInput("no such thing") },
)
