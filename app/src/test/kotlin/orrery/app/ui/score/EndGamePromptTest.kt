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
import orrery.testkit.BEN
import orrery.testkit.game

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class EndGamePromptTest {
    @get:Rule
    val compose = createComposeRule()

    private val question = "Ben has 10. End the game?"

    private fun tap(text: String) = compose.onNodeWithText(text).performClick()

    private fun show(screen: Screen.InGame) {
        val app = Device().start(game(seats = 3) { points(BEN, 10) }, screen)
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
}
