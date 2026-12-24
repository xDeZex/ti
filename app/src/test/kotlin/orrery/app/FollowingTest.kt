package orrery.app

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import orrery.game.clock.TimerRules
import orrery.testkit.BEN
import orrery.testkit.game

/** What a device that follows another does by itself, and what it leaves to the one that has the game. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class FollowingTest {
    @get:Rule
    val compose = createComposeRule()

    private val turnEnded = """{"t":"act","at":1800000000000,"events":[{"t":"turnEnded","seat":0}]}"""
    private val gameEnded = """{"t":"act","at":1800000000000,"events":[{"t":"gameEnded","seat":1}]}"""

    /** The host's answer comes after the tap, so the way to the winner cannot be taken in the tap itself. */
    @Test
    fun `a followed game that ends leads to Now, and no other act does`() {
        val app = Device().start(game(seats = 3), Screen.Score)
        app.session.shared = SharedStill(elsewhere = true)
        compose.setContent { Shell(app) }

        compose.runOnIdle { app.session.receive(listOf(turnEnded)) }
        compose.runOnIdle { assertEquals(Screen.Score, app.navigator.current) }
        compose.runOnIdle { app.session.receive(listOf(gameEnded)) }
        compose.runOnIdle { assertEquals(Screen.Now, app.navigator.current) }
    }

    @Test
    fun `only the device that has the game asks whether it ends`() {
        val app = Device().start(game(seats = 3) { points(BEN, 10) })
        app.session.shared = SharedStill(elsewhere = true)
        compose.setContent { Shell(app) }
        compose.onNodeWithText("End the game?", substring = true).assertDoesNotExist()
    }

    @Test
    fun `only the device that has the game asks whether time away counts`() {
        val device = Device()
        device.start(game(seats = 3))
        device.clock.time += 8 * 60 * 60_000L
        val app = device.start()
        app.session.shared = SharedStill(elsewhere = true)
        compose.setContent { Shell(app) }
        compose.onNodeWithText("Count that time?", substring = true).assertDoesNotExist()
    }

    @Test
    fun `nor with a timer, also after Android has taken the app`() {
        val device = Device()
        val sight = Backgrounding()
        device.start(game(seats = 3), timer = TimerRules.Default)
        val app = device.start()
        app.session.shared = SharedStill(elsewhere = true)
        app.keepLeftSight(app.session.state.value!!.id, device.clock.time)
        device.clock.time += 20 * 60_000L
        compose.setContent { CompositionLocalProvider(LocalLifecycleOwner provides sight) { Shell(app) } }
        compose.runOnIdle { sight.leave() }
        device.clock.time += 20 * 60_000L
        compose.runOnIdle { sight.comeBack() }
        compose.onNodeWithText("Count that time?", substring = true).assertDoesNotExist()
        compose.runOnIdle { assertEquals(1, app.session.state.value!!.log.records.size) }
    }
}
