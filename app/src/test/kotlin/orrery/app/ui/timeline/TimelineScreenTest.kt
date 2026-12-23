package orrery.app.ui.timeline

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import kotlin.test.assertEquals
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
import orrery.game.log.Undo
import orrery.game.log.timeline
import orrery.game.score.points
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.game

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class TimelineScreenTest {
    @get:Rule
    val compose = createComposeRule()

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

    private fun rewindTo(text: String) = compose.onNodeWithContentDescription("Rewind to here: $text").performClick()

    @Test
    fun `acts are listed under their round`() {
        show()
        sees("Round 1")
        sees("Anna ended turn")
    }

    @Test
    fun `a rewind shows what it will undo, and cancel changes nothing`() {
        val app = show()
        val log = app.state().log
        val texts = timeline(app.state().catalog, log.liveActs).map { it.text }

        rewindTo(texts[2])
        sees("Undo 2 acts?")
        sees("Round 1: ${texts[0]}")
        sees("Round 1: ${texts[1]}")
        compose.onNodeWithText("Cancel").performClick()

        compose.onNodeWithText("Undo 2 acts?").assertDoesNotExist()
        assertEquals(log, app.state().log)
    }

    @Test
    fun `a confirmed rewind is one record, and redo restores the game`() {
        val app = show()
        val before = app.state()
        val texts = timeline(before.catalog, before.log.liveActs).map { it.text }

        rewindTo(texts[2])
        compose.onNodeWithText("Rewind").performClick()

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
    fun `a correction is made from the timeline and listed with the acts`() {
        val app = show()

        compose.onNodeWithText("Correct").performClick()
        compose.onNodeWithContentDescription("Anna VP plus 1").performClick()
        compose.waitForIdle()

        assertEquals(2, app.state().game.points(ANNA))
        compose.onNodeWithText("Acts").performClick()
        // Listed twice: the act of the game so far and the correction.
        compose.onAllNodesWithText("Anna +1 VP").assertCountEquals(2)
    }

    @Test
    fun `a finished game opens on its summary, and the acts are a tap away`() {
        play.endGame(BEN)
        show()

        compose.onNodeWithText("Ben wins").assertExists()
        compose.onNodeWithText("Acts").performClick()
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
        compose.onNodeWithContentDescription("Rewind to here", substring = true).assertDoesNotExist()
    }
}
