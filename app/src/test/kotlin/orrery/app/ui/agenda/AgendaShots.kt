package orrery.app.ui.agenda

import android.view.View
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onLast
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
import org.robolectric.annotation.GraphicsMode
import orrery.app.Device
import orrery.app.PHONE
import orrery.app.PHONE_SIDEWAYS
import orrery.app.PHONE_SIDEWAYS_INSET
import orrery.app.Screen
import orrery.app.Shell
import orrery.app.TABLET
import orrery.app.cover
import orrery.app.shoot
import orrery.catalog.AgendaOutcome
import orrery.catalog.AgendaType
import orrery.catalog.PlanetId
import orrery.game.SeatId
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
import orrery.testkit.resolve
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
    @Config(qualifiers = TABLET)
    fun tabletTie() {
        show {
            vote(Choice.For, 14)
            vote(Choice.Against, 14)
            repeat(4) { abstain() }
        }
        compose.shoot("agenda-tie-tablet")
    }

    @Test
    @Config(qualifiers = PHONE)
    fun phoneCounted() {
        val app = Device().start(
            game(seats = 6) {
                agendaPhase()
                openCard("arms_reduction")
            },
        )
        compose.setContent { Shell(app) }
        compose.onNodeWithText("Counted at the table").performScrollTo().performClick()
        compose.shoot("agenda-counted-phone", compose.onNode(isDialog()))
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

    private fun shootElection(name: String, kind: AgendaOutcome) {
        election(kind)
        compose.shoot(name)
    }

    /** Six to vote, with long names among them and the bars of a 10" tablet. */
    private fun election(kind: AgendaOutcome, covered: Boolean = true, votes: Script.() -> Unit = {}) {
        val names = listOf("Alexandra", "Ben", "Christopher", "Dana", "Elisabeth", "Finn")
        val seats = defaultSeats(6).map { it.copy(name = names[it.id.index]) }
        val play = Script(createGame(seats, BASE_GAME, ANNA)).apply {
            agendaPhase()
            act { openAgenda("Minister of War", AgendaType.Law, kind) }
            votes()
        }
        val app = Device().start(play)
        lateinit var view: View
        compose.setContent {
            view = LocalView.current
            Shell(app)
        }
        if (covered) compose.runOnIdle { view.cover(top = 36, bottom = 48) }
    }

    /** Everyone but the speaker has voted, each for somebody else: the longest tally. */
    @Test
    @Config(qualifiers = TABLET)
    fun tabletSplitVote() {
        election(AgendaOutcome.ElectPlayer) {
            listOf(CLEO, ANNA, DAN, BEN, SeatId(4)).forEach { vote(Choice.Player(it), 14) }
        }
        compose.shoot("agenda-split-tablet")
    }

    /** The ballot of the table view, which has no side pane. */
    @Test
    @Config(qualifiers = TABLET)
    fun tabletTable() {
        val play = game(seats = 6) {
            agendaPhase()
            openCard("minister_war")
            vote(Choice.Player(ANNA), 14)
            vote(Choice.Player(BEN), 9)
        }
        val app = Device().start(play, Screen.Table)
        compose.setContent { Shell(app) }
        compose.shoot("agenda-table-tablet")
    }

    @Test
    @Config(qualifiers = PHONE)
    fun phoneOpen() {
        val play = game(seats = 6) {
            agendaPhase()
            openAgenda("Minister of War")
            resolve(Choice.For)
        }
        val app = Device().start(play)
        compose.setContent { Shell(app) }
        compose.onNodeWithText("Card or name").performTextInput("Minister")
        compose.shoot("agenda-open-phone")
    }

    @Test
    @Config(qualifiers = PHONE)
    fun phoneDone() = shootDone("agenda-done-phone")

    @Test
    @Config(qualifiers = TABLET)
    fun tabletDone() = shootDone("agenda-done-tablet")

    private fun shootDone(name: String) {
        val play = game(seats = 6) {
            agendaPhase()
            openAgenda("Minister of War")
            resolve(Choice.For)
            act { openAgenda("Minister of Commerce", AgendaType.Law, AgendaOutcome.ElectPlayer) }
            resolve(Choice.Player(BEN))
        }
        val app = Device().start(play)
        compose.setContent { Shell(app) }
        compose.shoot(name)
    }

    @Test
    @Config(qualifiers = PHONE)
    fun phoneUnlisted() {
        val app = Device().start(game(seats = 6) { agendaPhase() })
        compose.setContent { Shell(app) }
        compose.onNodeWithText("Agenda not listed").performClick()
        compose.shoot("agenda-unlisted-phone")
    }

    @Test
    @Config(qualifiers = PHONE)
    fun phoneRider() {
        show {}
        shootRider("agenda-rider-phone")
    }

    @Test
    @Config(qualifiers = TABLET)
    fun tabletRider() {
        show {}
        shootRider("agenda-rider-tablet")
    }

    private fun shootRider(name: String) {
        compose.onNodeWithText("Rider or prediction").performClick()
        inSheet("Cleo").performScrollTo().performClick()
        inSheet("Against").performScrollTo().performClick()
        compose.shoot(name, compose.onNode(isDialog()))
    }

    private fun inSheet(text: String) = compose.onNode(hasText(text) and isSelectable() and hasAnyAncestor(isDialog()))

    /** The votes on a hidden card are in, and the card is looked for. */
    @Test
    @Config(qualifiers = PHONE)
    fun phoneHidden() {
        val play = game(seats = 3, ruleset = BASE_GAME.copy(pok = true)) {
            agendaPhase()
            openCard("covert")
            listOf(BEN, CLEO, ANNA).forEach { vote(Choice.Named("Ben"), 2, it) }
        }
        val app = Device().start(play)
        compose.setContent { Shell(app) }
        compose.onNode(hasSetTextAction()).performTextInput("pol")
        compose.shoot("agenda-hidden-phone")
    }

    @Test
    @Config(qualifiers = PHONE)
    fun phoneCorrection() {
        show { vote(Choice.For, 14) }
        shootCorrection("agenda-correction-phone")
    }

    /** The most a sheet's ballot has to hold on a tablet: six to choose from. */
    @Test
    @Config(qualifiers = TABLET)
    fun tabletCorrection() {
        election(AgendaOutcome.ElectPlayer) { vote(Choice.Player(CLEO), 14) }
        shootCorrection("agenda-correction-tablet")
    }

    private fun shootCorrection(name: String) {
        compose.onNodeWithContentDescription("More: Ben").performScrollTo().performClick()
        compose.onNodeWithText("Change vote").performClick()
        compose.shoot(name, compose.onNode(isDialog()))
    }

    /** What the advice against a vote in a sheet looks like above it. */
    @Test
    @Config(qualifiers = PHONE)
    fun phoneAnyway() {
        val play = withNekro(6) {
            agendaPhase()
            openAgenda("Minister of War")
        }
        val app = Device().start(play)
        compose.setContent { Shell(app) }
        compose.onNodeWithText("Ben votes anyway").performScrollTo().performClick()
        inSheet("For").performClick()
        compose.onNode(hasText("4") and hasAnyAncestor(isDialog())).performClick()
        compose.onNode(hasText("Cast") and hasAnyAncestor(isDialog())).performClick()
        compose.shoot("agenda-anyway-phone", compose.onAllNodes(isDialog()).onLast())
    }

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS)
    fun phoneSideways() {
        show { vote(Choice.For, 14) }
        compose.shoot("agenda-sideways-phone")
    }

    /** The least room of all: a phone on its side with its bars, and a player to elect. */
    @Test
    @Config(qualifiers = PHONE_SIDEWAYS_INSET)
    fun phoneSidewaysElect() {
        election(AgendaOutcome.ElectPlayer, covered = false) { vote(Choice.Player(CLEO), 14) }
        compose.onNode(hasText("Dana") and isSelectable()).performClick()
        compose.shoot("agenda-sideways-elect-phone")
    }

    /** More than a phone has room for, with Add below it all the same. */
    @Test
    @Config(qualifiers = PHONE)
    fun phoneRiderElection() {
        val play = game(seats = 8) {
            agendaPhase()
            openCard("minister_war")
        }
        val app = Device().start(play)
        compose.setContent { Shell(app) }
        compose.onNodeWithText("Rider or prediction").performScrollTo().performClick()
        compose.shoot("agenda-rider-election-phone", compose.onNode(isDialog()))
    }

    /** Six choices and a hint on a tablet leave the least room for Add. */
    @Test
    @Config(qualifiers = TABLET)
    fun tabletRiderElection() {
        election(AgendaOutcome.ElectPlayer)
        compose.onNodeWithText("Rider or prediction").performClick()
        compose.shoot("agenda-rider-election-tablet", compose.onNode(isDialog()))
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
