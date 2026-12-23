package orrery.app.ui.score

import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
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
}
