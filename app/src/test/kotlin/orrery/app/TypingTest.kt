package orrery.app

import android.view.View
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import orrery.testkit.game

/** Typing in a game on a phone: what the keyboard leaves belongs to the field and what it finds. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TypingTest {
    @get:Rule
    val compose = createComposeRule()

    private lateinit var view: View

    private fun open(screen: Screen.InGame) {
        val app = Device().start(game(seats = 6) { endTurn() }, screen)
        compose.setContent {
            view = LocalView.current
            Shell(app)
        }
    }

    private fun tap(text: String) = compose.onNodeWithText(text).performScrollTo().performClick()

    /** [into] is the view the keyboard comes up in: a sheet is a window of its own, with its own. */
    private fun type(field: String, text: String, into: () -> View = { view }) {
        compose.onNodeWithText(field).performScrollTo().performClick()
        compose.runOnIdle { into().typeOnPhone() }
        compose.onNodeWithText(field).performTextInput(text)
    }

    private fun sheetView() = (compose.onNode(isDialog()).fetchSemanticsNode().root as ViewRootForTest).view

    @Test
    fun `undo and the destinations make room for the keyboard and come back after it`() {
        open(Screen.Players)
        tap("Anna")
        type("Anything to remember", "Meca")
        compose.onNodeWithText("Redo").assertDoesNotExist()
        compose.onNodeWithText("Tools").assertDoesNotExist()
        compose.onNodeWithContentDescription("Round 1, Action phase").assertIsDisplayed()
        compose.runOnIdle { view.cover() }
        compose.onNodeWithText("Redo").assertIsDisplayed()
        compose.onNodeWithText("Tools").assertIsDisplayed()
    }

    @Test
    fun `the matches of a planet are in sight below the field`() {
        open(Screen.Players)
        tap("Anna")
        compose.onNodeWithContentDescription("Add planet to Anna").performScrollTo().performClick()
        type("Planet name", "Mecatol", into = ::sheetView)
        compose.onNodeWithText("Mecatol").assertIsDisplayed()
        compose.onNodeWithContentDescription("Add Mecatol Rex to Anna").assertIsDisplayed()
        compose.shoot("typing-planet-phone", compose.onNode(isDialog()))
    }

    @Test
    fun `the matches of an objective are in sight below the field`() {
        open(Screen.Score)
        tap("Reveal an objective")
        type("Search objectives", "Corn", into = ::sheetView)
        compose.onNodeWithText("Corn").assertIsDisplayed()
        compose.onNodeWithText("Corner the Market · stage 1").assertIsDisplayed()
        compose.shoot("typing-objective-phone", compose.onNode(isDialog()))
    }
}
