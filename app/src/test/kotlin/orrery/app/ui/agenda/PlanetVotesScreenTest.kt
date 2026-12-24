package orrery.app.ui.agenda

import androidx.compose.ui.test.assertIsDisplayed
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
import orrery.app.Device
import orrery.app.PHONE
import orrery.app.Shell
import orrery.app.pinned
import orrery.app.sees
import orrery.app.tapButton
import orrery.catalog.FactionId
import orrery.catalog.PlanetId
import orrery.game.setup.createGame
import orrery.game.setup.defaultSeats
import orrery.game.sheet.gainPlanet
import orrery.game.sheet.setPlanetExhausted
import orrery.testkit.BASE_GAME
import orrery.testkit.BEN
import orrery.testkit.Script
import orrery.testkit.agendaPhase
import orrery.testkit.game
import orrery.testkit.openAgenda

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class PlanetVotesScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private fun entered(votes: Int) =
        compose.onNodeWithContentDescription("Entered $votes").performScrollTo().assertIsDisplayed()

    private fun seesNoPlanetNumber() =
        compose.onNodeWithText("From tracked planets", substring = true).assertDoesNotExist()

    /** Ben, who votes first, has ready planets worth 3 influence. */
    private fun startTracked() {
        val app = Device().start(
            game(seats = 3) {
                act { gainPlanet(BEN, PlanetId("bereg")) }
                act { setPlanetExhausted(BEN, PlanetId("bereg"), false) }
                act { gainPlanet(BEN, PlanetId("wellon")) }
                act { setPlanetExhausted(BEN, PlanetId("wellon"), false) }
                agendaPhase()
                openAgenda("Test motion")
            },
        )
        compose.setContent { Shell(app) }
    }

    @Test
    fun `tracked planets fill in the votes, and the next seat without any starts at nothing`() {
        startTracked()
        compose.sees("From tracked planets: 3")
        entered(3)
        compose.tapButton("For")
        compose.pinned("Cast").performClick()
        compose.sees("For 3")

        compose.sees("Cleo votes")
        entered(0)
        seesNoPlanetNumber()
    }

    @Test
    fun `the first digit typed replaces the number from the planets`() {
        startTracked()
        compose.tapButton("5")
        entered(5)
        compose.tapButton("0")
        entered(50)
        compose.sees("From tracked planets: 3")
        compose.tapButton("Clear")
        entered(0)
    }

    @Test
    fun `without tracked planets the number is typed as before`() {
        val app = Device().start(
            game(seats = 3) {
                agendaPhase()
                openAgenda("Test motion")
            },
        )
        compose.setContent { Shell(app) }
        entered(0)
        seesNoPlanetNumber()
        compose.tapButton("For")
        compose.tapButton("4")
        compose.pinned("Cast").performClick()
        compose.sees("For 4")
    }

    @Test
    fun `Argent's votes per player are named beside what the planets give`() {
        val seats = defaultSeats(3).map { it.copy(faction = FactionId("argent").takeIf { _ -> it.id == BEN }) }
        val play = Script(createGame(seats, BASE_GAME))
        play.act { gainPlanet(BEN, PlanetId("bereg")) }
        play.act { setPlanetExhausted(BEN, PlanetId("bereg"), false) }
        play.agendaPhase()
        play.openAgenda("Test motion")
        val app = Device().start(play)
        compose.setContent { Shell(app) }
        compose.sees("From tracked planets: 4, and 3 for Zeal")
        entered(7)
    }
}
