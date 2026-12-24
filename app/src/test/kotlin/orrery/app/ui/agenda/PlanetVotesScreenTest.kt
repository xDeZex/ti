package orrery.app.ui.agenda

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.StateRestorationTester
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
import orrery.app.AppState
import orrery.app.Device
import orrery.app.PHONE
import orrery.app.Screen
import orrery.app.Shell
import orrery.app.pinned
import orrery.app.sees
import orrery.app.tapButton
import orrery.catalog.AgendaOutcome
import orrery.catalog.FactionId
import orrery.catalog.PlanetId
import orrery.game.event.GameEvent
import orrery.game.log.GameState
import orrery.game.log.setEliminated
import orrery.game.setup.createGame
import orrery.game.setup.defaultSeats
import orrery.game.sheet.gainPlanet
import orrery.game.sheet.setPlanetExhausted
import orrery.testkit.BASE_GAME
import orrery.testkit.BEN
import orrery.testkit.DAN
import orrery.testkit.Script
import orrery.testkit.agendaPhase
import orrery.testkit.game
import orrery.testkit.openAgenda

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class PlanetVotesScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private lateinit var app: AppState

    private fun entered(votes: Int) =
        compose.onNodeWithContentDescription("Entered $votes").performScrollTo().assertIsDisplayed()

    private fun seesNoPlanetNumber() =
        compose.onNodeWithText("From tracked planets", substring = true).assertDoesNotExist()

    /** Ben, who votes first, has ready planets worth 3 influence. */
    private fun startTracked(shown: (@Composable () -> Unit) -> Unit = compose::setContent) {
        app = Device().start(
            game(seats = 3) {
                act { gainPlanet(BEN, PlanetId("bereg")) }
                act { setPlanetExhausted(BEN, PlanetId("bereg"), false) }
                act { gainPlanet(BEN, PlanetId("wellon")) }
                act { setPlanetExhausted(BEN, PlanetId("wellon"), false) }
                agendaPhase()
                openAgenda("Test motion")
            },
        )
        shown { Shell(app) }
    }

    private fun act(command: GameState.() -> List<GameEvent>) {
        compose.runOnIdle { app.session.perform(command) }
        compose.waitForIdle()
    }

    /** Takes Wellon's 2 of Ben's 3 influence away, or gives it back. */
    private fun exhaustWellon(exhausted: Boolean = true) =
        act { setPlanetExhausted(BEN, PlanetId("wellon"), exhausted) }

    private fun inSheet(text: String) =
        compose.onNode(hasText(text) and hasClickAction() and hasAnyAncestor(isDialog())).performScrollTo()

    @Test
    fun `an outcome and typed votes stay while the planets change`() {
        startTracked()
        compose.tapButton("For")
        compose.tapButton("5")

        exhaustWellon()

        compose.sees("From tracked planets: 1")
        entered(5)
        compose.pinned("Cast").performClick()
        compose.sees("For 5")
    }

    @Test
    fun `a number nobody typed follows the planets under the chosen outcome`() {
        startTracked()
        compose.tapButton("For")

        exhaustWellon()
        entered(1)
        exhaustWellon(false)
        entered(3)
        exhaustWellon()

        compose.sees("From tracked planets: 1")
        compose.pinned("Cast").performClick()
        compose.sees("For 1")
    }

    @Test
    fun `a half-entered vote survives the planets changing while the screen is away, and process death`() {
        val restoration = StateRestorationTester(compose)
        startTracked(restoration::setContent)
        compose.tapButton("Against")
        compose.tapButton("5")

        compose.runOnIdle { app.navigator.open(Screen.Reference) }
        compose.waitForIdle()
        exhaustWellon()
        compose.runOnIdle { app.navigator.back() }
        compose.waitForIdle()
        entered(5)

        exhaustWellon(false)
        restoration.emulateSavedInstanceStateRestore()

        compose.sees("From tracked planets: 3")
        entered(5)
        compose.pinned("Cast").performClick()
        compose.sees("Against 5")
    }

    @Test
    fun `a cast vote being changed in its sheet stays while the planets change`() {
        startTracked()
        compose.tapButton("For")
        compose.pinned("Cast").performClick()
        compose.onNodeWithContentDescription("More: Ben").performScrollTo().performClick()
        compose.onNodeWithText("Change vote").performClick()
        inSheet("Against").performClick()
        inSheet("Clear").performClick()
        inSheet("5").performClick()

        exhaustWellon()
        // The sheet's act stands below what scrolls.
        compose.onNode(hasText("Cast") and hasClickAction() and hasAnyAncestor(isDialog())).performClick()

        compose.sees("Against 5")
    }

    @Test
    fun `an elected player who is eliminated is no longer chosen`() {
        val app = Device().start(
            game(seats = 4) {
                agendaPhase()
                openAgenda("Test election", outcome = AgendaOutcome.ElectPlayer)
            },
        )
        compose.setContent { Shell(app) }
        compose.tapButton("Dan")
        compose.tapButton("4")

        compose.runOnIdle { app.session.perform { setEliminated(DAN, true) } }

        compose.onNodeWithText("Choose an outcome").assertIsDisplayed()
        compose.pinned("Cast").assertIsNotEnabled()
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
