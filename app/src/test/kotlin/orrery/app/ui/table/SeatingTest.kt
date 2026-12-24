package orrery.app.ui.table

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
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
import orrery.app.TABLET
import orrery.app.assertInReach
import orrery.game.round.Phase
import orrery.game.round.finishStatus
import orrery.game.round.play
import orrery.store.TableLook
import orrery.testkit.Script
import orrery.testkit.game

private const val MOVED = "Everybody moved one place"

/** Outside the turns no seats are drawn, so a tap on "Seats" shows the ring of them. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class SeatingTest {
    @get:Rule
    val compose = createComposeRule()

    private fun show(play: Script): AppState {
        val app = Device().start(play, Screen.Table).also { it.chooseTable(TableLook(flat = true)) }
        compose.setContent { Shell(app) }
        return app
    }

    private fun seats() = compose.onNodeWithContentDescription("Shift the seats")

    private fun places() = listOf("Anna", "Ben", "Cleo").map {
        compose.onNode(hasContentDescription("$it, ", substring = true)).fetchSemanticsNode().positionInRoot
    }

    @Test
    fun `during the picks every tap on Seats shows where everybody then sits`() = everyTapShows()

    @Test
    @Config(qualifiers = TABLET)
    fun `so it does on a tablet`() = everyTapShows()

    private fun everyTapShows() {
        show(game(seats = 3, startIn = Phase.Strategy))
        compose.onNodeWithText("Anna picks").assertIsDisplayed()

        seats().performClick()
        compose.onNodeWithText(MOVED).assertIsDisplayed()
        val first = places()
        seats().performClick()
        assertNotEquals(first, places())

        compose.onNodeWithText("Done").assertInReach().performClick()
        compose.onNodeWithText("Anna picks").assertIsDisplayed()
        compose.onNodeWithText(MOVED).assertDoesNotExist()
    }

    @Test
    fun `while a strategy card is answered the ring takes no turn's end`() {
        show(
            game(seats = 3, startIn = Phase.Strategy) {
                pick(1, 2, 4, 8, 3, 5)
                startActionPhase()
                play(1)
            },
        )
        seats().performClick()

        compose.onNodeWithText(MOVED).assertIsDisplayed()
        compose.onNodeWithText("End turn").assertDoesNotExist()
        compose.onNodeWithText("Pass").assertDoesNotExist()
    }

    @Test
    fun `in a turn the ring is there already and stays as it is`() {
        show(
            game(seats = 3, startIn = Phase.Strategy) {
                pick(1, 2, 4, 8, 3, 5)
                startActionPhase()
            },
        )
        val before = places()
        seats().performClick()

        assertNotEquals(before, places())
        compose.onNodeWithText("End turn").assertIsDisplayed()
        compose.onNodeWithText(MOVED).assertDoesNotExist()
        assertEquals(3, places().distinct().size)
    }

    @Test
    fun `a card played after Seats in a turn is not covered by the ring`() {
        val app = show(
            game(seats = 3, startIn = Phase.Strategy) {
                pick(1, 2, 4, 8, 3, 5)
                startActionPhase()
            },
        )
        seats().performClick()
        compose.runOnIdle {
            app.session.perform { play(setup.ruleset.strategyCards().first { it.initiative == 1 }.id) }
        }
        compose.waitForIdle()
        compose.onNodeWithText(MOVED).assertDoesNotExist()
    }

    @Test
    fun `the ring goes when play moves on under it, though the same player is waited for`() {
        val app = show(game(seats = 3) { everyonePasses() })
        seats().performClick()
        compose.onNodeWithText(MOVED).assertIsDisplayed()

        compose.runOnIdle { app.session.perform { finishStatus() } }
        compose.waitForIdle()

        compose.onNodeWithText(MOVED).assertDoesNotExist()
    }
}
