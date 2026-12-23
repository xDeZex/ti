package orrery.app.ui.now

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import orrery.app.PHONE
import orrery.app.TABLET
import orrery.app.ui.design.OrreryTheme
import orrery.app.ui.design.Window
import orrery.game.GrantId
import orrery.game.event.GameEvent
import orrery.game.event.PhaseEntered
import orrery.game.event.StatusStepDone
import orrery.game.event.VpGranted
import orrery.game.round.Phase
import orrery.game.round.StatusStep
import orrery.game.round.finishStep
import orrery.game.score.VpSource
import orrery.testkit.ANNA
import orrery.testkit.Script
import orrery.testkit.game

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class StatusPanelTest {
    @get:Rule
    val compose = createComposeRule()

    private val acts = mutableListOf<List<GameEvent>>()

    private val order = "Anna · Ben · Cleo"

    private fun status(play: Script.() -> Unit = {}) = game(seats = 3) {
        repeat(3) { pass() }
        play()
    }

    private fun show(play: Script) = compose.setContent {
        OrreryTheme { Window { StatusPanel(play.state, { acts += play.state.it() }, onScore = null) } }
    }

    private fun spoken(state: String) = SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, state)

    private fun step(step: StatusStep) = compose.onNodeWithText(step.text)

    private fun tap(text: String) = compose.onNodeWithText(text).performClick()

    @Test
    fun `a tap on a step does it`() {
        show(status())
        step(StatusStep.DrawActionCards).assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(listOf<List<GameEvent>>(listOf(StatusStepDone(StatusStep.DrawActionCards))), acts)
    }

    @Test
    fun `a done step says so and cannot be tapped`() {
        show(status { act { finishStep(StatusStep.ScoreObjectives) } })
        step(StatusStep.ScoreObjectives).assert(spoken("Done")).assertIsNotEnabled().performClick()
        step(StatusStep.RevealObjective).assert(spoken("Next step"))
        step(StatusStep.DrawActionCards).assert(spoken("To do"))
        compose.onNodeWithText(order).assertDoesNotExist()
        assertEquals(emptyList<List<GameEvent>>(), acts)
    }

    @Test
    fun `the scoring step names the seats in initiative order`() {
        show(status())
        compose.onNodeWithText(order).assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = TABLET)
    fun `on a tablet a step is a larger target`() {
        show(status())
        step(StatusStep.RepairUnits).assertHeightIsAtLeast(64.dp)
    }

    @Test
    fun `finishing leads to the next round`() {
        show(status())
        tap("Finish all: Round 2")
        assertEquals(listOf<List<GameEvent>>(listOf(PhaseEntered(Phase.Strategy))), acts)
    }

    @Test
    fun `finishing leads to the agenda once the custodians are gone`() {
        show(status { act { listOf(VpGranted(GrantId(1), ANNA, VpSource.Custodians, 1)) } })
        tap("Finish all: Agenda phase")
        assertEquals(listOf<List<GameEvent>>(listOf(PhaseEntered(Phase.Agenda))), acts)
    }

    @Test
    fun `with every step done nothing is left to finish`() {
        show(status { StatusStep.entries.forEach { act { finishStep(it) } } })
        tap("Round 2")
        assertEquals(listOf<List<GameEvent>>(listOf(PhaseEntered(Phase.Strategy))), acts)
    }

    @Test
    fun `the other destination is one tap too`() {
        show(status())
        tap("Agenda phase")
        assertEquals(listOf<List<GameEvent>>(listOf(PhaseEntered(Phase.Agenda))), acts)
    }
}
