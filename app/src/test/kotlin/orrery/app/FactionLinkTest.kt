package orrery.app

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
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
import org.robolectric.annotation.GraphicsMode
import orrery.catalog.FactionId
import orrery.game.setup.createGame
import orrery.game.setup.defaultSeats
import orrery.testkit.BASE_GAME
import orrery.testkit.Script

private const val ROW = "About The Federation of Sol"

/** The entry itself, which the list and the sheet do not have. */
private const val ENTRY = "Starting units"

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = PHONE)
class FactionLinkTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val device = Device()
    private var app by mutableStateOf(device.start(withSol(), Screen.Players))

    /** Only the second seat has a faction. */
    private fun withSol(): Script {
        val seats = defaultSeats(3).map { it.copy(faction = FactionId("sol").takeIf { _ -> it.id.index == 1 }) }
        return Script(createGame(seats, BASE_GAME))
    }

    private fun show() = compose.setContent { key(app) { Shell(app) } }

    private fun systemBack() {
        compose.waitForIdle()
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }

    private fun restart() {
        compose.waitForIdle()
        app = device.start()
        compose.waitForIdle()
    }

    private fun sheetOf(name: String) = compose.onNode(hasText(name) and hasClickAction()).performClick()

    private fun follow() {
        compose.onNodeWithText(ROW).performScrollTo().performClick()
        compose.onNodeWithText(ENTRY).assertExists()
    }

    private fun assertOnTheSheet() {
        compose.onNodeWithText(ENTRY).assertDoesNotExist()
        compose.runOnIdle { assertEquals(Screen.Players, app.navigator.current) }
    }

    @Test
    fun `a sheet leads to the faction's entry, and back returns to the sheet as it was left`() {
        show()
        sheetOf("Player 2")
        follow()
        compose.onNodeWithContentDescription("Back").performClick()
        // Still scrolled to the row.
        compose.onNodeWithText(ROW).assertIsDisplayed()
        assertOnTheSheet()

        follow()
        systemBack()
        compose.onNodeWithText(ROW).assertIsDisplayed()
        assertOnTheSheet()
    }

    @Test
    fun `a restart comes back to the entry, and back from there to the sheet`() {
        show()
        sheetOf("Player 2")
        follow()
        restart()
        compose.onNodeWithText(ENTRY).assertExists()
        systemBack()
        compose.onNodeWithText(ROW).assertExists()
        assertOnTheSheet()
    }

    @Test
    fun `a seat without a faction has no such row`() {
        show()
        sheetOf("Player 1")
        compose.onNodeWithContentDescription("Back").assertExists()
        compose.onAllNodesWithText("About ", substring = true).assertCountEquals(0)
    }

    @Test
    @Config(qualifiers = TABLET)
    fun `on a tablet the entry stands beside the list, and back returns to the same seat`() {
        show()
        sheetOf("Player 2")
        follow()
        // The list has it in sight, marked.
        compose.onNode(hasText("The Federation of Sol") and hasClickAction()).assertIsDisplayed().assertIsSelected()
        restart()
        compose.onNodeWithText(ENTRY).assertExists()
        systemBack()
        assertOnTheSheet()
        compose.onNodeWithText(ROW).assertExists()
    }
}
