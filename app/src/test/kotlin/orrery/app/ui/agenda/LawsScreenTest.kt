package orrery.app.ui.agenda

import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import kotlin.test.assertEquals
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
import orrery.app.assertScreenRules
import orrery.app.sees
import orrery.catalog.AgendaOutcome
import orrery.catalog.AgendaType
import orrery.catalog.VpSourceId
import orrery.game.agenda.Choice
import orrery.game.agenda.LawId
import orrery.game.agenda.laws
import orrery.game.round.nextRound
import orrery.game.round.speaker
import orrery.game.score.addPoints
import orrery.game.score.points
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.CLEO
import orrery.testkit.Script
import orrery.testkit.agendaPhase
import orrery.testkit.game
import orrery.testkit.openAgenda
import orrery.testkit.openCard
import orrery.testkit.removeLaw
import orrery.testkit.resolve
import orrery.testkit.rider

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class LawsScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private fun show(play: Script): AppState {
        val app = Device().start(play, Screen.Laws)
        compose.setContent { Shell(app) }
        return app
    }

    @Test
    fun `without laws it says so`() {
        show(game(seats = 3))
        compose.sees("No laws are in play.")
    }

    @Test
    fun `a law is listed with who was elected, removed and brought back by undo`() {
        show(
            game(seats = 3) {
                agendaPhase()
                openAgenda("Test law", AgendaType.Law, AgendaOutcome.ElectPlayer)
                resolve(Choice.Player(BEN))
            },
        )
        compose.sees("Test law")
        compose.sees("Ben")
        compose.sees("Passed in round 1")

        compose.assertScreenRules()
        // A tap on the name removes nothing.
        compose.onNodeWithText("Test law").performClick()
        compose.sees("Test law")

        compose.onNodeWithContentDescription("More: Test law").performScrollTo().performClick()
        compose.onNodeWithText("Remove").performClick()
        compose.sees("No laws are in play.")

        compose.onNodeWithText("Undo:", substring = true).performClick()
        compose.sees("Test law")
    }

    @Test
    fun `removing a law that takes a point with it says whose`() {
        show(
            game(seats = 3) {
                agendaPhase()
                openCard("censure")
                resolve(Choice.Player(BEN))
            },
        )
        compose.onNodeWithContentDescription("More: Political Censure").performScrollTo().performClick()
        compose.onNodeWithText("Remove: Ben loses 1 VP").performClick()
        compose.sees("No laws are in play.")
    }

    private fun correct(law: String) {
        compose.onNodeWithContentDescription("More: $law").performScrollTo().performClick()
        compose.onNodeWithText("Correct the vote").performClick()
    }

    @Test
    fun `a law recorded as voted down is put in play rounds later, and nothing since is lost`() {
        val app = show(
            game(seats = 3) {
                agendaPhase()
                openCard("regulations")
                rider(BEN, Choice.For, imperial = true)
                resolve(Choice.Against)
                nextRound()
                points(CLEO, 2)
            },
        )
        compose.sees("No laws are in play.")
        compose.sees("Voted on in round 1")
        compose.assertScreenRules()
        compose.onNodeWithText("Fleet Regulations").performClick()
        compose.onNodeWithText("Ben gains 1 VP").performClick()
        compose.sees("Passed in round 1")
        val game = app.session.state.value!!.game
        assertEquals(listOf(0, 1, 2), listOf(ANNA, BEN, CLEO).map(game::points))
        assertEquals(2, game.round.number)

        correct("Fleet Regulations")
        compose.onNodeWithText("Ben loses 1 VP").performClick()
        compose.sees("Voted on in round 1")
        compose.onNodeWithText("Undo:", substring = true).performClick()
        compose.sees("Passed in round 1")
    }

    @Test
    fun `whoever a law names is changed on the law, and its point follows`() {
        val app = show(
            game(seats = 3) {
                agendaPhase()
                openCard("shard_of_the_throne")
                resolve(Choice.Player(BEN))
            },
        )
        correct("Shard of the Throne")
        compose.onNodeWithText("Cleo").performClick()
        compose.sees("Cleo")
        assertEquals(1, app.session.state.value!!.game.points(CLEO))
    }

    @Test
    fun `an elected planet is changed from a list`() {
        show(
            game(seats = 3) {
                agendaPhase()
                openCard("terraforming_initiative")
                resolve(Choice.Named("Bereg"))
            },
        )
        correct("Terraforming Initiative")
        compose.onNode(hasSetTextAction()).performTextInput("aby")
        compose.onNodeWithText("Abyz").performScrollTo().performClick()
        compose.sees("Abyz")
        compose.onNodeWithText("Bereg").assertDoesNotExist()
    }

    @Test
    fun `a removed law comes back with whom it names`() {
        show(
            game(seats = 3) {
                agendaPhase()
                openCard("minister_war")
                resolve(Choice.Player(BEN))
                removeLaw(LawId(1))
            },
        )
        compose.onNodeWithText("Minister of War").performClick()
        compose.onNodeWithText("Anna").performClick()
        compose.sees("Anna")
        compose.sees("Passed in round 1")
    }

    @Test
    fun `a point entered by hand that may be the vote's is left, and the sheet says so`() {
        val app = show(
            game(seats = 3) {
                agendaPhase()
                openCard("regulations")
                rider(BEN, Choice.For, imperial = true)
                resolve(Choice.Against)
                act { addPoints(BEN, VpSourceId("imp_rider")) }
            },
        )
        compose.onNodeWithText("Fleet Regulations").performClick()
        compose.onNodeWithText("Points that may not be from this vote stay (Ben): check them on Score").performClick()
        compose.sees("Passed in round 1")
        assertEquals(1, app.session.state.value!!.game.points(BEN))
    }

    @Test
    fun `a directive is put right with its points and the speaker`() {
        val app = show(
            game(seats = 3) {
                agendaPhase()
                openCard("execution")
                rider(CLEO, Choice.Player(ANNA), imperial = true)
                resolve(Choice.Player(BEN))
            },
        )
        compose.sees("Directives")
        compose.assertScreenRules()
        compose.onNodeWithText("Public Execution").performScrollTo().performClick()
        compose.onNodeWithText("As recorded").assertHasNoClickAction()
        compose.onNodeWithText("Nothing changes").assertHasNoClickAction()
        compose.onNodeWithText("Cleo gains 1 VP. Ben becomes speaker").performClick()
        val game = app.session.state.value!!.game
        assertEquals(1 to BEN, game.points(CLEO) to game.speaker())

        compose.onNodeWithText("Public Execution").performScrollTo().performClick()
        compose.onNodeWithText("As recorded. Cleo loses 1 VP. Anna becomes speaker").assertHasClickAction()
    }

    private fun line(text: String) = compose.onNodeWithText(text, substring = true)

    private val speakerLine = "The speaker stays: change it by hand if need be."
    private val lawsLine = "The laws stay as they are: put them right one by one."

    @Test
    fun `a speaker that does not follow the vote stays, and the sheet says so`() {
        val app = show(
            game(seats = 3) {
                agendaPhase()
                openCard("execution")
                resolve(Choice.Player(BEN))
            },
        )
        compose.onNodeWithText("Public Execution").performScrollTo().performClick()
        line(speakerLine).assertDoesNotExist()
        line(lawsLine).assertDoesNotExist()
        compose.onNodeWithText("Ben becomes speaker").performClick()
        compose.onNodeWithText("Public Execution").performScrollTo().performClick()
        line(speakerLine).assertExists()
        compose.onNodeWithText("As recorded").assertHasNoClickAction()
        assertEquals(BEN, app.session.state.value!!.game.speaker())
    }

    @Test
    fun `while the agenda phase lasts, the sheet says whom the record keeps from voting`() {
        fun play(next: Boolean) = game(seats = 3) {
            agendaPhase()
            openCard("execution")
            resolve(Choice.Player(BEN))
            if (next) nextRound()
        }
        val app = show(play(next = false))
        compose.onNodeWithText("Public Execution").performScrollTo().performClick()
        val text = "Voting in this phase goes by the record: Ben is not asked, but can vote."
        line(text).assertExists()
        compose.runOnIdle { app.session.perform { nextRound() } }
        line(text).assertDoesNotExist()
    }

    @Test
    fun `a directive on the laws that moves only a rider's point says that they stay`() {
        val app = show(
            game(seats = 3) {
                agendaPhase()
                openCard("regulations")
                resolve(Choice.For)
                openCard("constitution")
                rider(BEN, Choice.For, imperial = true)
                resolve(Choice.For)
            },
        )
        compose.onNodeWithText("New Constitution").performScrollTo().performClick()
        line(lawsLine).assertExists()
        line(speakerLine).assertDoesNotExist()
        compose.onNodeWithText("Ben loses 1 VP").performClick()
        assertEquals(emptyList(), app.session.state.value!!.game.laws())
    }

    @Test
    fun `a directive that left nothing in the app is not listed`() {
        show(
            game(seats = 3) {
                agendaPhase()
                openAgenda("House rule", AgendaType.Directive, AgendaOutcome.ForAgainst)
                resolve(Choice.For)
            },
        )
        compose.sees("No laws are in play.")
        compose.onNodeWithText("Directives").assertDoesNotExist()
    }

    @Test
    fun `of two laws with one name the older is put right on its own row`() {
        val app = show(
            game(seats = 3) {
                agendaPhase()
                listOf(BEN, CLEO).forEach {
                    openAgenda("House rule", AgendaType.Law, AgendaOutcome.ElectPlayer)
                    resolve(Choice.Player(it))
                }
            },
        )
        compose.onAllNodesWithContentDescription("More: House rule").onFirst().performScrollTo().performClick()
        compose.onNodeWithText("Correct the vote").performClick()
        compose.onNodeWithText("Anna").performClick()
        val holders = app.session.state.value!!.game.laws().map { it.elected }
        assertEquals(setOf<Choice>(Choice.Player(ANNA), Choice.Player(CLEO)), holders.toSet())
    }
}
