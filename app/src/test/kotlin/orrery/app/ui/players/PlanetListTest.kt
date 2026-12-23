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
import orrery.testkit.BASE_GAME
import orrery.testkit.Script

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class PlanetListTest {
    @get:Rule
    val compose = createComposeRule()

    private val device = Device()

    private val play = Script(
        createGame(
            defaultSeats(3).mapIndexed { index, seat ->
                seat.copy(
                    name = listOf("Anna", "Ben", "Cleo")[index],
                    faction = FactionId(listOf("sol", "hacan", "jolnar")[index]),
                )
            },
            BASE_GAME,
        ),
    )

    private var app by mutableStateOf(device.start(play, Screen.Players))

    private fun tap(text: String) = compose.onNodeWithText(text).performScrollTo().performClick()

    private fun press(description: String) =
        compose.onNodeWithContentDescription(description).performScrollTo().performClick()

    private fun see(description: String) = compose.onNodeWithContentDescription(description).assertExists()

    @Test
    fun `a planet is exhausted with one tap and found so after a restart`() {
        compose.setContent { Shell(app) }
        tap("Anna")
        press("Exhaust Jord for Anna")
        see("Anna has 0 of 4 resources and 0 of 2 influence ready")

        app = device.start() // the sheet is still the open one
        press("Ready Jord for Anna")
        see("Anna has 4 of 4 resources and 2 of 2 influence ready")
    }

    @Test
    fun `a planet is taken from its holder and removed`() {
        compose.setContent { Shell(app) }
        tap("Ben")
        press("Add planet to Ben")
        compose.onNodeWithText("Planet name").performScrollTo().performTextInput("jord")
        press("Add Jord to Ben · held by Anna")
        compose.onNodeWithContentDescription("Close").performClick()
        see("Ready Jord for Ben") // gained planets arrive exhausted

        press("More: Jord")
        compose.onNodeWithText("Remove").performClick()
        compose.onNodeWithContentDescription("Ready Jord for Ben").assertDoesNotExist()
    }
}
