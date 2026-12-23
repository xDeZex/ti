package orrery.app.ui.score

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import orrery.app.Device
import orrery.app.PHONE
import orrery.app.Screen
import orrery.app.Shell
import orrery.catalog.GalacticEventId
import orrery.game.round.finishStep
import orrery.game.round.stepsToDo
import orrery.game.sheet.Counter
import orrery.game.sheet.adjustCounter
import orrery.testkit.ANNA
import orrery.testkit.BASE_GAME
import orrery.testkit.BEN
import orrery.testkit.Script
import orrery.testkit.game

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class EndGamePromptTest {
    @get:Rule
    val compose = createComposeRule()

    private val question = "Ben has 10. End the game?"

    private fun tap(text: String) = compose.onNodeWithText(text).performClick()

    private fun show(screen: Screen.InGame, play: Script = game(seats = 3) { points(BEN, 10) }) {
        val app = Device().start(play, screen)
        compose.setContent { Shell(app) }
    }

    @Test
    fun `reaching the target asks, and ending names the winner`() {
        show(Screen.Score)
        compose.onNodeWithText(question).assertIsDisplayed()
        tap("End game")
        compose.onNodeWithText(question).assertDoesNotExist()
        compose.onNodeWithText("Ben wins").assertIsDisplayed()
    }

    @Test
    fun `keep playing is not asked again on another screen`() {
        show(Screen.Now)
        tap("Keep playing")
        tap("Score")
        compose.onNodeWithText(question).assertDoesNotExist()
    }

    /** Anna and Ben are level at ten in a game of Civilized Society; Ben has the trade goods. */
    private fun level() = game(
        seats = 3,
        ruleset = BASE_GAME.copy(
            thundersEdge = true,
            galacticEvents = setOf(GalacticEventId("civilized_society")),
        ),
    ) {
        points(ANNA, 10)
        points(BEN, 10)
        act { adjustCounter(BEN, Counter.TradeGoods, 2) }
    }

    @Test
    fun `an event that moves the end to the status phase is not asked about before`() {
        show(Screen.Score, level())
        compose.onNodeWithText(question).assertDoesNotExist()
    }

    @Test
    fun `a tie is explained, and the table may name another winner`() {
        val play = level().apply {
            everyonePasses()
            state.stepsToDo().forEach { step -> act { finishStep(step) } }
        }
        show(Screen.Score, play)
        compose.onNodeWithText(question).assertIsDisplayed()
        compose.onNodeWithText("Level on points. Tie break: Ben 2, Anna 0.").assertIsDisplayed()
        tap("Anna wins instead")
        compose.onNodeWithText("Anna wins").assertIsDisplayed()
    }
}
