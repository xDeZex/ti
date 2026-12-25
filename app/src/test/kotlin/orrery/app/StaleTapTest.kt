package orrery.app

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import orrery.app.ui.agenda.AgendaPanel
import orrery.app.ui.design.OrreryTheme
import orrery.app.ui.design.Window
import orrery.app.ui.frontier.FrontierScreen
import orrery.app.ui.now.NowScreen
import orrery.app.ui.score.EndGamePrompt
import orrery.app.ui.score.ScoreScreen
import orrery.app.ui.setup.SeatsScreen
import orrery.catalog.VpSourceId
import orrery.game.agenda.Choice
import orrery.game.event.GameEvent
import orrery.game.event.PhaseEntered
import orrery.game.event.RulesetEdited
import orrery.game.frontier.claimSlice
import orrery.game.frontier.expedition
import orrery.game.log.Command
import orrery.game.log.GameState
import orrery.game.round.Phase
import orrery.game.round.StatusStep
import orrery.game.round.finishStep
import orrery.game.score.addPoints
import orrery.game.score.adjustPoints
import orrery.game.score.unrevealed
import orrery.game.setup.editRuleset
import orrery.testkit.ANNA
import orrery.testkit.BASE_GAME
import orrery.testkit.BEN
import orrery.testkit.CLEO
import orrery.testkit.Script
import orrery.testkit.abstain
import orrery.testkit.agendaPhase
import orrery.testkit.game
import orrery.testkit.openAgenda
import orrery.testkit.resolve

/** A screen names what it showed: its tap does nothing where the game has moved on. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class StaleTapTest {
    @get:Rule
    val compose = createComposeRule()

    private val sent = mutableListOf<Command>()

    private fun show(state: GameState) = compose.setContent {
        OrreryTheme {
            Window {
                NowScreen(state, { sent += it }, agenda = { AgendaPanel(state, { sent += it }, { sent += it }, it) })
            }
        }
    }

    /** What the one tap makes of the game as it is after [meanwhile]. */
    private fun Script.tapLandsAfter(meanwhile: Script.() -> Unit): List<GameEvent> {
        meanwhile()
        return sent.single().invoke(state)
    }

    @Test
    fun `a pick is not made for the seat that picks after the one shown`() {
        val play = game(seats = 3, startIn = Phase.Strategy)
        show(play.state)
        compose.onNodeWithContentDescription("1 Leadership").performScrollTo().performClick()

        assertEquals(emptyList(), play.tapLandsAfter { pick(2) })
    }

    @Test
    fun `All done goes where its button said, though the custodians have gone since`() {
        val play = game(seats = 3) {
            everyonePasses()
            act { finishStep(StatusStep.ScoreObjectives) }
            act { finishStep(StatusStep.RevealObjective) }
        }
        show(play.state)
        compose.onNodeWithText("All done", substring = true).performClick()

        val events = play.tapLandsAfter { act { addPoints(BEN, VpSourceId("custodians")) } }
        assertEquals(PhaseEntered(Phase.Strategy), events.first())
    }

    @Test
    fun `the custodians token is not taken twice when two devices record it`() {
        val play = game(seats = 3) {
            everyonePasses()
            act { finishStep(StatusStep.ScoreObjectives) }
            act { finishStep(StatusStep.RevealObjective) }
        }
        show(play.state)
        compose.onNodeWithText("Custodians token taken").performScrollTo().performClick()
        compose.onNodeWithText("Ben").performScrollTo().performClick()
        assertTrue(sent.single().invoke(play.state).isNotEmpty())

        assertEquals(emptyList(), play.tapLandsAfter { addPoints(CLEO, "custodians") })
    }

    @Test
    fun `the game is not ended for a leader who has been overtaken`() {
        val play = game(seats = 3) {
            points(ANNA, 1)
            state.unrevealed().forEach { reveal(it.id) }
            everyonePasses()
            act { finishStep(StatusStep.ScoreObjectives) }
        }
        show(play.state)
        compose.onNodeWithText("End the game").performClick()

        assertEquals(emptyList(), play.tapLandsAfter { points(BEN, 2) })
    }

    @Test
    fun `an abstention is not cast on the agenda after the one shown`() {
        val play = game(seats = 3) {
            agendaPhase()
            openAgenda("First")
        }
        show(play.state)
        compose.onNodeWithText("Abstain").performClick()

        val events = play.tapLandsAfter {
            repeat(3) { abstain() }
            resolve(Choice.For)
            openAgenda("Second")
        }
        assertEquals(emptyList(), events)
    }

    @Test
    fun `an event switched on keeps one switched on elsewhere since`() {
        val play = game(seats = 3, ruleset = BASE_GAME.copy(thundersEdge = true))
        compose.setContent { OrreryTheme { Window { SeatsScreen(play.state, { sent += it }) } } }
        val (first, second) = play.state.setup.ruleset.galacticEvents()
        compose.tap("Galactic events: none")
        compose.onNodeWithText(first.name).performScrollTo().performClick()

        val events = play.tapLandsAfter {
            act { editRuleset(setup.ruleset.config.copy(galacticEvents = setOf(second.id))) }
        }
        assertEquals(setOf(first.id, second.id), (events.single() as RulesetEdited).ruleset.galacticEvents)
    }

    @Test
    fun `a slice is not claimed from somebody who took it since it showed as free`() {
        val play = game(seats = 3, ruleset = BASE_GAME.copy(pok = true, thundersEdge = true))
        compose.setContent { OrreryTheme { Window { FrontierScreen(play.state, { sent += it }) } } }
        val slice = play.state.expedition().first().slice
        compose.tap(slice.name)
        compose.onNodeWithContentDescription("Ben claims ${slice.name}").performScrollTo().performClick()

        assertEquals(emptyList(), play.tapLandsAfter { act { claimSlice(ANNA, slice.id) } })
    }

    @Test
    fun `an objective asked for on Score is not a second one beside another's`() {
        val play = game(seats = 3)
        compose.setContent { OrreryTheme { Window { ScoreScreen(play.state, { sent += it }) } } }
        val (first, second) = play.state.unrevealed()
        compose.tap("Reveal an objective")
        compose.tap("${first.name} · stage ${first.stage}")

        assertEquals(emptyList(), play.tapLandsAfter { reveal(second.id) })
    }

    @Test
    fun `the prompt does not end the game for one who is no longer there`() {
        val play = game(seats = 3) { points(ANNA, 10) }
        compose.setContent {
            OrreryTheme {
                Window { EndGamePrompt(play.state, { sent += it }, declined = null, onDecline = {}) }
            }
        }
        compose.onNodeWithText("End game").performClick()

        assertEquals(emptyList(), play.tapLandsAfter { act { adjustPoints(ANNA, -1) } })
    }
}
