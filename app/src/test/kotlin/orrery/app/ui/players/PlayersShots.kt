package orrery.app.ui.players

import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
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
import org.robolectric.annotation.GraphicsMode
import orrery.app.Device
import orrery.app.PHONE
import orrery.app.Screen
import orrery.app.Shell
import orrery.app.TABLET
import orrery.app.shoot
import orrery.catalog.FactionId
import orrery.game.SeatId
import orrery.game.log.setEliminated
import orrery.game.setup.createGame
import orrery.game.setup.defaultSeats
import orrery.testkit.ANNA
import orrery.testkit.BASE_GAME
import orrery.testkit.BEN
import orrery.testkit.Script
import orrery.testkit.game
import orrery.testkit.tech

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PlayersShots {
    @get:Rule
    val compose = createComposeRule()

    @Test
    @Config(qualifiers = PHONE)
    fun phone() {
        show()
        compose.shoot("players-phone")
        compose.onNodeWithText("Player 2").performClick()
        compose.shoot("players-phone-sheet")
        compose.onNodeWithContentDescription("Add technology to Player 2").performScrollTo().performClick()
        compose.shoot("players-phone-research", compose.onNode(isDialog()))
        compose.onNodeWithContentDescription("Close").performClick()
        compose.onNodeWithContentDescription("Add planet to Player 2").performScrollTo()
        compose.shoot("players-phone-planets")
        compose.onNode(hasSetTextAction()).performScrollTo()
        compose.shoot("players-phone-end")
    }

    @Test
    @Config(qualifiers = TABLET)
    fun tablet() {
        show(listOf("Alexandra", "Ben", "Christopher", "Dana", "Elisabeth", "Frederick", "Gabriella", "Henry"))
        compose.onNode(hasText("Ben") and hasClickAction()).performClick()
        compose.shoot("players-tablet")
        compose.onNodeWithContentDescription("Add technology to Ben").performClick()
        compose.shoot("players-tablet-research", compose.onNode(isDialog()))
    }

    @Test
    @Config(qualifiers = TABLET)
    fun `the active seat shown on tablet`() {
        val app = Device().start(game(seats = 3), Screen.Players)
        compose.setContent { Shell(app) }
        compose.shoot("players-tablet-active")
    }

    private fun show(names: List<String> = defaultSeats(6).map { it.name }) {
        val factions = listOf("arborec", "hacan", "sol", "ghost", "xxcha", "yin", "saar", "winnu")
        val seats = defaultSeats(names.size).mapIndexed { index, seat ->
            seat.copy(name = names[index], faction = FactionId(factions[index]))
        }
        val play = Script(createGame(seats, BASE_GAME.copy(pok = true), ANNA)).apply {
            tech(SeatId(1), "gd")
            tech(SeatId(1), "cv2")
        }
        val app = Device().start(play, Screen.Players)
        compose.setContent { Shell(app) }
    }

    @Test
    @Config(qualifiers = PHONE)
    fun `an eliminated seat on phone`() {
        val app = Device().start(game(seats = 6) { act { setEliminated(BEN, true) } }, Screen.Players)
        compose.setContent { Shell(app) }
        compose.shoot("players-eliminated-phone")
    }
}
