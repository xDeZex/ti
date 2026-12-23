package orrery.app.ui.score

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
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
import orrery.app.ui.design.OrreryTheme
import orrery.app.ui.design.Window
import orrery.catalog.ObjectiveId
import orrery.catalog.VpSourceId
import orrery.game.GrantId
import orrery.game.event.GameEvent
import orrery.game.score.addPoints
import orrery.game.score.adjustPoints
import orrery.game.score.endGame
import orrery.game.score.leader
import orrery.game.score.losePoint
import orrery.game.score.reopenGame
import orrery.game.score.reveal
import orrery.game.score.setSecretCount
import orrery.game.score.toggleScore
import orrery.game.score.transferPoint
import orrery.game.score.unreveal
import orrery.game.score.unrevealed
import orrery.game.setup.nameOf
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.Script
import orrery.testkit.game

/** Each tap sends what the game's command makes of it. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class LedgerTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val acts = mutableListOf<List<GameEvent>>()

    private fun show(play: Script) = compose.setContent {
        OrreryTheme { Window { ScoreScreen(play.state, { command -> acts += play.state.command() }) } }
    }

    private fun tap(text: String) = compose.onNodeWithText(text).performScrollTo().performClick()

    private fun press(description: String) =
        compose.onNodeWithContentDescription(description).performScrollTo().performClick()

    /** An item of the open menu, which is a window of its own and does not scroll. */
    private fun choose(item: String) = compose.onNodeWithText(item).performClick()

    /** The arrow of the ledger's head, which stays put while the ledger scrolls. */
    private fun back() = compose.onNodeWithContentDescription("Back").performClick()

    private fun sent(vararg expected: List<GameEvent>) = assertEquals(expected.toList(), acts)

    private fun benWithSupport() = game(seats = 3) { act { addPoints(BEN, VpSourceId("sftt")) } }

    @Test
    fun `a point in the ledger is lost or moved`() {
        val play = benWithSupport()
        show(play)
        press("1. Ben 1")
        compose.onNodeWithText("1 point").assertIsDisplayed()
        compose.onNodeWithText("Round 1").assertIsDisplayed()
        press("More: Support for the Throne")
        choose("Lose point")
        press("More: Support for the Throne")
        compose.onNodeWithText("Move to Cleo").assertExists()
        compose.onNodeWithText("Move to Ben").assertDoesNotExist()
        choose("Move to Anna")
        sent(play.state.losePoint(GrantId(1)), play.state.transferPoint(GrantId(1), ANNA))
    }

    @Test
    fun `back leads from the ledger to the board`() {
        show(benWithSupport())
        press("1. Ben 1")
        back()
        compose.onNodeWithText("Standings").assertExists()
        compose.onNodeWithText("Points from").assertDoesNotExist()

        press("1. Ben 1")
        compose.waitForIdle()
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithText("Standings").assertExists()
        compose.onNodeWithText("Points from").assertDoesNotExist()
    }

    @Test
    fun `secrets are counted and scored from the ledger`() {
        val play = game(seats = 3)
        show(play)
        press("2. Ben 0")
        compose.onNodeWithText("0 points").assertExists()
        compose.onNodeWithText("No points yet").assertExists()
        compose.onNodeWithText("Held or scored").assertExists()
        press("Held or scored plus 1")
        tap("Score a secret")
        tap("Adapt New Strategies")
        sent(play.state.setSecretCount(BEN, 2), play.state.toggleScore(BEN, ObjectiveId("ans")))
    }

    @Test
    fun `points are added from the other sources, up or down`() {
        val play = game(seats = 3)
        show(play)
        press("2. Ben 0")
        press("Custodians token +1")
        press("Mutiny minus 1")
        sent(
            play.state.addPoints(BEN, VpSourceId("custodians")),
            play.state.addPoints(BEN, VpSourceId("mutiny"), -1),
        )
    }

    @Test
    fun `the total is changed by hand at the end of the ledger`() {
        val play = benWithSupport()
        show(play)
        compose.onNodeWithText("Adjust by hand").assertDoesNotExist()
        compose.onNodeWithContentDescription("Ben plus 1").assertDoesNotExist()
        press("1. Ben 1")
        compose.onNodeWithText("Adjust by hand").assertExists()
        compose.onNodeWithContentDescription("Ben has 1").assertExists()
        press("Ben plus 1")
        press("Ben minus 1")
        sent(play.state.adjustPoints(BEN, 1), play.state.adjustPoints(BEN, -1))
    }

    @Test
    fun `advice holds an act until it is wanted anyway`() {
        val app = Device().start(game(seats = 3) { act { addPoints(ANNA, VpSourceId("custodians")) } }, Screen.Score)
        compose.setContent { Shell(app) }
        press("2. Ben 0")
        press("Custodians token +1")
        compose.onNodeWithText("Cancel").performClick()
        compose.onNodeWithText("Anyway").assertDoesNotExist()
        compose.onNodeWithText("0 points").assertExists()

        press("Custodians token +1")
        compose.onNodeWithText("Anyway").performClick()
        compose.onNodeWithText("1 point").assertExists()
    }

    @Test
    fun `a ledger line says what taking it away does`() {
        val play = game(seats = 3) {
            reveal(ObjectiveId("corner"))
            score(BEN, ObjectiveId("corner"))
            act { addPoints(BEN, VpSourceId("sftt")) }
            act { addPoints(BEN, VpSourceId("mutiny"), -1) }
        }
        show(play)
        press("1. Ben 1")
        compose.onAllNodesWithText("−1").onFirst().assertExists()
        press("More: Corner the Market")
        compose.onNodeWithText("Move to Anna").assertDoesNotExist()
        choose("Lose point")
        press("More: Support for the Throne")
        choose("Lose point")
        press("More: Mutiny")
        choose("Remove penalty")
        sent(
            play.state.losePoint(GrantId(1)),
            play.state.losePoint(GrantId(2)),
            play.state.losePoint(GrantId(3)),
        )
    }

    @Test
    fun `a revealed objective is removed only in edit mode`() {
        val play = game(seats = 3) { reveal(ObjectiveId("corner")) }
        show(play)
        val remove = compose.onNodeWithContentDescription("Remove Corner the Market")
        remove.assertDoesNotExist()
        tap("Edit")
        tap("Done")
        remove.assertDoesNotExist()
        tap("Edit")
        remove.assertHeightIsAtLeast(48.dp)
        press("Remove Corner the Market")
        sent(play.state.unreveal(ObjectiveId("corner")))
        remove.assertDoesNotExist()
    }

    @Test
    fun `with the deck spent the leader can be made the winner`() {
        val play = game(seats = 3) {
            repeat(10) { act { listOfNotNull(unrevealed().firstOrNull()).flatMap { reveal(it.id) } } }
        }
        show(play)
        compose.onNodeWithText("No card left to reveal", substring = true).assertExists()
        tap("End the game: ${play.state.nameOf(play.state.leader())} wins")
        sent(play.state.endGame(play.state.leader()))
    }

    @Test
    fun `a game with nothing to end has no Game group`() {
        show(benWithSupport())
        compose.onNodeWithText("to 10 points").assertExists()
        compose.onNodeWithText("Game").assertDoesNotExist()
        compose.onNodeWithText("End the game", substring = true).assertDoesNotExist()
    }

    @Test
    fun `a won game says who won and can be reopened`() {
        val play = game(seats = 3) { act { endGame(BEN) } }
        show(play)
        compose.onNodeWithText("Winner").assertExists()
        compose.onNodeWithText("Ben has won").assertExists()
        tap("Reopen game")
        sent(play.state.reopenGame())
    }
}
