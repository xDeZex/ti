package orrery.app.ui.now

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import orrery.app.Device
import orrery.app.PHONE
import orrery.app.Screen
import orrery.app.Shell
import orrery.app.assertScreenRules
import orrery.game.round.Phase
import orrery.game.score.unrevealed
import orrery.testkit.Script
import orrery.testkit.game

/** The objectives that lie face up on the table from setup get into the app. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class ObjectivesEntryTest {
    @get:Rule
    val compose = createComposeRule()

    private fun show(play: Script) = Device().start(play, Screen.Now).also { app ->
        compose.setContent { Shell(app) }
    }

    private fun picking() = game(seats = 6, startIn = Phase.Strategy)

    private fun cards() = picking().state.unrevealed().sortedWith(compareBy({ it.stage }, { it.name }))

    private fun enter(row: String, card: String) {
        compose.onNodeWithText(row).performScrollTo().performClick()
        compose.onNodeWithText("$card · stage 1").performClick()
    }

    @Test
    fun `round one asks for the two cards of setup until they are in`() {
        val (first, second) = cards()
        val app = show(picking())

        enter("Turn up 2 objectives", first.name)
        enter("Turn up 1 objective", second.name)

        compose.onNodeWithText("Turn up", substring = true).assertDoesNotExist()
        val revealed = app.session.state.value!!.game.score.revealed
        assertEquals(listOf(first.id, second.id), revealed)
    }

    @Test
    fun `the row is there after the last pick too, and never takes the place of the brass`() {
        show(game(seats = 6, startIn = Phase.Strategy) { pick(1, 2, 3, 4, 5, 6) })
        compose.onNodeWithText("Turn up 2 objectives").performScrollTo()
        compose.onNodeWithText("Start action phase").assertExists()
        compose.assertScreenRules()
    }

    @Test
    fun `later rounds do not ask on Now while they are picking`() {
        show(
            game(seats = 6) {
                everyonePasses()
                nextRound()
            },
        )
        compose.onNodeWithText("Turn up", substring = true).assertDoesNotExist()
    }

    @Test
    fun `scoring offers to turn up what is missing and claims no empty table`() {
        val (first, second) = cards()
        val app = show(game(seats = 3) { everyonePasses() })
        compose.onNodeWithText("None face up yet").assertDoesNotExist()
        compose.onNodeWithText("2 face up, not entered yet").performScrollTo()

        enter("Reveal an objective", first.name)
        enter("Reveal an objective", second.name)

        compose.onNodeWithText("Reveal an objective").assertDoesNotExist()
        compose.onNodeWithText("not entered yet", substring = true).assertDoesNotExist()
        assertEquals(2, app.session.state.value!!.game.score.revealed.size)
    }
}
