package orrery.app.ui.players

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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
import orrery.app.Device
import orrery.app.PHONE
import orrery.app.Screen
import orrery.app.Shell
import orrery.catalog.FactionId
import orrery.game.setup.createGame
import orrery.game.setup.defaultSeats
import orrery.testkit.ANNA
import orrery.testkit.BASE_GAME
import orrery.testkit.Script

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class SheetExtrasTest {
    @get:Rule
    val compose = createComposeRule()

    private val device = Device()
    private var app by mutableStateOf(device.start(hacanGame(), Screen.Players))

    private fun hacanGame(): Script {
        val seats = defaultSeats(3).map {
            if (it.id == ANNA) it.copy(name = "Anna", faction = FactionId("hacan")) else it
        }
        return Script(createGame(seats, BASE_GAME.copy(pok = true), ANNA))
    }

    private fun tap(text: String) = compose.onNodeWithText(text).performScrollTo().performClick()

    private fun press(description: String) =
        compose.onNodeWithContentDescription(description).performScrollTo().performClick()

    private fun see(description: String) = compose.onNodeWithContentDescription(description).assertExists()

    private fun open() {
        compose.setContent { Shell(app) }
        tap("Anna")
    }

    @Test
    fun `commodities over the faction's limit are advised, not blocked`() {
        open()
        repeat(7) { press("Commodities plus 1") }

        compose.onNodeWithText("This faction holds at most 6 commodities.").assertExists()
    }

    @Test
    fun `a leader takes its next step with one tap`() {
        open()
        press("Exhaust Carth of Golden Sands")
        see("Ready Carth of Golden Sands")

        press("Unlock Harrugh Gefhara")
        press("Purge Harrugh Gefhara")
        see("Bring back Harrugh Gefhara")
    }

    @Test
    fun `a relic is added and removed`() {
        open()
        tap("Add relic")
        tap("Shard of the Throne")
        press("Anna has Shard of the Throne")

        compose.onNodeWithContentDescription("Anna has Shard of the Throne").assertDoesNotExist()
    }

    @Test
    fun `a note is one act, and the field follows undo`() {
        open()
        compose.onNodeWithText("Note").performScrollTo().performTextInput("owes Ben 2")
        tap("Save note")
        compose.onNodeWithText("owes Ben 2").assertExists()

        compose.onNodeWithText("Undo: Anna's note changed").performClick()
        compose.onNodeWithText("owes Ben 2").assertDoesNotExist()
    }
}
