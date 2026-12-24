package orrery.app.ui.now

import androidx.compose.material3.Text
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import orrery.app.PHONE
import orrery.app.ui.design.OrreryTheme
import orrery.app.ui.design.Window
import orrery.game.round.Phase
import orrery.game.round.StatusStep
import orrery.game.round.finishStep
import orrery.testkit.Script
import orrery.testkit.game

/** "Leave early" read as a player leaving the table. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class SkipAheadTest {
    @get:Rule
    val compose = createComposeRule()

    private fun heads(play: Script, heading: String) {
        compose.setContent {
            OrreryTheme { Window { NowScreen(play.state, {}, agenda = { Text("agenda slot") }) } }
        }
        compose.onNodeWithText(heading).assertExists()
        compose.onAllNodesWithText("Leave", substring = true).assertCountEquals(0)
    }

    @Test
    fun `the ways past the picks`() = heads(game(seats = 3, startIn = Phase.Strategy), "Skip ahead")

    @Test
    fun `the ways past scoring`() = heads(game(seats = 3) { everyonePasses() }, "Skip ahead")

    @Test
    fun `the other way out of the steps at the table`() = heads(
        game(seats = 3) {
            everyonePasses()
            act { finishStep(StatusStep.ScoreObjectives) }
            act { finishStep(StatusStep.RevealObjective) }
        },
        "Or go on to",
    )
}
