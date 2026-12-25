package orrery.app

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import orrery.game.clock.TimerRules
import orrery.game.round.Phase
import orrery.testkit.BEN
import orrery.testkit.game

/** A new process on the files of the last one comes back to the screen that was open. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class ColdStartTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var shown by mutableStateOf<AppState?>(null)

    private val inGame = listOf(
        Screen.Now, Screen.Score, Screen.Players, Screen.Tools, Screen.Seats, Screen.Table, Screen.Combat,
        Screen.Reference, Screen.Laws, Screen.Frontier, Screen.Timeline, Screen.Devices, Screen.Timer,
    )
    private val outside = listOf(
        Screen.Home,
        Screen.About,
        Screen.Setup,
        Screen.Archive,
        Screen.Galaxy,
        Screen.Library,
        Screen.Battle,
        Screen.Join,
    )

    private fun show() = compose.setContent { shown?.let { app -> key(app) { Shell(app) } } }

    private fun coldStart(device: Device): AppState {
        val app = device.start()
        compose.runOnUiThread { shown = app }
        compose.waitForIdle()
        return app
    }

    @Test
    fun `every screen of a game opens again, in the strategy phase, the action phase and at the end`() {
        show()
        val plays = listOf(
            game(seats = 3, startIn = Phase.Strategy) { pick(1, 2) },
            game(seats = 3, startIn = Phase.Strategy) {
                pick(1, 2, 3, 4, 5, 6)
                startActionPhase()
                play(1)
            },
            game(seats = 3) { points(BEN, 10) },
        )
        for (play in plays) {
            for (screen in inGame) {
                val device = Device()
                device.start(play, screen, TimerRules.Default)
                assertEquals(screen, coldStart(device).navigator.current)
            }
        }
    }

    @Test
    fun `every screen outside a game opens again`() {
        show()
        for (screen in outside) {
            val device = Device()
            val first = device.start()
            if (screen != Screen.Home) first.navigator.open(screen)
            assertEquals(screen, coldStart(device).navigator.current)
        }
    }

    @Test
    fun `a battle screen with no battle to show does not crash`() {
        show()
        val inAGame = Device().apply { start(game(seats = 3), Screen.Fight) }
        coldStart(inAGame)
        val fromHome = Device().apply { start().navigator.open(Screen.Skirmish) }
        coldStart(fromHome)
    }
}
