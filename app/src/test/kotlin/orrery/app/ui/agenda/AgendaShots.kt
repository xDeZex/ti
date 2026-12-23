package orrery.app.ui.agenda

import android.view.View
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import orrery.app.Device
import orrery.app.PHONE
import orrery.app.Shell
import orrery.app.TABLET
import orrery.app.cover
import orrery.app.shoot
import orrery.catalog.AgendaOutcome
import orrery.catalog.AgendaType
import orrery.catalog.PlanetId
import orrery.game.agenda.Choice
import orrery.game.agenda.openAgenda
import orrery.game.agenda.playRider
import orrery.game.setup.createGame
import orrery.game.setup.defaultSeats
import orrery.game.sheet.gainPlanet
import orrery.game.sheet.setPlanetExhausted
import orrery.testkit.ANNA
import orrery.testkit.BASE_GAME
import orrery.testkit.BEN
import orrery.testkit.CLEO
import orrery.testkit.DAN
import orrery.testkit.Script
import orrery.testkit.abstain
import orrery.testkit.agendaPhase
import orrery.testkit.game
import orrery.testkit.openAgenda
import orrery.testkit.openCard
import orrery.testkit.vote

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AgendaShots {
    @get:Rule
    val compose = createComposeRule()

    @Test
    @Config(qualifiers = PHONE)
    fun phone() = shootVoting("agenda-phone") { performScrollTo() }

    @Test
    @Config(qualifiers = TABLET)
    fun tablet() = shootVoting("agenda-tablet")

    @Test
    @Config(qualifiers = PHONE)
    fun phoneResult() {
        show {
            vote(Choice.For, 14)
            vote(Choice.Against, 9)
            repeat(4) { abstain() }
        }
        compose.shoot("agenda-result-phone")
    }

    @Test
    @Config(qualifiers = PHONE)
    fun phoneElect() {
        val play = game(seats = 6) {
            agendaPhase()
            act { openAgenda("Minister of War", AgendaType.Law, AgendaOutcome.ElectPlayer) }
            vote(Choice.Player(ANNA), 14)
            vote(Choice.Player(BEN), 9)
        }
        val app = Device().start(play)
        compose.setContent { Shell(app) }
        compose.onNode(hasText("Ben") and isSelectable()).performScrollTo().performClick()
        compose.shoot("agenda-elect-phone")
    }

    @Test
    @Config(qualifiers = TABLET)
    fun tabletElect() = shootElection("agenda-elect-tablet", AgendaOutcome.ElectPlayer)

    @Test
    @Config(qualifiers = TABLET)
    fun tabletElectPlanet() = shootElection("agenda-planet-tablet", AgendaOutcome.ElectPlanet)

    /** The first of six to vote, with long names among them and the bars of a 10" tablet. */
    private fun shootElection(name: String, kind: AgendaOutcome) {
        val names = listOf("Alexandra", "Ben", "Christopher", "Dana", "Elisabeth", "Finn")
        val seats = defaultSeats(6).map { it.copy(name = names[it.id.index]) }
        val play = Script(createGame(seats, BASE_GAME, ANNA)).apply {
            agendaPhase()
            act { openAgenda("Minister of War", AgendaType.Law, kind) }
        }
        val app = Device().start(play)
        lateinit var view: View
        compose.setContent {
            view = LocalView.current
            Shell(app)
        }
        compose.runOnIdle { view.cover(top = 36, bottom = 48) }
        compose.shoot(name)
    }

    @Test
    @Config(qualifiers = PHONE)
    fun phoneOpen() {
        val app = Device().start(game(seats = 6) { agendaPhase() })
        compose.setContent { Shell(app) }
        compose.onNodeWithText("Card or name").performTextInput("Minister")
        compose.shoot("agenda-open-phone")
    }

    @Test
    @Config(qualifiers = PHONE)
    fun phoneRider() {
        show {}
        compose.onNodeWithText("Rider or prediction").performScrollTo().performClick()
        compose.onNode(hasText("Cleo") and isSelectable()).performScrollTo().performClick()
        compose.onNode(hasText("Against") and isSelectable()).performScrollTo().performClick()
        compose.shoot("agenda-rider-phone")
    }

    /** A ballot with the number filled in from the voter's planets. */
    @Test
    @Config(qualifiers = PHONE)
    fun phonePlanets() {
        val play = game(seats = 6) {
            agendaPhase()
            act { gainPlanet(BEN, PlanetId("bereg")) }
            act { setPlanetExhausted(BEN, PlanetId("bereg"), false) }
            act { gainPlanet(BEN, PlanetId("wellon")) }
            act { setPlanetExhausted(BEN, PlanetId("wellon"), false) }
            openAgenda("Minister of War")
        }
        val app = Device().start(play)
        compose.setContent { Shell(app) }
        compose.shoot("agenda-planets-phone")
    }

    /** The most that stands around a ballot: riders, the button for another and a seat that does not vote. */
    @Test
    @Config(qualifiers = PHONE)
    fun phoneCrowded() {
        val play = withNekro(6) {
            agendaPhase()
            openAgenda("Minister of War")
            act { playRider(CLEO, Choice.Against, true) }
            act { playRider(DAN, Choice.For) }
        }
        val app = Device().start(play)
        compose.setContent { Shell(app) }
        compose.shoot("agenda-crowded-phone")
    }

    /** The least room beside the number pad: the button for another rider, and a seat whose rider keeps it from voting. */
    @Test
    @Config(qualifiers = TABLET)
    fun tabletCrowded() {
        val play = game(seats = 6) {
            agendaPhase()
            openCard("minister_war")
            act { playRider(CLEO, Choice.Player(BEN), true) }
        }
        val app = Device().start(play)
        lateinit var view: View
        compose.setContent {
            view = LocalView.current
            Shell(app)
        }
        compose.runOnIdle { view.cover(top = 36, bottom = 48) }
        compose.shoot("agenda-crowded-tablet")
    }

    /** The most that stands before the last voter's Cast, which must be there without scrolling. */
    @Test
    @Config(qualifiers = PHONE)
    fun phoneLastVoter() {
        val play = game(seats = 8) {
            agendaPhase()
            openCard("minister_war")
            act { playRider(CLEO, Choice.Player(BEN)) }
            repeat(7) { vote(Choice.Player(listOf(ANNA, BEN, DAN)[it % 3]), 14) }
        }
        val app = Device().start(play)
        compose.setContent { Shell(app) }
        compose.onNodeWithText("Cast").assertIsDisplayed()
        compose.shoot("agenda-last-voter-phone")
    }

    /** [reach] is how a part of the ballot is brought in sight; on a tablet it stands in the dock already. */
    private fun shootVoting(name: String, reach: SemanticsNodeInteraction.() -> Unit = {}) {
        show {
            vote(Choice.For, 14)
            vote(Choice.Against, 9)
        }
        compose.onNode(hasText("For") and isSelectable()).apply(reach).performClick()
        compose.onNodeWithText("7").apply(reach).performClick()
        compose.shoot(name)
    }

    private fun show(votes: Script.() -> Unit) {
        val play = game(seats = 6) {
            agendaPhase()
            openAgenda("Minister of War")
            votes()
        }
        val app = Device().start(play)
        compose.setContent { Shell(app) }
    }
}
