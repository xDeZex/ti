package orrery.app

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.test.espresso.Espresso
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import orrery.app.ui.agenda.Advised
import orrery.game.event.TurnEnded
import orrery.game.log.Advice
import orrery.game.log.Command
import orrery.game.round.activeSeat
import orrery.game.round.endTurn
import orrery.game.score.adjustPoints
import orrery.game.score.points
import orrery.game.sheet.Counter
import orrery.game.sheet.adjustCounter
import orrery.game.sheet.count
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.CLEO
import orrery.testkit.game

private const val REASON = "Not so fast."
private const val MOVED = "The game changed while you were deciding, so nothing was done."

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class AdviceGateTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val device = Device()
    private var app = device.start(game(seats = 3))
    private var screen by mutableStateOf<Screen.InGame>(Screen.Now)

    /** Another device can act in the game from here on. */
    private fun share() {
        app.session.shared = SharedStill(elsewhere = false)
    }

    private val problem get() = app.session.state.value!!.problem
    private val tokens get() = app.session.state.value!!.game.count(ANNA, Counter.Tactic)

    /** More command tokens than a player has, for as long as Ben has no point. */
    private val tooMany: Command = { if (points(BEN) == 0) adjustCounter(ANNA, Counter.Tactic, 30) else emptyList() }

    /** A sheet of the agenda, which weighs its own acts, for as long as Cleo has no point. */
    private fun showSheet() = compose.setContent {
        AdviceGate(app.session, screen) { gated ->
            val session by app.session.state.collectAsState()
            val game = session!!.game
            if (game.points(CLEO) == 0) {
                Advised(game, gated, app.session::perform) { act -> Button({ act(tooMany) }) { Text("Add") } }
            }
        }
    }

    private val tooManyReason get() = compose.onNodeWithText("command tokens", substring = true)

    /** Another device's act, and then the tap on what was drawn before it. */
    private fun anywayBeforeItIsDrawn(meanwhile: Command) {
        val tap = compose.onNodeWithText("Anyway").fetchSemanticsNode().config[SemanticsActions.OnClick].action!!
        // In one go, so that nothing can be drawn between the two.
        compose.runOnUiThread {
            app.session.perform(meanwhile)
            tap()
        }
        compose.waitForIdle()
    }

    private val acts get() = app.session.state.value!!.log.liveActs.size
    private val active get() = app.session.state.value!!.game.activeSeat()

    /** Ending a turn is advised against, a point is not. */
    private fun show() = compose.setContent {
        AdviceGate(
            app.session,
            screen,
            advice = { _, events ->
                if (events.any { it is TurnEnded }) listOf(Advice("test", REASON)) else emptyList()
            },
        ) { act ->
            Column {
                Button({ act { endTurn() } }) { Text("End") }
                Button({ act { adjustPoints(ANNA, 1) } }) { Text("Point") }
                // Both before the screen is drawn again, as two quick taps would be.
                Button({
                    act { adjustPoints(ANNA, 1) }
                    act { endTurn() }
                }) { Text("Both") }
            }
        }
    }

    private fun sheetIsGone() = compose.onNodeWithText(REASON).assertDoesNotExist()

    @Test
    fun `an act nothing speaks against is done at once`() {
        show()
        compose.tapAsShown("Point")
        sheetIsGone()
        assertEquals(2, acts)
    }

    @Test
    fun `an advised act waits and is done once by Anyway`() {
        show()
        compose.tapAsShown("End")
        compose.onNodeWithText(REASON).assertIsDisplayed()
        assertEquals(1, acts)

        compose.tapAsShown("Anyway")
        sheetIsGone()
        assertEquals(2, acts)
        assertEquals(BEN, active)
    }

    @Test
    fun `Cancel drops a waiting act`() {
        show()
        compose.tapAsShown("End")
        compose.tapAsShown("Cancel")
        sheetIsGone()
        assertEquals(1, acts)
    }

    @Test
    fun `a tap beside the sheet cancels and reaches nothing under it`() {
        show()
        compose.tapAsShown("End")
        compose.onNode(isDialog()).performTouchInput { click(topLeft + Offset(1f, 1f)) }
        sheetIsGone()
        assertEquals(1, acts)
    }

    /** A screen reader stays in a window that lies over another, and says its title as it comes up. */
    @Test
    fun `the sheet is a window of its own, entitled with its reason`() {
        show()
        compose.tapAsShown("End")
        val inSheet = hasAnyAncestor(isDialog())
        listOf("Cancel", "Anyway").forEach { compose.onNode(hasText(it) and inSheet).assertIsDisplayed() }
        compose.onNode(SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, REASON) and inSheet).assertExists()
        compose.onNode(hasText("End") and inSheet).assertDoesNotExist()
    }

    @Test
    fun `the back gesture drops a waiting act`() {
        show()
        compose.tapAsShown("End")
        compose.onNodeWithText(REASON).assertIsDisplayed()
        Espresso.pressBack()
        sheetIsGone()
        assertEquals(1, acts)
    }

    @Test
    fun `a change of the game drops a waiting act`() {
        show()
        compose.tapAsShown("End")
        // Not by a tap: the scrim takes those.
        compose.runOnIdle { app.session.perform { adjustPoints(ANNA, 1) } }
        sheetIsGone()
        compose.runOnIdle { app.session.undo() }
        sheetIsGone()
        assertEquals(1, acts)
    }

    @Test
    fun `a change of the screen drops a waiting act for good`() {
        show()
        compose.tapAsShown("End")
        compose.runOnIdle { screen = Screen.Score }
        sheetIsGone()
        compose.runOnIdle { screen = Screen.Now }
        sheetIsGone()
        assertEquals(1, acts)
    }

    @Test
    fun `an act is judged on the game as it is now, not as it was drawn`() {
        show()
        compose.tapAsShown("Both")
        compose.onNodeWithText(REASON).assertIsDisplayed()
        compose.tapAsShown("Anyway")
        assertEquals(3, acts)
    }

    @Test
    fun `a game that cannot be changed asks nothing`() {
        device.damageOpenGame()
        app = device.start()
        show()
        compose.tapAsShown("End")
        sheetIsGone()
        assertEquals(ANNA, active)
    }

    @Test
    fun `another's act that leaves the act as it was keeps the sheet`() {
        share()
        show()
        compose.tapAsShown("End")
        compose.runOnIdle { app.session.perform { adjustPoints(ANNA, 1) } }
        compose.onNodeWithText(REASON).assertIsDisplayed()

        compose.tapAsShown("Anyway")
        sheetIsGone()
        assertEquals(3, acts)
        assertEquals(BEN, active)
        assertNull(problem)
    }

    @Test
    fun `another's act that changes what it would do closes the sheet and says why`() {
        share()
        show()
        compose.tapAsShown("End")
        compose.runOnIdle { app.session.perform { endTurn() } }
        sheetIsGone()
        assertEquals(2, acts)
        assertEquals(MOVED, problem)
    }

    @Test
    fun `Anyway on a sheet that is behind the game saves the same or nothing`() {
        share()
        show()
        compose.tapAsShown("End")
        anywayBeforeItIsDrawn { endTurn() }
        assertEquals(2, acts)
        assertEquals(MOVED, problem)
    }

    @Test
    fun `Anyway on a sheet that is behind the game still does what it said`() {
        share()
        show()
        compose.tapAsShown("End")
        anywayBeforeItIsDrawn { adjustPoints(ANNA, 1) }
        assertEquals(3, acts)
        assertEquals(BEN, active)
    }

    @Test
    fun `another screen drops a waiting act without a word, shared or not`() {
        share()
        show()
        compose.tapAsShown("End")
        compose.runOnIdle { screen = Screen.Score }
        sheetIsGone()
        assertNull(problem)
    }

    @Test
    fun `a sheet's own advice survives another's act`() {
        share()
        showSheet()
        compose.tapAsShown("Add")
        compose.runOnIdle { app.session.perform { adjustPoints(ANNA, 1) } }
        tooManyReason.assertIsDisplayed()
        compose.tapAsShown("Anyway")
        tooManyReason.assertDoesNotExist()
        assertEquals(33, tokens)
    }

    @Test
    fun `a sheet's own advice closes and says why when the act has changed`() {
        share()
        showSheet()
        compose.tapAsShown("Add")
        compose.runOnIdle { app.session.perform { adjustPoints(BEN, 1) } }
        tooManyReason.assertDoesNotExist()
        assertEquals(3, tokens)
        assertEquals(MOVED, problem)
    }

    @Test
    fun `a sheet's Anyway that is behind the game saves nothing else`() {
        share()
        showSheet()
        compose.tapAsShown("Add")
        anywayBeforeItIsDrawn { adjustPoints(BEN, 1) }
        assertEquals(3, tokens)
        assertEquals(MOVED, problem)
    }

    @Test
    fun `advice that goes with its sheet says why when another's act closed it`() {
        share()
        showSheet()
        compose.tapAsShown("Add")
        compose.runOnIdle { app.session.perform { adjustPoints(CLEO, 1) } }
        tooManyReason.assertDoesNotExist()
        assertEquals(MOVED, problem)
    }

    @Test
    fun `on this device alone a sheet's advice goes with a change, without a word`() {
        showSheet()
        compose.tapAsShown("Add")
        compose.runOnIdle { app.session.perform { adjustPoints(ANNA, 1) } }
        tooManyReason.assertDoesNotExist()
        assertNull(problem)
    }
}
