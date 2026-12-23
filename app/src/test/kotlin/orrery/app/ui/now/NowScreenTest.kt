package orrery.app.ui.now

import androidx.compose.material3.Text
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import orrery.app.PHONE
import orrery.app.ui.design.OrreryTheme
import orrery.app.ui.design.Window
import orrery.game.event.GameEvent
import orrery.game.event.Passed
import orrery.game.event.PhaseEntered
import orrery.game.event.TurnEnded
import orrery.game.round.Phase
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.Script
import orrery.testkit.game

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class NowScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val acts = mutableListOf<List<GameEvent>>()

    private fun show(play: Script) = compose.setContent {
        OrreryTheme { Window { NowScreen(play.state, { acts += play.state.it() }, agenda = { Text("agenda slot") }) } }
    }

    @Test
    fun `ending a turn and passing are one tap each`() {
        show(game(seats = 3))
        compose.onNodeWithText("Next: Ben").assertIsDisplayed()
        compose.onNodeWithText("End turn").performClick()
        compose.onNodeWithText("Pass").performClick()
        assertEquals(listOf<List<GameEvent>>(listOf(TurnEnded(ANNA)), listOf(Passed(ANNA))), acts)
    }

    @Test
    fun `when everyone has passed the next round is offered`() {
        show(game(seats = 3) { repeat(3) { pass() } })
        compose.onNodeWithText("Everyone has passed").assertIsDisplayed()
        compose.onNodeWithText("Next round").performClick()
        assertEquals(1, acts.size)
    }

    @Test
    fun `the agenda phase shows the agenda panel`() {
        show(game(seats = 3) { act { listOf(PhaseEntered(Phase.Agenda)) } })
        compose.onNodeWithText("agenda slot").assertIsDisplayed()
    }

    @Test
    fun `a game that is over names its winner and offers no turn or round`() {
        show(game(seats = 3) { endGame(BEN) })
        compose.onNodeWithText("Ben has won").assertIsDisplayed()
        listOf("End turn", "Pass", "Next round").forEach { compose.onNodeWithText(it).assertDoesNotExist() }
    }
}
