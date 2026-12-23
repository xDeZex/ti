package orrery.app.ui.setup

import android.view.View
import androidx.compose.ui.platform.LocalView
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
import orrery.app.StillTheme
import orrery.app.TABLET
import orrery.app.openSeat
import orrery.app.seatRow
import orrery.app.shoot
import orrery.app.typeOnPhone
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
    fun phone() = shoot("phone")

    @Test
    @Config(qualifiers = TABLET)
    fun tablet() = shoot("tablet")

    @Test
    @Config(qualifiers = PHONE)
    fun notSaved() {
        val catalog = Device().start().catalog
        compose.setContent {
            StillTheme {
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
        compose.openSeat(1)
        compose.onNodeWithContentDescription("Faction of player 1: none").performScrollTo().performClick()
        compose.shoot("setup-faction-picker-$device")
        compose.onNodeWithText("The Federation of Sol").performScrollTo().performClick()
        compose.onNodeWithText("Start").performClick()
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
        compose.openSeat(1)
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
        compose.onNodeWithText("Draw lots").performScrollTo().performClick()
        compose.onNodeWithText("Pick from 3").performClick()
        compose.seatRow("Player 3").performScrollTo()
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
        compose.onNodeWithContentDescription("8 players").performClick()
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
        compose.onNodeWithText(defaultSeats(6).joinToString { it.name }).assertIsDisplayed()
        compose.onNodeWithText("Start").assertIsDisplayed()
        compose.shoot("setup-same-group-phone")
    }

    @Test
    @Config(qualifiers = PHONE)
    fun lastPlayerPhone() = lastPlayer("phone")

    @Test
    @Config(qualifiers = TABLET)
    fun lastPlayerTablet() = lastPlayer("tablet")

    /** Seven players without the box they need: advice above Start, the form at its end. */
    private fun lastPlayer(device: String) {
        val app = Device().start()
        app.navigator.open(Screen.Setup)
        compose.setContent { Shell(app) }
        compose.onNodeWithContentDescription("7 players").performClick()
        compose.onNodeWithText("Draw lots").performScrollTo().performClick()
        compose.onNodeWithText("Random factions").performClick()
        compose.seatRow("Player 7").performScrollTo()
        compose.shoot("setup-last-player-$device")
    }

    @Test
    @Config(qualifiers = PHONE)
    fun typing() {
        lateinit var view: View
        val app = Device().start()
        app.navigator.open(Screen.Setup)
        compose.setContent {
            view = LocalView.current
            Shell(app)
        }
        compose.openSeat(5)
        compose.onNodeWithContentDescription("Name of player 5").performScrollTo().performClick()
        compose.runOnIdle { view.typeOnPhone() }
        compose.onNodeWithContentDescription("Name of player 5").assertIsDisplayed()
        compose.shoot("setup-typing-phone")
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

    @Test
    @Config(qualifiers = PHONE)
    fun timer() {
        val app = Device().start()
        app.navigator.open(Screen.Setup)
        compose.setContent { Shell(app) }
        compose.onNodeWithText("Turn timer").performScrollTo().performClick()
        compose.onNodeWithText("More times").performScrollTo()
        compose.shoot("setup-timer-phone")
    }

    private fun shoot(device: String) {
        val app = Device().start()
        app.navigator.open(Screen.Setup)
        compose.setContent { Shell(app) }
        compose.shoot("setup-$device")
        compose.openSeat(1)
        compose.shoot("setup-open-seat-$device")
    }
}
