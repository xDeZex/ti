package orrery.app

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import okio.Path.Companion.toPath
import okio.buffer
import okio.fakefilesystem.FakeFileSystem
import orrery.app.ui.design.OrreryTheme
import orrery.app.update.UpdateState
import orrery.store.GameFiles
import orrery.store.SettingsFile
import orrery.store.Theme
import orrery.testkit.CATALOG
import orrery.testkit.FakeClock
import orrery.testkit.Script

const val PHONE = "w411dp-h914dp-port-420dpi"
const val TABLET = "w1280dp-h800dp-land-hdpi"

/** A device's files. Each [start] is a new process that finds what the last one left. */
class Device {
    val fileSystem = FakeFileSystem()
    val clock = FakeClock(1_800_000_000_000)

    fun start() = AppState(
        catalog = CATALOG,
        files = GameFiles(fileSystem, "/files/games".toPath()),
        settings = SettingsFile(fileSystem, "/files/settings.json".toPath()),
        clock = clock,
        random = Random(1),
    )

    /** A process that has [play] open on [screen]. */
    fun start(play: Script, screen: Screen.InGame = Screen.Now) = start().also { app ->
        app.navigator.home()
        app.startGame(play.log.liveActs.first().events)
        play.log.liveActs.drop(1).forEach { app.session.perform { it.events } }
        app.navigator.switchTo(Screen.Now)
        if (screen != Screen.Now) app.navigator.open(screen)
    }

    /** A line no Orrery can read, so that the next [start] opens the game read-only. */
    fun damageOpenGame() {
        val file = fileSystem.list("/files/games".toPath()).single()
        fileSystem.appendingSink(file).buffer().use { it.writeUtf8("not a record\n") }
    }
}

/** The app as the activity shows it. */
@Composable
fun Shell(app: AppState, update: UpdateState = UpdateState.Idle, onCheck: () -> Unit = {}, onUpdate: () -> Unit = {}) {
    OrreryTheme(day = app.theme == Theme.Day) {
        OrreryApp("Orrery", "0.56", app, update, Dispatchers.Unconfined, onCheck, onUpdate)
    }
}

fun ComposeContentTestRule.shoot(name: String) = onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
