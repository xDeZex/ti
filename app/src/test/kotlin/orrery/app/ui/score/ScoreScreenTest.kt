package orrery.app.ui.score

import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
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
import orrery.app.Device
import orrery.app.PHONE
import orrery.app.Screen
import orrery.app.Shell
import orrery.catalog.ObjectiveId
import orrery.catalog.TechId
import orrery.game.sheet.gainTech
import orrery.testkit.ANNA
import orrery.testkit.game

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
        tap("Reveal objective")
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
        compose.onNodeWithContentDescription("Anna: Diversify Research").assertTextContains("Anna · 2/4")
        compose.onNodeWithContentDescription("Ben: Diversify Research").assertTextContains("Ben")
        compose.onNodeWithContentDescription("Anna: Erect a Monument").assertTextContains("Anna")
        compose.onNodeWithText("Confirm at the table").assertExists()
    }
}
