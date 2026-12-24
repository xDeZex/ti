package orrery.app

import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import orrery.game.clock.TimerRules
import orrery.game.clock.resumeClock
import orrery.game.clock.setTimer
import orrery.testkit.BEN
import orrery.testkit.game

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class StayAwakeTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val bright = BRIGHTNESS_OVERRIDE_NONE
    private val dimmed = 0.05f

    private fun brightness() = compose.runOnIdle { compose.activity.window.attributes.screenBrightness }

    private fun keptOn(): Boolean {
        fun View.keptOn(): Boolean =
            keepScreenOn || (this is ViewGroup && (0 until childCount).any { getChildAt(it).keptOn() })
        return compose.runOnIdle { compose.activity.window.decorView.keptOn() }
    }

    private fun wait(seconds: Int) {
        compose.mainClock.advanceTimeBy(seconds * 1_000L)
    }

    /** The user's own brightness setting, from 1 to 255. */
    private fun setBrightness(setting: Int) {
        val resolver = compose.activity.contentResolver
        Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS, setting)
    }

    private val device = Device()

    private fun show(screen: Screen.InGame = Screen.Now, play: Int = 0, timer: TimerRules? = null): AppState {
        setBrightness(128)
        val script = game(seats = 3) {
            if (play != 0) points(BEN, play)
            if (timer != null) act { setTimer(timer) }
        }
        val app = device.start(script, screen)
        compose.setContent { Shell(app) }
        return app
    }

    @Test
    fun `a game left alone dims after two minutes and not before`() {
        show()
        wait(119)
        assertEquals(bright, brightness())
        wait(2)
        assertEquals(dimmed, brightness())
    }

    @Test
    fun `a touch restores the brightness, presses what is under it and starts the wait again`() {
        val app = show()
        wait(121)

        compose.onNodeWithText("Score").performClick()

        assertEquals(bright, brightness())
        compose.runOnIdle { assertEquals(Screen.Score, app.navigator.current) }
        wait(119)
        assertEquals(bright, brightness())
        wait(2)
        assertEquals(dimmed, brightness())
    }

    @Test
    fun `a touch before the two minutes are over starts them again`() {
        show()
        wait(100)
        compose.onNodeWithText("Score").performClick()
        wait(100)
        assertEquals(bright, brightness())
    }

    @Test
    fun `the table view dims too`() {
        show(Screen.Table)
        wait(121)
        assertEquals(dimmed, brightness())
        assertEquals(true, keptOn())
    }

    @Test
    fun `dimming never makes the screen brighter than the user has it`() {
        show()
        setBrightness(3)
        wait(121)
        assertEquals(2 / 254f, brightness())
    }

    @Test
    fun `a touch on a dialog over the game restores the brightness`() {
        show(Screen.Score, play = 10)
        val question = "Ben has 10. End the game?"
        wait(121)
        assertEquals(dimmed, brightness())

        compose.onNodeWithText(question).performTouchInput { click() }

        compose.onNodeWithText(question).assertIsDisplayed()
        assertEquals(bright, brightness())
        wait(121)
        assertEquals(dimmed, brightness())
    }

    @Test
    fun `the screen stays on in a game, and leaving it restores both`() {
        val app = show()
        assertEquals(true, keptOn())
        compose.runOnIdle { app.navigator.switchTo(Screen.Players) }
        assertEquals(true, keptOn())
        wait(121)

        compose.runOnIdle { app.navigator.home() }

        assertEquals(false, keptOn())
        assertEquals(bright, brightness())
        wait(121)
        assertEquals(bright, brightness())
    }

    @Test
    fun `outside a game the screen is left as it is`() {
        val app = Device().start()
        compose.setContent { Shell(app) }
        wait(121)
        assertEquals(false, keptOn())
        assertEquals(bright, brightness())
    }

    /** Time passes for the game and for the screen. */
    private fun pass(seconds: Int) = repeat(seconds) {
        device.clock.time += 1_000
        wait(1)
    }

    @Test
    fun `a running countdown keeps the screen bright, and time over lets it dim two minutes later`() {
        show(timer = TimerRules.Default.copy(turn = 180_000, bank = 60_000))
        pass(200)
        assertEquals(bright, brightness())
        // The bank is empty at 240 s.
        pass(41)
        pass(115)
        assertEquals(bright, brightness())
        pass(6)
        assertEquals(dimmed, brightness())
    }

    @Test
    fun `a pause lets the screen dim as before`() {
        val app = show(timer = TimerRules.Default)
        compose.onNodeWithText("Pause").performClick()
        wait(121)
        assertEquals(dimmed, brightness())

        compose.runOnIdle { app.session.perform { resumeClock() } }
        assertEquals(bright, brightness())
        wait(121)
        assertEquals(bright, brightness())
    }

    @Test
    fun `without an activity, as in a preview, the content is still shown`() {
        compose.setContent {
            CompositionLocalProvider(LocalActivity provides null) {
                StayAwake { BasicText("Shown", Modifier.fillMaxSize()) }
            }
        }
        wait(121)
        compose.onNodeWithText("Shown").assertIsDisplayed()
        assertEquals(bright, brightness())
    }

    @Test
    fun `a touch in a sheet restores the brightness`() {
        show(Screen.Score)
        compose.onNodeWithText("Reveal an objective").performScrollTo().performClick()
        wait(121)
        assertEquals(dimmed, brightness())

        compose.onNodeWithText("Search objectives").performTouchInput { click() }

        assertEquals(bright, brightness())
        wait(121)
        assertEquals(dimmed, brightness())
    }
}
