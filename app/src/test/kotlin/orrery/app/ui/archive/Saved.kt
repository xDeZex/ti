package orrery.app.ui.archive

import android.net.Uri
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import java.io.File
import orrery.app.AppState
import orrery.app.Picker
import orrery.app.Shell
import orrery.game.event.GameCreated
import orrery.testkit.BEN
import orrery.testkit.FakeClock
import orrery.testkit.Script
import orrery.testkit.game

val running = game(seats = 3) { points(BEN, 4) }

val finished = game(seats = 3) {
    points(BEN, 10)
    endGame(BEN)
}

/** Saves [play] as one more game of this device, a minute after the last, as ids sort by time. */
fun AppState.save(play: Script) {
    (clock as FakeClock).time += 60_000
    startGame(play.log.liveActs.first().events)
    play.log.liveActs.drop(1).forEach { act -> session.perform { act.events } }
    navigator.home()
}

/** [save] with a faction at every seat. */
fun AppState.saveWithFactions(play: Script) {
    val events = play.log.liveActs.first().events.map { event ->
        if (event !is GameCreated) return@map event
        event.copy(seats = event.seats.zip(catalog.factions) { seat, faction -> seat.copy(faction = faction.id) })
    }
    (clock as FakeClock).time += 60_000
    startGame(events)
    play.log.liveActs.drop(1).forEach { act -> session.perform { act.events } }
    navigator.home()
}

/** The app with the system's file picker replaced. */
internal fun ComposeContentTestRule.show(app: AppState, picker: Picker) = setContent {
    CompositionLocalProvider(LocalActivityResultRegistryOwner provides picker) { Shell(app) }
}

internal fun Picker.pick(file: File) {
    picked = Uri.fromFile(file)
}
