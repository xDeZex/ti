package orrery.app.ui.agenda

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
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
import orrery.catalog.PlanetId
import orrery.game.sheet.gainPlanet
import orrery.game.sheet.setPlanetExhausted
import orrery.testkit.BEN
import orrery.testkit.agendaPhase
import orrery.testkit.game
import orrery.testkit.openAgenda

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class PlanetVotesScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private fun tap(text: String) =
        compose.onNode(hasText(text) and hasClickAction() and !hasSetTextAction()).performScrollTo().performClick()

    /** A button that stands below the scrolling pane. */
    private fun pinned(text: String) = compose.onNode(hasText(text) and hasClickAction())

    private fun sees(text: String) = compose.onNodeWithText(text).performScrollTo().assertIsDisplayed()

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
        sees("From tracked planets: 3")
        entered(3)
        tap("For")
        pinned("Cast").performClick()
        sees("For 3")

        sees("Cleo votes")
        entered(0)
        seesNoPlanetNumber()
    }

    @Test
    fun `the first digit typed replaces the number from the planets`() {
        startTracked()
        tap("5")
        entered(5)
        tap("0")
        entered(50)
        sees("From tracked planets: 3")
        tap("Clear")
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
        tap("For")
        tap("4")
        pinned("Cast").performClick()
        sees("For 4")
    }
}
