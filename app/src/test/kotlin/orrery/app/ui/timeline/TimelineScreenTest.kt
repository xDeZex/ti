package orrery.app.ui.timeline

import android.view.WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import orrery.app.AppState
import orrery.app.Device
import orrery.app.PHONE
import orrery.app.Screen
import orrery.app.Shell
import orrery.app.assertScreenRules
import orrery.app.tapAsShown
import orrery.game.log.Undo
import orrery.game.log.timeline
import orrery.game.round.endTurn
import orrery.game.score.points
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.game

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class TimelineScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val play = game(seats = 3) {
        points(ANNA, 1)
        points(BEN, 2)
        endTurn()
    }

    private val device = Device()

    private fun show(app: AppState = device.start(play, Screen.Timeline)) = app.also {
        compose.setContent { Shell(it) }
    }

    private fun AppState.state() = session.state.value!!

    private fun sees(text: String) = compose.onNodeWithText(text).assertIsDisplayed()

    private val forms = listOf("Points", "Speaker", "0 token", "Turn and passing", "Strategy cards", "Counters")

    private fun openAct(index: Int) = compose.onAllNodesWithTag(ACT)[index].performClick()

    private fun rewindTo(index: Int, text: String) {
        openAct(index)
        compose.onNodeWithContentDescription("Rewind to here: $text").performClick()
    }

    private fun systemBack() {
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }

    private fun offersRewind() = compose.onNodeWithContentDescription("Rewind to here", substring = true)

    private fun brightness() = compose.runOnIdle { compose.activity.window.attributes.screenBrightness }

    private fun texts(app: AppState) = timeline(app.state().catalog, app.state().log.liveActs).map { it.text }

    @Test
    fun `acts are listed under their round`() {
        show()
        sees("Round 1")
        sees("Anna ended turn")
    }

    @Test
    fun `more acts are in sight than with a button on every row, each a full row high`() {
        show(device.start(game(seats = 6) { repeat(30) { endTurn() } }, Screen.Timeline))

        val acts = compose.onAllNodesWithTag(ACT)
        val whole = acts.fetchSemanticsNodes().count { it.boundsInRoot.height >= it.size.height - 1 }
        acts[1].assertHeightIsAtLeast(56.dp)

        // Eight were in sight; as rows of 56 dp no more than this fit under the heading.
        assertTrue(whole >= 10, "$whole acts in sight")
    }

    @Test
    fun `a rewind is offered only on the act that is open`() {
        val app = show()
        val texts = texts(app)
        offersRewind().assertDoesNotExist()
        compose.assertScreenRules()

        openAct(2)
        compose.onAllNodesWithTag(ACT)[2]
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Open"))
        compose.onAllNodesWithTag(ACT)[1].assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Selected))
        compose.onNodeWithContentDescription("Rewind to here: ${texts[2]}").assertIsDisplayed()
        sees("Keeps this act, takes back 2 acts after it")
        compose.assertScreenRules()

        openAct(1)
        compose.onNodeWithContentDescription("Rewind to here: ${texts[1]}").assertIsDisplayed()
        sees("Keeps this act, takes back 1 act after it")
        compose.onNodeWithText("Keeps this act, takes back 2 acts after it").assertDoesNotExist()

        openAct(1)
        offersRewind().assertDoesNotExist()
    }

    @Test
    fun `the latest act only informs`() {
        show()
        sees("Latest")
        compose.onAllNodesWithTag(ACT)[0].assertHasNoClickAction()
        compose.onAllNodesWithTag(ACT)[1].assertHasClickAction()
    }

    @Test
    fun `the acts stand under one another, newest first`() {
        show()
        val tops = compose.onAllNodesWithTag(ACT).fetchSemanticsNodes().map { it.boundsInRoot.top }
        assertEquals(tops.distinct().sorted(), tops)
    }

    @Test
    fun `back closes the open act before it leaves the screen`() {
        val app = show()
        openAct(2)
        offersRewind().assertIsDisplayed()

        systemBack()
        offersRewind().assertDoesNotExist()
        assertEquals(Screen.Timeline, app.navigator.current)

        systemBack()
        assertEquals(Screen.Now, app.navigator.current)
    }

    @Test
    fun `a rewind shows what it will undo, and cancel changes nothing`() {
        val app = show()
        val log = app.state().log
        val texts = texts(app)

        rewindTo(2, texts[2])
        sees("Undo 2 acts?")
        sees("Round 1: ${texts[0]}")
        sees("Round 1: ${texts[1]}")
        sees("Stays: ${texts[2]}")
        compose.assertScreenRules()
        compose.tapAsShown("Cancel")

        compose.onNodeWithText("Undo 2 acts?").assertDoesNotExist()
        assertEquals(log, app.state().log)
    }

    @Test
    fun `a long rewind is asked about without composing every act it undoes`() {
        show(device.start(game(seats = 3) { repeat(400) { endTurn() } }, Screen.Timeline))
        // The heading and 401 acts: the oldest stands last.
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(401)
        openAct(compose.onAllNodesWithTag(ACT).fetchSemanticsNodes().lastIndex)
        offersRewind().performClick()
        sees("Undo 400 acts?")

        val rows = compose.onAllNodesWithText("Round 1: ", substring = true).fetchSemanticsNodes().size
        assertTrue(rows in 1..<100, "$rows rows composed")
    }

    @Test
    fun `a confirmed rewind is one record, and redo restores the game`() {
        val app = show()
        val before = app.state()
        val texts = texts(app)

        rewindTo(2, texts[2])
        compose.tapAsShown("Rewind")

        val after = app.state().log
        assertEquals(before.log.records.size + 1, after.records.size)
        assertEquals(2, (after.records.last() as Undo).acts)
        compose.onNodeWithText("Anna ended turn").assertDoesNotExist()

        repeat(2) { compose.onNodeWithText("Redo:", substring = true).performClick() }
        compose.waitForIdle()
        assertEquals(before.game, app.state().game)
        sees("Anna ended turn")
    }

    @Test
    fun `a touch on the rewind question restores the brightness`() {
        val app = show()
        rewindTo(2, texts(app)[2])
        compose.mainClock.advanceTimeBy(121_000)
        assertNotEquals(BRIGHTNESS_OVERRIDE_NONE, brightness())

        compose.onNodeWithText("Undo 2 acts?").performTouchInput { click() }

        compose.onNode(isDialog()).assertExists()
        assertEquals(BRIGHTNESS_OVERRIDE_NONE, brightness())
    }

    @Test
    fun `corrections open as six rows, and back closes each form`() {
        val app = show()
        compose.tapAsShown("Correct")
        forms.forEach(::sees)
        compose.onNodeWithContentDescription("Anna VP plus 1").assertDoesNotExist()
        compose.assertScreenRules()

        for (form in forms) {
            compose.tapAsShown(form)
            compose.assertScreenRules()
            systemBack()
            forms.forEach(::sees)
            assertEquals(Screen.Timeline, app.navigator.current)

            compose.tapAsShown(form)
            compose.onNodeWithContentDescription("Close").performClick()
            forms.forEach(::sees)
        }
    }

    @Test
    fun `a correction is made from the timeline and listed with the acts`() {
        val app = show()

        compose.tapAsShown("Correct")
        compose.tapAsShown("Points")
        compose.onNodeWithContentDescription("Anna VP plus 1").performClick()
        compose.waitForIdle()

        assertEquals(2, app.state().game.points(ANNA))
        compose.tapAsShown("Acts")
        // Listed twice: the act of the game so far and the correction.
        compose.onAllNodesWithText("Anna +1 VP").assertCountEquals(2)
    }

    @Test
    fun `a finished game opens on its summary, and the acts are a tap away`() {
        play.endGame(BEN)
        show()

        compose.onNodeWithText("Ben wins").assertExists()
        compose.onNodeWithText("Share as image").assertIsDisplayed()
        compose.assertScreenRules()
        compose.tapAsShown("Acts")
        compose.onNodeWithText("Ben won").assertExists()
    }

    @Test
    fun `a read-only game offers no rewind`() {
        device.start(play)
        device.damageOpenGame()
        val app = device.start()
        app.openGame(app.savedGames().single().id)
        app.navigator.open(Screen.Timeline)
        show(app)

        sees("Anna ended turn")
        compose.onNodeWithText("Correct").assertDoesNotExist()
        compose.onNodeWithText("Summary").assertExists()
        openAct(2)
        offersRewind().assertDoesNotExist()
    }

    @Test
    fun `an act stays open while the game goes on`() {
        val app = show()
        val texts = texts(app)
        openAct(1)

        compose.runOnUiThread { app.session.perform { endTurn() } }
        compose.waitForIdle()

        compose.onNodeWithContentDescription("Rewind to here: ${texts[1]}").assertExists()
        compose.onNodeWithText("Keeps this act, takes back 2 acts after it").assertExists()
    }

    @Test
    fun `the rewind question stays and says that the game has moved on`() {
        val app = show()
        rewindTo(2, texts(app)[2])
        compose.onNodeWithText("moved on", substring = true).assertDoesNotExist()

        compose.runOnUiThread { app.session.perform { endTurn() } }
        compose.waitForIdle()

        compose.onNodeWithText("Undo 3 acts?").assertExists()
        compose.onNodeWithText("moved on", substring = true).assertExists()
    }

    @Test
    fun `each act says when it was done`() {
        show()
        val time = Regex("[0-2][0-9]:[0-5][0-9]")
        val rows = compose.onAllNodesWithTag(ACT).fetchSemanticsNodes()

        assertTrue(rows.all { row -> row.config[SemanticsProperties.Text].any { time.matches(it.text) } })
    }
}
