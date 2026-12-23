package orrery.app.ui.score

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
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
import orrery.app.Device
import orrery.app.PHONE
import orrery.app.Screen
import orrery.app.Shell
import orrery.app.ui.design.OrreryTheme
import orrery.app.ui.design.Window
import orrery.catalog.ObjectiveId
import orrery.catalog.TechId
import orrery.catalog.VpSourceId
import orrery.game.agenda.Choice
import orrery.game.log.setEliminated
import orrery.game.score.addPoints
import orrery.game.sheet.gainTech
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.game
import orrery.testkit.openCard
import orrery.testkit.resolve

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class ScoreScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private fun tap(text: String) = compose.onNodeWithText(text).performScrollTo().performClick()

    @Test
    fun `an objective is revealed, scored, undone and redone`() {
        val app = Device().start(game(seats = 3), Screen.Score)
        compose.setContent { Shell(app) }
        tap("Reveal an objective")
        tap("Corner the Market · stage 1")
        val ben = compose.onNodeWithContentDescription("Ben: Corner the Market")
        ben.performScrollTo().assertIsNotSelected().performClick().assertIsSelected()
        val first = compose.onNodeWithContentDescription("1. Ben 1")
        first.assertExists()

        compose.onNodeWithText("Undo: Ben scored Corner the Market").performClick()
        ben.assertIsNotSelected()
        compose.onNodeWithContentDescription("1. Anna 0").assertExists()
        compose.onNodeWithText("Redo: Ben scored Corner the Market").performClick()
        ben.assertIsSelected()
    }

    @Test
    fun `a secret made public is scored among the publics and cannot be removed there`() {
        val play = game(seats = 3) {
            openCard("classified")
            resolve(Choice.Named("Form a Spy Network"))
        }
        val app = Device().start(play, Screen.Score)
        compose.setContent { Shell(app) }
        val ben = compose.onNodeWithContentDescription("Ben: Form a Spy Network")
        ben.performScrollTo().assertIsNotSelected().performClick().assertIsSelected()
        compose.onNodeWithContentDescription("1. Ben 1").assertExists()
        compose.onNodeWithText("Edit").assertDoesNotExist()
        compose.onNodeWithContentDescription("Remove Form a Spy Network").assertDoesNotExist()
        compose.onNodeWithText("Public while its law is in play").assertExists()
    }

    @Test
    fun `a kept sheet shows progress, and other cards ask the table`() {
        val play = game(seats = 3) {
            reveal(ObjectiveId("diversify"))
            reveal(ObjectiveId("monument"))
            act { gainTech(ANNA, TechId("gd")) }
            act { gainTech(ANNA, TechId("sr")) }
        }
        val app = Device().start(play, Screen.Score)
        compose.setContent { Shell(app) }
        // Seats without a faction: the two blue ones are all Anna has.
        compose.onNodeWithContentDescription("Anna: Diversify Research").assertTextContains("2/4", substring = true)
        compose.onNodeWithContentDescription("Ben: Diversify Research").assertTextContains("Ben", substring = true)
        compose.onNodeWithContentDescription("Anna: Erect a Monument").assertTextContains("Anna", substring = true)
        compose.onNodeWithText("Confirm at the table").assertExists()
    }

    @Test
    fun `an eliminated seat keeps its points and can be given none`() {
        val play = game(seats = 3) {
            reveal(ObjectiveId("corner"))
            reveal(ObjectiveId("monument"))
            score(BEN, ObjectiveId("corner"))
            act { addPoints(BEN, VpSourceId("sftt")) }
            act { addPoints(ANNA, VpSourceId("sftt")) }
            act { setEliminated(BEN, true) }
        }
        val app = Device().start(play, Screen.Score)
        compose.setContent { Shell(app) }
        compose.onNodeWithContentDescription("Ben 2", substring = true).assertTextContains("Eliminated")
        // Ben's standing and row under "Adjust by hand".
        compose.onAllNodesWithText("Eliminated").assertCountEquals(2)
        compose.onNodeWithContentDescription("Ben has 2").assertExists()
        compose.onNodeWithContentDescription("Ben plus 1").assertDoesNotExist()
        compose.onNodeWithContentDescription("Ben minus 1").assertDoesNotExist()
        compose.onNodeWithContentDescription("Anna plus 1").assertExists()
        compose.onNodeWithContentDescription("Ben: Erect a Monument")
            .assertTextContains("eliminated", substring = true).assertIsNotEnabled()
        compose.onNodeWithContentDescription("Ben: secret objective").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Ben: Corner the Market")
            .performScrollTo().assertIsEnabled().performClick().assertIsNotEnabled()
    }

    @Test
    fun `the ledger of an eliminated seat only takes away`() {
        val play = game(seats = 3) {
            act { addPoints(BEN, VpSourceId("sftt")) }
            act { addPoints(ANNA, VpSourceId("sftt")) }
            act { setEliminated(BEN, true) }
        }
        val app = Device().start(play, Screen.Score)
        compose.setContent { Shell(app) }
        compose.onNodeWithContentDescription("Ben 1", substring = true).performClick()
        compose.onNodeWithText("Eliminated").assertExists()
        compose.onNodeWithText("Score a secret").assertDoesNotExist()
        compose.onNodeWithContentDescription("Ben: secrets held or scored plus 1").assertDoesNotExist()
        compose.onNodeWithText("Add points").assertDoesNotExist()
        compose.onNodeWithContentDescription("Move Support for the Throne to Anna").assertExists()
        compose.onNodeWithContentDescription("Lose point: Support for the Throne").performScrollTo().performClick()
        compose.onNodeWithText("0 VP").assertExists()

        tap("Back")
        compose.onNodeWithContentDescription("1. Anna 1").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Move Support for the Throne to Cleo").assertExists()
        compose.onNodeWithContentDescription("Move Support for the Throne to Ben").assertDoesNotExist()
    }

    /** The chips of the public card, in the order they are read. */
    private fun chipsInOrder(names: List<String>) = names.sortedWith(
        compareBy(
            { compose.onNodeWithContentDescription("$it: Corner the Market").fetchSemanticsNode().positionInRoot.y },
            { compose.onNodeWithContentDescription("$it: Corner the Market").fetchSemanticsNode().positionInRoot.x },
        ),
    )

    @Test
    fun `the seats stand in the order the board is given`() {
        val play = game(seats = 3) { reveal(ObjectiveId("corner")) }
        compose.setContent {
            OrreryTheme { Window { ObjectiveBoard(play.state, {}, play.state.setup.seats.reversed()) } }
        }
        val names = listOf("Anna", "Ben", "Cleo")
        assertEquals(names.reversed(), chipsInOrder(names))
    }

    @Test
    fun `on Score the seats stand as they sit`() {
        val play = game(seats = 3, speaker = BEN) { reveal(ObjectiveId("corner")) }
        val app = Device().start(play, Screen.Score)
        compose.setContent { Shell(app) }
        val names = listOf("Anna", "Ben", "Cleo")
        assertEquals(names, chipsInOrder(names))
    }

    @Test
    fun `scoring only leaves the cards face up as they are`() {
        val play = game(seats = 3) { reveal(ObjectiveId("corner")) }
        compose.setContent {
            OrreryTheme { Window { ObjectiveBoard(play.state, {}, play.state.setup.seats, scoringOnly = true) } }
        }
        compose.onNodeWithText("Public objectives").assertExists()
        compose.onNodeWithText("Secret objectives").assertExists()
        compose.onNodeWithText("Edit").assertDoesNotExist()
        compose.onNodeWithText("Reveal an objective").assertDoesNotExist()
    }
}
