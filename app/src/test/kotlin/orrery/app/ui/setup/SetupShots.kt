package orrery.app.ui.setup

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import orrery.app.Device
import orrery.app.PHONE
import orrery.app.Screen
import orrery.app.Shell
import orrery.app.TABLET
import orrery.app.shoot
import orrery.app.ui.design.OrreryTheme
import orrery.game.log.setEliminated
import orrery.game.round.startActionPhase
import orrery.game.setup.createGame
import orrery.game.setup.defaultSeats
import orrery.testkit.BASE_GAME
import orrery.testkit.BEN
import orrery.testkit.game

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SetupShots {
    @get:Rule
    val compose = createComposeRule()

    @Test
    @Config(qualifiers = PHONE)
    fun phone() = shoot("setup-phone")

    @Test
    @Config(qualifiers = TABLET)
    fun tablet() = shoot("setup-tablet")

    @Test
    @Config(qualifiers = PHONE)
    fun notSaved() {
        val catalog = Device().start().catalog
        compose.setContent {
            OrreryTheme {
                SetupScreen(catalog, emptyList(), onStart = { "The game was not saved: no space left." }, onBack = {})
            }
        }
        compose.onNodeWithText("Start").performClick()
        compose.shoot("setup-not-saved-phone")
    }

    @Test
    @Config(qualifiers = PHONE)
    fun factionPhone() = faction("phone")

    @Test
    @Config(qualifiers = TABLET)
    fun factionTablet() = faction("tablet")

    /** From the picker to the game screen, which names the faction under the active player. */
    private fun faction(device: String) {
        val app = Device().start()
        app.navigator.open(Screen.Setup)
        compose.setContent { Shell(app) }
        compose.onNodeWithContentDescription("Faction of player 1: none").performScrollTo().performClick()
        compose.shoot("setup-faction-picker-$device")
        compose.onNodeWithText("The Federation of Sol").performScrollTo().performClick()
        compose.onNodeWithText("Start").performScrollTo().performClick()
        app.session.perform { startActionPhase() }
        compose.onNodeWithText("The Federation of Sol").assertExists()
        compose.shoot("setup-faction-now-$device")
    }

    @Test
    @Config(qualifiers = PHONE)
    fun keleres() {
        val app = Device().start()
        app.navigator.open(Screen.Setup)
        compose.setContent { Shell(app) }
        compose.onNodeWithText("Prophecy of Kings").performClick()
        compose.onNodeWithContentDescription("Faction of player 1: none").performScrollTo().performClick()
        compose.onNodeWithText("Search").performTextReplacement("Keleres")
        compose.shoot("setup-keleres-phone")
    }

    @Test
    @Config(qualifiers = PHONE)
    fun offers() {
        val app = Device().start()
        app.navigator.open(Screen.Setup)
        compose.setContent { Shell(app) }
        compose.onNodeWithText("Pick from 3").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Faction of player 3: none").performScrollTo()
        compose.shoot("setup-offers-phone")
    }

    @Test
    @Config(qualifiers = PHONE)
    fun events() {
        val app = Device().start()
        app.navigator.open(Screen.Setup)
        compose.setContent { Shell(app) }
        compose.onNodeWithText("Thunder's Edge").performClick()
        compose.onNodeWithText("Galactic events: none").performScrollTo().performClick()
        compose.shoot("setup-events-phone")
    }

    @Test
    @Config(qualifiers = PHONE)
    fun advice() {
        val app = Device().start()
        app.navigator.open(Screen.Setup)
        compose.setContent { Shell(app) }
        compose.onNodeWithText("8 players").performClick()
        compose.shoot("setup-advice-phone")
    }

    @Test
    @Config(qualifiers = PHONE)
    fun sameGroup() {
        val device = Device()
        device.start().startGame(createGame(defaultSeats(6), BASE_GAME))
        val app = device.start()
        app.navigator.home()
        app.navigator.open(Screen.Setup)
        compose.setContent { Shell(app) }
        compose.onNodeWithText("Same group as last time").assertIsDisplayed()
        compose.onNodeWithText("Start").assertIsDisplayed()
        compose.shoot("setup-same-group-phone")
    }

    /** Seats in a running game, one of them eliminated. */
    @Test
    @Config(qualifiers = PHONE)
    fun seatsPhone() = seatsInGame("seats-eliminated-phone")

    @Test
    @Config(qualifiers = TABLET)
    fun seatsTablet() = seatsInGame("seats-eliminated-tablet")

    private fun seatsInGame(name: String) {
        val app = Device().start(game(seats = 4) { act { setEliminated(BEN, true) } }, Screen.Seats)
        compose.setContent { Shell(app) }
        compose.shoot(name)
    }

    private fun shoot(name: String) {
        val app = Device().start()
        app.navigator.open(Screen.Setup)
        compose.setContent { Shell(app) }
        compose.onNodeWithContentDescription("Colour of player 1: Red").performClick()
        compose.shoot(name)
    }
}
