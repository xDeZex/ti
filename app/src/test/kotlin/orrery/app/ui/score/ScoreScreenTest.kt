package orrery.app.ui.score

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import orrery.app.Device
import orrery.app.PHONE
import orrery.app.Screen
import orrery.app.Shell
import orrery.app.TABLET
import orrery.app.tap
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

    @Test
    fun `an objective is revealed, scored, undone and redone`() {
        val app = Device().start(game(seats = 3), Screen.Score)
        compose.setContent { Shell(app) }
        compose.tap("Reveal an objective")
        compose.tap("Corner the Market · stage 1")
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
    fun `taking back an objective of an earlier round names that round first`() {
        val play = game(seats = 3) {
            reveal(ObjectiveId("corner"))
            score(BEN, ObjectiveId("corner"))
            everyonePasses()
            nextRound()
        }
        val app = Device().start(play, Screen.Score)
        compose.setContent { Shell(app) }
        val ben = compose.onNodeWithContentDescription("Ben: Corner the Market")
        ben.performScrollTo().performClick()
        compose.onNodeWithText("Ben scored Corner the Market in round 1.", substring = true).assertIsDisplayed()
        ben.assertIsSelected()
        compose.onNodeWithText("Anyway").performClick()
        ben.assertIsNotSelected()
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
        // Ben's standing.
        compose.onAllNodesWithText("Eliminated").assertCountEquals(1)
        compose.onNodeWithContentDescription("Ben has 2").assertExists()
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
        compose.onNodeWithContentDescription("Held or scored plus 1").assertDoesNotExist()
        compose.onNodeWithText("Add points").assertDoesNotExist()
        compose.onNodeWithText("Adjust by hand").assertDoesNotExist()
        compose.onNodeWithContentDescription("Ben plus 1").assertDoesNotExist()
        compose.onNodeWithContentDescription("Ben minus 1").assertDoesNotExist()
        compose.onNodeWithContentDescription("More: Support for the Throne").performScrollTo().performClick()
        compose.onNodeWithText("Move to Anna").assertExists()
        compose.onNodeWithText("Lose point").performClick()
        compose.onNodeWithText("0 points").assertExists()

        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithContentDescription("1. Anna 1").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Anna plus 1").assertExists()
        compose.onNodeWithContentDescription("More: Support for the Throne").performScrollTo().performClick()
        compose.onNodeWithText("Move to Cleo").assertExists()
        compose.onNodeWithText("Move to Ben").assertDoesNotExist()
    }

    private fun left(text: String) = compose.onNodeWithText(text).fetchSemanticsNode().boundsInRoot.left

    @Test
    @Config(qualifiers = TABLET)
    fun `on a tablet the standings and the objectives stand side by side`() {
        val app = Device().start(game(seats = 3), Screen.Score)
        compose.setContent { Shell(app) }
        compose.onNodeWithText("Standings").assertIsDisplayed()
        compose.onNodeWithText("Public objectives").assertIsDisplayed()
        val row = compose.onNodeWithContentDescription("1. Anna 0").assertIsDisplayed()
        assertTrue(row.fetchSemanticsNode().boundsInRoot.right <= left("Public objectives"))
    }

    @Test
    @Config(qualifiers = TABLET)
    fun `on a tablet a ledger opens under its seat and the objectives stay`() {
        val app = Device().start(game(seats = 3) { act { addPoints(BEN, VpSourceId("sftt")) } }, Screen.Score)
        compose.setContent { Shell(app) }
        val row = compose.onNodeWithContentDescription("1. Ben 1")
        row.performClick().assertIsSelected()
        compose.onNodeWithText("Points from").assertIsDisplayed()
        compose.onNodeWithText("Public objectives").assertIsDisplayed()
        compose.onNodeWithContentDescription("Back").assertDoesNotExist()
        compose.onNodeWithContentDescription("2. Anna 0").assertExists()
        compose.onNodeWithContentDescription("3. Cleo 0").assertExists()

        row.performScrollTo().performClick()
        compose.onNodeWithText("Points from").assertDoesNotExist()
    }

    @Test
    fun `a standing is said once, by its row`() {
        compose.setContent { Shell(Device().start(game(seats = 3), Screen.Score)) }
        val hidden = SemanticsMatcher.keyIsDefined(SemanticsProperties.HideFromAccessibility)

        compose.onNode(hasText("Ben") and hidden, useUnmergedTree = true).assertExists()
        compose.onNode(hasContentDescription("Ben has 0") and hidden, useUnmergedTree = true).assertExists()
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
        val play = game(seats = 3) {
            reveal(ObjectiveId("corner"))
            reveal(ObjectiveId("develop"))
        }
        compose.setContent {
            OrreryTheme { Window { ObjectiveBoard(play.state, {}, play.state.setup.seats, scoringOnly = true) } }
        }
        compose.onNodeWithText("Public objectives").assertExists()
        compose.onNodeWithText("Secret objectives").assertExists()
        compose.onNodeWithText("Edit").assertDoesNotExist()
        compose.onNodeWithText("Reveal an objective").assertDoesNotExist()
    }
}
