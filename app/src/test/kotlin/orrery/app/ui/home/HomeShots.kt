package orrery.app.ui.home

import androidx.compose.ui.test.junit4.v2.createComposeRule
import okio.Path.Companion.toPath
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import orrery.app.Device
import orrery.app.PHONE
import orrery.app.Shell
import orrery.app.TABLET
import orrery.app.shoot
import orrery.app.update.UpdateState
import orrery.app.update.release
import orrery.testkit.BEN
import orrery.testkit.game

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HomeShots {
    @get:Rule
    val compose = createComposeRule()

    @Test
    @Config(qualifiers = PHONE)
    fun phone() = shoot("home-phone")

    @Test
    @Config(qualifiers = TABLET)
    fun tablet() = shoot("home-tablet")

    @Test
    @Config(qualifiers = PHONE)
    fun phoneAfterCrash() = shoot("home-after-crash-phone", crashedAt = 1_000)

    @Test
    @Config(qualifiers = PHONE)
    fun phoneNothingRunning() = shoot("home-finished-phone", running = false)

    private fun shoot(name: String, crashedAt: Long = 0, running: Boolean = true) {
        val device = Device()
        if (running) {
            device.start(
                game(seats = 3) {
                    endTurn()
                    points(BEN, 4)
                },
            ).navigator.home()
        }
        // A later time, or the second game would get the first one's id.
        device.clock.time += 60_000
        device.start(
            game(seats = 3) {
                points(BEN, 10)
                endGame(BEN)
            },
        ).navigator.home()
        device.fileSystem.createDirectories("/files/games/unreadable.jsonl".toPath())
        val app = device.start(crashedAt)
        compose.setContent { Shell(app, UpdateState.Available(release(57))) }
        compose.shoot(name)
    }
}
