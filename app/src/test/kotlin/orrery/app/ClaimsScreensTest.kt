package orrery.app

import android.view.MotionEvent
import androidx.activity.ComponentDialog
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import orrery.game.round.activeSeat
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.CLEO
import orrery.testkit.Script
import orrery.testkit.agendaPhase
import orrery.testkit.game
import orrery.testkit.openAgenda

/** What a device does otherwise once somebody has said who plays on it, and that it still does everything. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class ClaimsScreensTest {
    @get:Rule
    val compose = createComposeRule()

    private val joined = SharingState.Following(connected = true)
    private val unasked = Claims(elsewhere = setOf(ANNA), asked = false)

    private fun show(
        claims: Claims,
        play: Script = game(seats = 3),
        state: SharingState = joined,
        screen: Screen.InGame = Screen.Now,
    ): Pair<AppState, FakeSharing> {
        val app = Device().start(play, screen)
        val sharing = FakeSharing(state, claims)
        compose.setContent { Shell(app, sharing = sharing) }
        return app to sharing
    }

    private fun inDialog(text: String) =
        compose.onNode(hasText(text) and hasClickAction() and hasAnyAncestor(isDialog()))

    @Test
    fun `a joined device asks who plays on it, one tap per seat`() {
        val (_, sharing) = show(unasked)
        compose.onNodeWithText("Who plays on this phone?").assertExists()
        inDialog("Done").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Anna, on another device").assertExists()
        compose.onNodeWithContentDescription("Ben").performClick()
        compose.onNodeWithContentDescription("Cleo").performClick()
        inDialog("Done").performClick()
        compose.runOnIdle { assertEquals(listOf("claim 1,2"), sharing.asked) }
    }

    @Test
    fun `the question can be skipped`() {
        val (_, sharing) = show(unasked)
        inDialog("Nobody").performClick()
        compose.runOnIdle { assertEquals(listOf("claim "), sharing.asked) }
    }

    @Test
    fun `back and a tap beside the question do not answer it`() {
        val (_, sharing) = show(unasked)
        compose.onNodeWithContentDescription("Ben").performClick()
        compose.runOnIdle {
            val dialog = ShadowDialog.getLatestDialog()
            (dialog as ComponentDialog).onBackPressedDispatcher.onBackPressed()
            for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
                val event = MotionEvent.obtain(0, 0, action, 1f, 1f, 0)
                dialog.dispatchTouchEvent(event)
                event.recycle()
            }
        }
        compose.runOnIdle { assertEquals(emptyList(), sharing.asked) }
        inDialog("Done").performClick()
        compose.runOnIdle { assertEquals(listOf("claim 1"), sharing.asked) }
    }

    @Test
    @Config(qualifiers = TABLET)
    fun `a tablet is called one`() {
        show(unasked)
        compose.onNodeWithText("Who plays on this tablet?").assertExists()
    }

    @Test
    fun `nobody is asked twice, nor about a game that is over`() {
        val (_, sharing) = show(Claims())
        compose.onNodeWithText("Who plays on this phone?").assertDoesNotExist()
        compose.runOnIdle { sharing.claims.value = unasked }
        compose.onNodeWithText("Who plays on this phone?").assertExists()
    }

    @Test
    fun `a finished game asks nothing`() {
        show(unasked, game(seats = 3) { endGame(ANNA) })
        compose.onNodeWithText("Who plays on this phone?").assertDoesNotExist()
    }

    @Test
    fun `Seats of a shared game leads to where a device's player is chosen`() {
        show(Claims(), state = HOSTING, screen = Screen.Seats)
        compose.onNodeWithText("Who plays on this phone?").performClick()
        compose.onNodeWithText("Nobody in particular", substring = true).assertExists()
    }

    @Test
    fun `who plays here is changed under Several devices, on the host too`() {
        val (_, sharing) = show(Claims(mine = setOf(BEN)), state = HOSTING, screen = Screen.Devices)
        compose.onNodeWithContentDescription("Cleo").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Ben").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(listOf("claim 1,2", "claim "), sharing.asked) }
    }

    @Test
    fun `the turn of somebody else is ended here all the same, by a button that says whose`() {
        val (app, sharing) = show(Claims(mine = setOf(BEN)))
        compose.onNodeWithText("End turn").assertDoesNotExist()
        compose.onNodeWithText("Pass").assertDoesNotExist()
        compose.onNodeWithText("Pass for Anna").assertExists()
        compose.onNodeWithText("End Anna's turn").performClick()
        compose.onNodeWithText("Pass").assertExists()
        compose.onNodeWithText("End turn").assertExists()
        compose.runOnIdle {
            assertEquals(BEN, app.session.state.value?.game?.activeSeat())
            assertEquals(emptyList(), sharing.asked)
        }
    }

    @Test
    fun `without a claim every turn is ended as on a single device`() {
        show(Claims(elsewhere = setOf(ANNA)))
        compose.onNodeWithText("End turn").assertExists()
    }

    @Test
    fun `the table says whose turn is ended too`() {
        val app = Device().start(game(seats = 3), Screen.Table)
        compose.setContent { Shell(app, sharing = FakeSharing(joined, Claims(mine = setOf(CLEO)))) }
        compose.onNodeWithText("Pass for Anna").assertExists()
        compose.onNodeWithText("End Anna's turn").performClick()
        compose.onNodeWithText("End Ben's turn").assertExists()
        compose.onNodeWithText("Pass for Ben").performClick()
        compose.onNodeWithText("Undo: Ben passed").assertExists()
    }

    @Test
    fun `a vote of somebody else is cast by name`() {
        show(Claims(mine = setOf(CLEO)), voting())
        compose.onNodeWithText("Cast Ben's vote").assertExists()
    }

    @Test
    fun `an own vote is cast as ever`() {
        show(Claims(mine = setOf(BEN)), voting())
        compose.onNodeWithText("Cast").assertExists()
    }

    private fun voting() = game(seats = 3) {
        agendaPhase()
        openAgenda("Test motion")
    }
}
