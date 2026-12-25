package orrery.app

import android.provider.Settings
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import orrery.app.ui.design.Menu
import orrery.app.ui.design.MenuAct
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
    private val dimmedTable = 0.3f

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
    fun `a touch on a dimmed screen only wakes it, and the next one presses`() {
        val app = show()
        wait(121)

        compose.onNodeWithText("Score").performClick()

        assertEquals(bright, brightness())
        compose.runOnIdle { assertEquals(Screen.Now, app.navigator.current) }

        compose.onNodeWithText("Score").performClick()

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
    fun `table view dims less, so that it can be read from around the table`() {
        val app = show(Screen.Table)
        wait(121)
        assertEquals(dimmedTable, brightness())
        assertEquals(true, keptOn())

        compose.runOnIdle { app.navigator.open(Screen.Now) }
        assertEquals(bright, brightness())
        wait(121)
        assertEquals(dimmed, brightness())
    }

    @Test
    fun `table view is never made brighter than the screen was`() {
        show(Screen.Table)
        setBrightness(27)
        wait(121)
        assertEquals(26 / 254f, brightness())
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

    @Test
    fun `the waking gesture presses nothing until every finger is up`() {
        val app = show()
        val score = compose.onNodeWithText("Score").fetchSemanticsNode().boundsInRoot.center
        wait(121)

        // The first finger lands on nothing, a second one presses, lifts and presses again while it is held.
        compose.onRoot().performTouchInput {
            down(0, Offset(1f, 1f))
            advanceEventTime(1_000)
            down(1, score)
            up(1)
            down(1, score)
            up(1)
            up(0)
        }

        compose.runOnIdle { assertEquals(Screen.Now, app.navigator.current) }
    }

    @Test
    fun `an accessibility action acts on a dimmed screen`() {
        val app = show()
        wait(121)
        compose.onNodeWithText("Score").performSemanticsAction(SemanticsActions.OnClick)
        compose.runOnIdle { assertEquals(Screen.Score, app.navigator.current) }
    }

    @Test
    fun `brightness restored without a touch leaves the next touch to press`() {
        val app = show(timer = TimerRules.Default)
        compose.onNodeWithText("Pause").performClick()
        wait(121)
        compose.runOnIdle { app.session.perform { resumeClock() } }
        assertEquals(bright, brightness())

        compose.onNodeWithText("Score").performClick()

        compose.runOnIdle { assertEquals(Screen.Score, app.navigator.current) }
    }

    private fun scrolled() = compose.onNode(hasScrollAction() and hasAnyAncestor(isDialog()))
        .fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()

    @Test
    fun `the waking touch in a sheet neither drags it nor closes it`() {
        show(Screen.Score)
        compose.onNodeWithText("Reveal an objective").performScrollTo().performClick()
        wait(121)

        compose.onNodeWithText("Search objectives").performTouchInput { swipeUp(endY = -600f) }

        assertEquals(0f, scrolled())
        wait(121)

        // Beside the sheet, on the scrim.
        compose.onNode(isRoot() and hasAnyDescendant(isDialog())).performTouchInput { click(Offset(1f, 1f)) }

        compose.onNodeWithText("Search objectives").assertIsDisplayed()
    }

    @Test
    fun `the waking touch on a dialog's button does not press it`() {
        show(Screen.Score, play = 10)
        wait(121)

        compose.onNodeWithText("Keep playing").performClick()

        compose.onNodeWithText("Keep playing").assertIsDisplayed()
        assertEquals(bright, brightness())
        compose.onNodeWithText("Keep playing").performClick()
        compose.onNodeWithText("Keep playing").assertDoesNotExist()
    }

    /** A tap in the dialog's window, beside the dialog. */
    private fun tapBesideDialog() = compose.runOnIdle {
        val dialog = ShadowDialog.getLatestDialog()
        for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            val event = MotionEvent.obtain(0, 0, action, -10f, -10f, 0)
            dialog.dispatchTouchEvent(event)
            event.recycle()
        }
    }

    @Test
    fun `the waking touch beside a dialog does not dismiss it`() {
        show(Screen.Score, play = 10)
        wait(121)

        tapBesideDialog()

        compose.onNodeWithText("Keep playing").assertIsDisplayed()
        assertEquals(bright, brightness())
        tapBesideDialog()
        compose.onNodeWithText("Keep playing").assertDoesNotExist()
    }

    @Test
    fun `the waking touch in a menu does not choose from it`() {
        var chosen = 0
        setBrightness(128)
        compose.setContent { StayAwake { Menu("More", listOf(MenuAct("Choose") { chosen++ })) } }
        compose.onNodeWithContentDescription("More").performClick()
        wait(121)

        compose.onNodeWithText("Choose").performClick()

        compose.runOnIdle { assertEquals(0, chosen) }
        compose.onNodeWithText("Choose").performClick()
        compose.runOnIdle { assertEquals(1, chosen) }
    }
}
