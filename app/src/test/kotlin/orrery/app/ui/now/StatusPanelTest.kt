package orrery.app.ui.now

import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.filterToOne
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import kotlin.test.assertEquals
import kotlin.test.assertTrue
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
import orrery.app.assertInReach
import orrery.app.assertScreenRules
import orrery.app.contrast
import orrery.app.drawn
import orrery.app.tap
import orrery.app.ui.design.OrreryTheme
import orrery.app.ui.design.Window
import orrery.catalog.FactionId
import orrery.catalog.ObjectiveId
import orrery.game.GrantId
import orrery.game.event.GameEnded
import orrery.game.event.GameEvent
import orrery.game.event.ObjectiveRevealed
import orrery.game.event.PhaseEntered
import orrery.game.event.StatusStepDone
import orrery.game.event.VpGranted
import orrery.game.log.Command
import orrery.game.round.Phase
import orrery.game.round.StatusStep
import orrery.game.round.finishStep
import orrery.game.round.stepsToDo
import orrery.game.score.VpSource
import orrery.game.score.objectiveName
import orrery.game.score.unrevealed
import orrery.game.setup.setFaction
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.Script
import orrery.testkit.game
import orrery.testkit.tech

private val MONUMENT = ObjectiveId("monument")

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class StatusPanelTest {
    @get:Rule
    val compose = createComposeRule()

    private val commands = mutableListOf<Command>()
    private val acts = mutableListOf<List<GameEvent>>()

    private fun status(play: Script.() -> Unit = {}) = game(seats = 3) {
        everyonePasses()
        play()
    }

    private fun Script.done(vararg steps: StatusStep) = steps.forEach { step -> act { finishStep(step) } }

    private fun atTheTable(play: Script.() -> Unit = {}) = status {
        done(StatusStep.ScoreObjectives, StatusStep.RevealObjective)
        play()
    }

    /** The search for the next card is a button that finds [MONUMENT]. */
    private fun show(play: Script, day: Boolean = false) = compose.setContent {
        OrreryTheme(day) {
            Window {
                NowScreen(
                    play.state,
                    {
                        commands += it
                        acts += play.state.it()
                    },
                    agenda = {},
                    scoring = { Text("scoring slot") },
                    reveal = { onPick, _ ->
                        val card = play.state.unrevealed().first { it.id == MONUMENT }
                        TextButton({ onPick(card) }) { Text("found") }
                    },
                )
            }
        }
    }

    private fun spoken(state: String) = SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, state)

    private fun step(step: StatusStep) = compose.onNodeWithText(step.text)

    /** In the dock. */
    private fun press(text: String) = compose.onNodeWithText(text).assertIsDisplayed().performClick()

    private fun assertSent(vararg events: GameEvent) = assertEquals(listOf(events.toList()), acts)

    @Test
    fun `whoever took the custodians token is recorded where the phase ends, and the agenda phase follows`() {
        val app = Device().start(atTheTable(), Screen.Now)
        compose.setContent { Shell(app) }
        compose.onNodeWithText("Who took it?").assertDoesNotExist()
        compose.onNodeWithText("Custodians token taken").performScrollTo().performClick()
        compose.onNodeWithText("Who took it?").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Ben").performScrollTo().performClick()
        compose.runOnIdle {
            val game = checkNotNull(app.session.state.value).game
            assertEquals(Phase.Agenda, game.round.phase)
            assertEquals(1, game.round.number)
            assertEquals(listOf(BEN), game.score.grants.map { it.seat })
        }
        compose.onNodeWithText("Undo", substring = true).performClick()
        compose.onNodeWithText("All done: Round 2").assertIsDisplayed()
        compose.onNodeWithText("Custodians token taken").assertExists()
    }

    @Test
    fun `a custodians point that reaches the target asks about the end of the game`() {
        compose.setContent { Shell(Device().start(atTheTable { points(BEN, 9) }, Screen.Now)) }
        compose.onNodeWithText("Custodians token taken").performScrollTo().performClick()
        compose.onNodeWithText("Ben").performScrollTo().performClick()
        compose.onNodeWithText("Ben has 10. End the game?").assertIsDisplayed()
    }

    @Test
    fun `it is not offered before the steps at the table, where it would skip scoring or the reveal`() {
        val app = Device().start(status(), Screen.Now)
        compose.setContent { Shell(app) }
        compose.onNodeWithText("Scoring done").assertExists()
        compose.onNodeWithText("Custodians token taken").assertDoesNotExist()
        compose.onNodeWithText("Scoring done").performClick()
        compose.onNodeWithText("Reveal objective").assertExists()
        compose.onNodeWithText("Custodians token taken").assertDoesNotExist()
        compose.onNodeWithText("Already revealed").performScrollTo().performClick()
        compose.onNodeWithText("Custodians token taken").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `with the deck spent it is offered to a table that plays on`() {
        val spent = game(seats = 3) {
            state.unrevealed().take(10).forEach { reveal(it.id) }
            everyonePasses()
            done(StatusStep.ScoreObjectives)
        }
        compose.setContent { Shell(Device().start(spent, Screen.Now)) }
        compose.onNodeWithText("End the game").assertExists()
        compose.onNodeWithText("Already revealed").performScrollTo().performClick()
        compose.onNodeWithText("Custodians token taken").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `it is offered still with every step done`() {
        show(status { done(*StatusStep.entries.toTypedArray()) })
        compose.onNodeWithText("Custodians token taken").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `once somebody has the token it is offered no more`() {
        show(atTheTable { addPoints(BEN, "custodians") })
        compose.onNodeWithText("Custodians token taken").assertDoesNotExist()
    }

    @Test
    fun `leaving the offer alone costs no tap`() {
        show(atTheTable())
        compose.onNodeWithText("Custodians token taken").assertExists()
        press("All done: Round 2")
        assertEquals(PhaseEntered(Phase.Strategy), acts.single().first())
    }

    @Test
    fun `the first step is to score, in initiative order`() {
        show(status())
        compose.onNodeWithText("1 · Score objectives").assertIsDisplayed()
        compose.onNodeWithText("In this order: Anna, Ben, Cleo").assertIsDisplayed()
        compose.onNodeWithText("scoring slot").assertIsDisplayed()
        compose.onNodeWithText("Next: reveal an objective").assertIsDisplayed()
        compose.onNodeWithText("At the table: 6 steps").performScrollTo().assertIsDisplayed()
        press("Scoring done")
        assertSent(StatusStepDone(StatusStep.ScoreObjectives))
    }

    @Test
    fun `it is scored right there`() {
        val card = ObjectiveId("diversify")
        val play = status { reveal(card) }
        compose.setContent { Shell(Device().start(play, Screen.Now)) }
        compose.onNodeWithText("Scoring done").assertInReach()
        compose.onNodeWithContentDescription("Anna: ${play.state.objectiveName(card)}").assertIsDisplayed()
        compose.onNodeWithContentDescription("Anna: secret objective").assertIsDisplayed()
        compose.onNodeWithText("Score objectives").assertDoesNotExist()
        compose.assertScreenRules()
    }

    @Test
    fun `the second step reveals, and one undo takes back card and step`() {
        val play = status { done(StatusStep.ScoreObjectives) }
        val before = play.state
        show(play)
        compose.onNodeWithText("2 · Reveal an objective").assertIsDisplayed()
        compose.onNodeWithText("Next: six steps at the table").assertIsDisplayed()
        press("Reveal objective")
        compose.onNodeWithText("found").performClick()
        compose.onNodeWithText("found").assertDoesNotExist()
        assertSent(ObjectiveRevealed(MONUMENT), StatusStepDone(StatusStep.RevealObjective))

        play.act(commands.single())
        assertEquals(StatusStep.DrawActionCards, play.state.stepsToDo().first())
        play.undo()
        assertEquals(before.score.revealed, play.state.score.revealed)
        assertEquals(before.stepsToDo(), play.state.stepsToDo())
    }

    @Test
    fun `a card that was turned up on the score screen needs no second one`() {
        show(status { done(StatusStep.ScoreObjectives) })
        compose.tap("Already revealed")
        assertSent(StatusStepDone(StatusStep.RevealObjective))
    }

    @Test
    fun `with the deck spent the game ends, won by the leader`() {
        show(
            game(seats = 3) {
                points(BEN, 4)
                state.unrevealed().take(10).forEach { reveal(it.id) }
                everyonePasses()
                done(StatusStep.ScoreObjectives)
            },
        )
        compose.onNodeWithText("No objective is left to reveal: Ben wins").assertIsDisplayed()
        compose.onNodeWithText("Reveal objective").assertDoesNotExist()
        press("End the game")
        assertSent(GameEnded(BEN))
    }

    @Test
    fun `the first to the target wins the spent deck, as on Score, though another is earlier in initiative`() {
        show(
            game(seats = 3) {
                points(BEN, 10)
                points(ANNA, 10)
                state.unrevealed().take(10).forEach { reveal(it.id) }
                everyonePasses()
                done(StatusStep.ScoreObjectives)
            },
        )
        compose.onNodeWithText("No objective is left to reveal: Ben wins").assertIsDisplayed()
        press("End the game")
        assertSent(GameEnded(BEN))
    }

    @Test
    fun `a tap on a step at the table does it`() {
        show(atTheTable())
        step(StatusStep.DrawActionCards).assertHeightIsAtLeast(48.dp).performClick()
        assertSent(StatusStepDone(StatusStep.DrawActionCards))
    }

    @Test
    fun `a step names who does more than the others`() {
        show(atTheTable { tech(ANNA, "nm") })
        step(StatusStep.DrawActionCards).assertTextContains("Anna: 2 (Neural Motivator)")
        compose.assertScreenRules()
    }

    @Test
    fun `scoring names what happens as the phase starts`() {
        show(status { act { setFaction(BEN, FactionId("arborec")) } })
        compose.onNodeWithText("As the phase starts, Ben places 1 infantry (Mitosis)", substring = true)
            .assertIsDisplayed()
    }

    @Test
    fun `a done step says so and cannot be tapped`() {
        show(atTheTable { done(StatusStep.DrawActionCards) })
        step(StatusStep.DrawActionCards).assert(spoken("Done")).assertIsNotEnabled().performClick()
        step(StatusStep.RepairUnits).assert(spoken("To do"))
        assertEquals(emptyList<List<GameEvent>>(), acts)
        compose.assertScreenRules()
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE) // Draws the colours for real.
    fun `a done step stays readable by day`() {
        show(atTheTable { done(StatusStep.DrawActionCards) }, day = true)
        val title = compose.onNodeWithText(StatusStep.DrawActionCards.text, useUnmergedTree = true).fetchSemanticsNode()

        val ratio = (title.root as RootForTest).drawn().contrast(title.boundsInRoot)!!

        assertTrue(ratio >= 4.5f, "contrast $ratio")
    }

    @Test
    @Config(qualifiers = TABLET)
    fun `on a tablet a step is a larger target`() {
        show(atTheTable())
        // The side pane has it too, to read.
        compose.onAllNodesWithText(StatusStep.RepairUnits.text).filterToOne(hasClickAction())
            .assertHeightIsAtLeast(64.dp)
    }

    @Test
    @Config(qualifiers = TABLET)
    fun `a tablet shows the eight steps beside the one to do`() {
        show(status { done(StatusStep.ScoreObjectives) })
        compose.onNodeWithText("Score objectives").assert(spoken("Done"))
        step(StatusStep.RevealObjective).assert(spoken("Next step"))
        step(StatusStep.DrawActionCards).assert(spoken("To do"))
        compose.onNodeWithText("Then").assertDoesNotExist()
        compose.assertScreenRules()
    }

    @Test
    @Config(qualifiers = TABLET)
    fun `a tablet has no score screen beside the steps`() {
        compose.setContent { Shell(Device().start(status(), Screen.Now)) }
        compose.onNodeWithText("Adjust by hand").assertDoesNotExist()
        compose.onNodeWithText("Reveal objective").assertDoesNotExist()
        compose.onAllNodes(hasContentDescription(" plus 1", substring = true)).assertCountEquals(0)
    }

    @Test
    fun `finishing leads to the next round`() {
        show(atTheTable())
        press("All done: Round 2")
        assertSent(PhaseEntered(Phase.Strategy))
    }

    @Test
    fun `finishing leads to the agenda once the custodians are gone`() {
        show(atTheTable { act { listOf(VpGranted(GrantId(1), ANNA, VpSource.Custodians, 1)) } })
        compose.onNodeWithText("Round 2 without agendas").performScrollTo().assertIsDisplayed()
        press("All done: Agenda phase")
        assertSent(PhaseEntered(Phase.Agenda))
    }

    @Test
    fun `with every step done the way on is still there`() {
        show(status { done(*StatusStep.entries.toTypedArray()) })
        press("All done: Round 2")
        assertSent(PhaseEntered(Phase.Strategy))
    }

    @Test
    fun `the other destination is one tap too`() {
        show(atTheTable())
        compose.tap("Agenda phase")
        assertSent(PhaseEntered(Phase.Agenda))
    }

    @Test
    fun `the phase can be left before it is scored`() {
        show(status())
        compose.onNodeWithText("Agenda phase").performScrollTo().assertIsDisplayed()
        compose.tap("Round 2")
        assertSent(PhaseEntered(Phase.Strategy))
    }
}
