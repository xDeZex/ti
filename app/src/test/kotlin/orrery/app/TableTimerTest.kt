package orrery.app

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import orrery.app.ui.now.crowded
import orrery.app.ui.table.midRound
import orrery.game.clock.TimerRules
import orrery.game.round.endTurn
import orrery.store.TableLook
import orrery.testkit.Script

private const val SECOND = 1_000L
private const val MINUTE = 60 * SECOND

/** Five minutes a turn and ten in the bank, in the middle of the table; Cleo has the turn. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = PHONE)
class TableTimerTest {
    @get:Rule
    val compose = createComposeRule()

    private val device = Device()

    private fun show(play: Script = midRound(6), look: TableLook = TableLook()) =
        device.start(play, Screen.Table, TimerRules.Default).also {
            it.chooseTable(look)
            compose.setContent { Shell(it) }
        }

    private fun pass(millis: Long) {
        device.clock.time += millis
        compose.mainClock.advanceTimeBy(1_100)
        compose.waitForIdle()
    }

    @Test
    fun `standing it counts the turn down, and every seat shows its bank`() = counts(TableLook())

    @Test
    fun `lying flat, too`() = counts(TableLook(flat = true))

    /** Every one of the six seats has its bank. */
    private fun counts(look: TableLook) {
        show(look = look)
        compose.onNodeWithText("5:00").assertWhole()
        compose.onAllNodesWithText("Bank 10:00").onFirst().assertWhole()
        compose.onAllNodesWithContentDescription("bank 10:00", substring = true).assertCountEquals(6)
        compose.onAllNodesWithText("0 min").assertCountEquals(0)

        pass(6 * MINUTE)
        compose.onNodeWithText("From the bank").assertIsDisplayed()
        compose.onNodeWithText("9:00").assertIsDisplayed()
        compose.onNodeWithText("Bank 9:00").assertIsDisplayed()

        pass(9 * MINUTE + 5 * SECOND)
        compose.onNodeWithText("+0:05").assertIsDisplayed()
        compose.onNodeWithText("Over time").assertIsDisplayed()
        compose.onNodeWithText("End turn").performClick()
        compose.onNodeWithText("5:00").assertIsDisplayed()
        compose.onNodeWithText("Bank 0:00").assertIsDisplayed()
    }

    @Test
    fun `a tile with room says Bank also beside Passed and Next`() {
        show(look = TableLook(flat = true))

        compose.onNodeWithText("Passed").assertExists()
        compose.onNodeWithText("Next").assertExists()
        compose.onAllNodesWithText("10:00").assertCountEquals(0)
    }

    @Test
    fun `a pause covers the clock and holds it`() {
        show()
        pass(MINUTE)
        compose.onNodeWithText("Pause").performClick()
        pass(30 * MINUTE)
        compose.onNodeWithText("4:00").assertDoesNotExist()
        compose.onNodeWithText("Resume").performClick()
        compose.onNodeWithText("4:00").assertIsDisplayed()
    }

    @Test
    fun `a turn ended on another device gives the next one a whole allowance at once`() {
        val app = show()
        pass(3 * MINUTE)
        compose.onNodeWithText("2:00").assertIsDisplayed()
        app.session.perform { endTurn() }
        compose.onNodeWithText("5:00").assertIsDisplayed()
        pass(-2 * SECOND)
        compose.onNodeWithText("5:00").assertIsDisplayed()
    }

    @Test
    fun `outside a turn the clock stands above the panel, and there is one pause`() {
        show(midRound(6).apply { play(3) })
        compose.onNodeWithText("Pause").assertInReach()
        // The new speaker is still owed, which is part of the turn.
        compose.onNodeWithText("5:00").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = PHONE_INSET)
    fun `on a phone all of the turn stays in reach`() = inReach(TableLook())

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS_INSET)
    fun `on a phone on its side, too`() = inReach(TableLook())

    @Test
    @Config(qualifiers = PHONE_INSET)
    fun `and on one that lies flat`() = inReach(TableLook(flat = true))

    @Test
    @Config(qualifiers = TABLET)
    fun `with eight long names a tablet that lies flat has room for all of it`() = inReach(TableLook(flat = true))

    @Test
    @Config(qualifiers = TABLET)
    fun `and one that stands`() = inReach(TableLook())

    private fun inReach(look: TableLook) {
        show(crowded(), look)
        repeat(4) {
            compose.onNodeWithText("5:00").assertWhole()
            compose.onAllNodesWithText("Bank 10:00").onFirst().assertWhole()
            compose.onNodeWithText("Pass").assertInReach()
            compose.onNodeWithContentDescription("Leave table view").assertInReach()
            compose.onNodeWithText("End turn").assertInReach().performClick()
        }
    }

    @Test
    fun `a game only looked at has no clock that runs`() {
        device.start(midRound(3), Screen.Table, TimerRules.Default)
        device.damageOpenGame()
        val app = device.start()
        compose.setContent { Shell(app) }
        compose.onNodeWithText("Bank 10:00").assertDoesNotExist()
        assertEquals(Screen.Table, app.navigator.current)
    }
}
