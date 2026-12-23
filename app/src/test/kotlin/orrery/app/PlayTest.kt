package orrery.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import orrery.testkit.BASE_GAME
import orrery.testkit.game

/** The whole road: taps, the log, the file, and a new process. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class PlayTest {
    @get:Rule
    val compose = createComposeRule()

    private val device = Device()
    private var app by mutableStateOf(device.start())

    private fun tap(text: String) = compose.onNodeWithText(text).performClick()

    @Test
    fun `a game is played, undone and found again after a restart`() {
        compose.setContent { Shell(app) }
        tap("New game")
        tap("3 players")
        tap("Start")
        compose.onNodeWithText("Player 1").assertIsDisplayed()
        tap("End turn")
        compose.onNodeWithText("Player 2").assertIsDisplayed()

        tap("Score")
        compose.onNodeWithContentDescription("Player 2 plus 1").performClick()
        compose.onNodeWithContentDescription("Player 2 has 1").assertIsDisplayed()
        tap("Undo: Player 2 +1 VP")
        compose.onNodeWithContentDescription("Player 2 has 0").assertIsDisplayed()
        tap("Redo: Player 2 +1 VP")

        app = device.start()
        compose.onNodeWithContentDescription("Player 2 has 1").assertIsDisplayed()
        tap("Now")
        compose.onNodeWithText("Player 2").assertIsDisplayed()
        tap("Undo: Player 2 +1 VP")
        tap("Undo: Player 1 ended turn")
        compose.onNodeWithText("Player 1").assertIsDisplayed()
    }

    @Test
    fun `every tool opens and leads back`() {
        app = device.start(game(seats = 3))
        compose.setContent { Shell(app) }
        for (tool in listOf("Table view", "Combat odds", "Reference", "Laws", "Timeline", "Seats")) {
            tap("Tools")
            tap(tool)
            compose.onNodeWithText("All games").assertDoesNotExist()
            compose.runOnIdle { app.navigator.back() }
            compose.onNodeWithText("All games").assertIsDisplayed()
        }
    }

    @Test
    fun `the expedition is a tool only with Thunder's Edge`() {
        app = device.start(game(seats = 3), Screen.Tools)
        compose.setContent { Shell(app) }
        compose.onNodeWithText("Expedition").assertDoesNotExist()

        app = device.start(game(seats = 3, ruleset = BASE_GAME.copy(thundersEdge = true)), Screen.Tools)
        tap("Expedition")
        compose.onNodeWithText("All games").assertDoesNotExist()
    }
}
