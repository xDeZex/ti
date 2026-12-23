package orrery.app.ui.score

import androidx.activity.ComponentDialog
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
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
import org.robolectric.shadows.ShadowDialog
import orrery.app.Device
import orrery.app.PHONE
import orrery.app.Screen
import orrery.app.Shell
import orrery.app.assertGrouped
import orrery.app.tap
import orrery.app.ui.design.OrreryTheme
import orrery.app.ui.design.ScrollingPane
import orrery.app.ui.design.Window
import orrery.catalog.ObjectiveId
import orrery.game.event.GameEvent
import orrery.game.score.toggleScore
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.Script
import orrery.testkit.game

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class SecretSheetTest {
    @get:Rule
    val compose = createComposeRule()

    private val secret = ObjectiveId("ans")
    private val name = "Adapt New Strategies"

    private fun chip() = compose.onNodeWithContentDescription("Anna: secret objective")

    private fun open() = chip().performScrollTo().performClick()

    private fun show(play: Script) {
        val app = Device().start(play, Screen.Score)
        compose.setContent { Shell(app) }
    }

    @Test
    fun `a pick scores the secret and closes the sheet`() {
        show(game(seats = 3))
        chip().assertIsNotSelected()
        open()
        compose.tap(name)
        compose.onNode(isDialog()).assertDoesNotExist()
        chip().assertIsSelected()
    }

    @Test
    fun `a scored secret is taken back from its menu`() {
        show(game(seats = 3) { score(ANNA, secret) })
        chip().assertIsSelected()
        open()
        compose.onNodeWithText("Scored: $name").assertExists()
        compose.onNodeWithContentDescription("More: $name").performClick()
        compose.onNodeWithText("Take back").performClick()
        compose.onNodeWithText("Scored: $name").assertDoesNotExist()
        compose.onNodeWithContentDescription("Close").performClick()
        chip().assertIsNotSelected()
    }

    @Test
    fun `a secret another seat has scored is not offered`() {
        show(game(seats = 3) { score(BEN, secret) })
        open()
        compose.onNodeWithText("Search secrets").assertExists()
        compose.onNodeWithText(name).assertDoesNotExist()
    }

    @Test
    fun `back closes the sheet and stays on the screen`() {
        show(game(seats = 3))
        open()
        compose.waitForIdle()
        compose.runOnUiThread {
            (ShadowDialog.getLatestDialog() as ComponentDialog).onBackPressedDispatcher.onBackPressed()
        }
        compose.onNode(isDialog()).assertDoesNotExist()
        compose.onNodeWithText("Secret objectives").assertExists()
    }

    @Test
    fun `a secret of an earlier round has no tick`() {
        val play = game(seats = 3) {
            score(ANNA, secret)
            everyonePasses()
            finishStatus()
        }
        show(play)
        chip().assertIsNotSelected()
        open()
        compose.onNodeWithText("Scored: $name").assertExists()
    }

    @Test
    fun `scoring from the status step sends what Score sends`() {
        val play = game(seats = 3) { reveal(ObjectiveId("corner")) }
        val acts = mutableListOf<List<GameEvent>>()
        compose.setContent {
            OrreryTheme {
                Window {
                    ScrollingPane {
                        ObjectiveBoard(
                            play.state,
                            { acts += play.state.it() },
                            play.state.setup.seats,
                            scoringOnly = true,
                        )
                    }
                }
            }
        }
        compose.onNodeWithContentDescription("Anna: Corner the Market").performScrollTo().performClick()
        compose.assertGrouped()
        open()
        compose.assertGrouped()
        compose.tap(name)
        val expected = listOf(play.state.toggleScore(ANNA, ObjectiveId("corner")), play.state.toggleScore(ANNA, secret))
        assertEquals(expected, acts)
    }
}
