package orrery.app.ui.home

import androidx.compose.ui.test.junit4.v2.createComposeRule
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import orrery.app.Device
import orrery.app.FakeSharing
import orrery.app.HOSTING
import orrery.app.PHONE
import orrery.app.SharingState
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

    @Test
    @Config(qualifiers = PHONE)
    fun phoneShared() = shoot("home-shared-phone", sharing = HOSTING)

    @Test
    @Config(qualifiers = TABLET)
    fun tabletShared() = shoot("home-shared-tablet", sharing = HOSTING)

    private fun shoot(
        name: String,
        crashedAt: Long = 0,
        running: Boolean = true,
        sharing: SharingState = SharingState.Alone(),
    ) {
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
        device.addUnreadableGame()
        val app = device.start(crashedAt)
        // The game to continue is the one that is shared, as it mostly is.
        if (sharing != SharingState.Alone()) {
            app.openGame(app.savedGames().first { it.winner == null && it.game != null }.id)
            app.navigator.home()
        }
        compose.setContent { Shell(app, UpdateState.Available(release(57)), sharing = FakeSharing(sharing)) }
        compose.shoot(name)
    }
}
