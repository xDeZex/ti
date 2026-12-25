package orrery.app

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import orrery.game.agenda.Choice
import orrery.testkit.Script
import orrery.testkit.abstain
import orrery.testkit.agendaPhase
import orrery.testkit.game
import orrery.testkit.openAgenda
import orrery.testkit.vote

/** The one vote that is half entered in a game, wherever its ballot stands. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class HalfVoteTest {
    @get:Rule
    val compose = createComposeRule()

    private val device = Device()
    private lateinit var app: AppState

    private fun show(set: (@Composable () -> Unit) -> Unit = compose::setContent, play: Script.() -> Unit = {}) {
        app = device.start(
            game(seats = 3) {
                agendaPhase()
                openAgenda("Test motion")
                play()
            },
        )
        set { Shell(app) }
    }

    private fun go(move: AppState.() -> Unit) {
        compose.runOnIdle { app.move() }
        compose.waitForIdle()
    }

    private fun undo() = go { session.undo(seen = session.state.value!!.log.records.size) }

    private fun half() {
        compose.tapButton("For")
        compose.tapButton("7")
        entered(7)
    }

    private fun entered(votes: Int) =
        compose.onNodeWithContentDescription("Entered $votes").performScrollTo().assertIsDisplayed()

    private fun fresh() {
        compose.onNodeWithText("Choose an outcome").assertExists()
        entered(0)
    }

    @Test
    fun `it is there again after a look at Home`() {
        show()
        half()
        val id = app.session.state.value!!.id
        go { navigator.home() }
        go { openGame(id) }
        entered(7)
        compose.pinned("Cast").performClick()
        compose.sees("For 7")
    }

    @Test
    fun `it is the same on Now and in table view`() {
        show()
        half()
        go { navigator.open(Screen.Table) }
        entered(7)
        compose.tapButton("Clear")
        compose.tapButton("9")
        go { navigator.back() }
        entered(9)
        go { navigator.open(Screen.Table) }
        entered(9)
    }

    @Test
    fun `it survives a kill, on Now, in table view and at Home`() {
        val restoration = StateRestorationTester(compose)
        show(restoration::setContent)
        half()
        restoration.emulateSavedInstanceStateRestore()
        entered(7)
        go { navigator.open(Screen.Table) }
        restoration.emulateSavedInstanceStateRestore()
        entered(7)
        val id = app.session.state.value!!.id
        go { navigator.home() }
        restoration.emulateSavedInstanceStateRestore()
        go { openGame(id) }
        entered(7)
    }

    @Test
    fun `a vote taken back starts afresh, also the last one`() {
        show { repeat(2) { abstain() } }
        half()
        compose.pinned("Cast").performClick()
        compose.pinned("Record For").assertIsDisplayed()
        undo()
        fresh()
        half()
        undo()
        fresh()
    }

    @Test
    fun `it is gone where the vote was cast in table view`() {
        show()
        half()
        go { navigator.open(Screen.Table) }
        compose.pinned("Cast").performClick()
        go { navigator.back() }
        compose.sees("For 7")
        fresh()
    }

    @Test
    fun `it is not another game's`() {
        show()
        half()
        go {
            navigator.home()
            startGame(
                game(seats = 3) {
                    agendaPhase()
                    openAgenda("Test motion")
                }.log.liveActs.flatMap { it.events },
            )
        }
        fresh()
    }

    @Test
    fun `it stays under the sheet in which another vote is changed`() {
        show { vote(Choice.Against, 2) }
        half()
        compose.onNodeWithContentDescription("More: Ben").performScrollTo().performClick()
        compose.tap("Change vote")
        compose.onNodeWithText("Ben changes the vote").assertIsDisplayed()
        compose.onNodeWithContentDescription("Close").performClick()
        entered(7)
    }
}
