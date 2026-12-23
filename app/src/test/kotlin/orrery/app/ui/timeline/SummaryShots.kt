package orrery.app.ui.timeline

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import orrery.app.AppState
import orrery.app.Device
import orrery.app.PHONE
import orrery.app.Screen
import orrery.app.Shell
import orrery.app.TABLET
import orrery.app.shoot
import orrery.game.clock.TimerRules
import orrery.testkit.Script

/** Short enough that the longer turns of the game reach into the bank and beyond it. */
private val TIMER = TimerRules.Default.copy(turn = 120_000, bank = 100_000)

/** A finished game opens the timeline on its summary. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SummaryShots {
    @get:Rule
    val compose = createComposeRule()

    @Test
    @Config(qualifiers = PHONE)
    fun phone() = shoot("summary-phone", seats = 6)

    @Test
    @Config(qualifiers = TABLET)
    fun tablet() = shoot("summary-tablet", seats = 6)

    @Test
    @Config(qualifiers = PHONE)
    fun `eight seats on phone`() = shoot("summary-crowded-phone", seats = 8)

    @Test
    @Config(qualifiers = PHONE)
    fun `with a turn timer on phone`() {
        compose.setContent { Shell(played(summaryGame(timer = TIMER))) }
        compose.onNodeWithText("Pauses are not counted.").performScrollTo()
        compose.shoot("summary-timer-phone")
    }

    /** [game] as a device played it act by act at its times, so that the summary has times to show. */
    private fun played(game: Script): AppState {
        val device = Device()
        val acts = game.log.liveActs
        return device.start().also { app ->
            app.navigator.home()
            device.clock.time = acts.first().at
            app.startGame(acts.first().events)
            acts.drop(1).forEach { act ->
                device.clock.time = act.at
                app.session.perform { act.events }
            }
            app.navigator.switchTo(Screen.Now)
            app.navigator.open(Screen.Timeline)
        }
    }

    private fun shoot(name: String, seats: Int) {
        val app = Device().start(summaryGame(seats), Screen.Timeline)
        compose.setContent { Shell(app) }
        compose.shoot(name)
    }
}
