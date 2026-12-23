package orrery.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import orrery.app.ui.design.OrreryTheme
import orrery.app.ui.design.PrimaryButton
import orrery.app.ui.design.Section
import orrery.app.ui.design.Window
import orrery.game.round.Phase
import orrery.game.round.StatusStep
import orrery.game.round.activeSeat
import orrery.game.round.finishStep
import orrery.game.score.unrevealed
import orrery.testkit.ANNA
import orrery.testkit.Script
import orrery.testkit.agendaPhase
import orrery.testkit.game
import orrery.testkit.openAgenda

/** The audit of the screens finds what it is there to find. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AuditTest {
    @get:Rule
    val compose = createComposeRule()

    private fun show(content: @Composable () -> Unit) = compose.setContent { OrreryTheme { Window(content) } }

    @Test
    @Config(qualifiers = PHONE)
    fun `a target below 48 dp on a phone`() {
        show { Targets() }
        assertEquals(listOf("target \"small\" is 40 x 48 dp"), compose.onRoot().smallTargets())
    }

    @Test
    @Config(qualifiers = TABLET)
    fun `a target below 64 dp on a tablet`() {
        show { Targets() }
        assertEquals(
            listOf("target \"small\" is 40 x 48 dp", "target \"middling\" is 48 x 48 dp"),
            compose.onRoot().smallTargets(),
        )
    }

    @Composable
    private fun Targets() = Column {
        Text("small", Modifier.size(40.dp, 48.dp).clickable {})
        Text("middling", Modifier.size(48.dp).clickable {})
        Text("large", Modifier.size(64.dp).clickable {})
    }

    @Test
    @Config(qualifiers = PHONE)
    fun `a faint text, also beside a clear one in the same tile, but not one that cannot be used`() {
        show {
            Column(Modifier.clickable {}) {
                Text("clear")
                Text("faint", color = Color.DarkGray)
                Text("off", Modifier.semantics { disabled() }, color = Color.DarkGray)
            }
        }
        assertEquals(listOf("faint"), compose.onRoot().faintTexts().map { it.split('"')[1] })
        assertEquals(emptyList(), compose.onRoot().faintTexts(covered = "faint"))
    }

    @Test
    @Config(qualifiers = PHONE)
    fun `a second brass button in a window, but not one that cannot be used or one in a dialog`() {
        show {
            Column {
                PrimaryButton("first", {})
                PrimaryButton("second", {})
                PrimaryButton("off", {}, enabled = false)
                Dialog(onDismissRequest = {}) { PrimaryButton("asked", {}) }
            }
        }
        val windows = compose.onAllNodes(isRoot())
        val faults = List(windows.fetchSemanticsNodes().size) { windows[it].extraBrass() }.flatten()
        assertEquals(listOf("2 brass buttons: \"first\", \"second\""), faults)
        assertFailsWith<AssertionError> { compose.assertOneBrass() }
    }

    @Test
    @Config(qualifiers = PHONE)
    fun `something to tap outside every group`() {
        show {
            Column {
                Section(null) { Text("inside", Modifier.clickable {}) }
                Text("loose", Modifier.clickable {})
            }
        }
        assertEquals(listOf("\"loose\" stands in no group"), compose.onRoot().ungrouped())
        assertFailsWith<AssertionError> { compose.assertGrouped() }
    }
}

/** One brass button and nothing to tap on the bare background, on the screens of package T, in every phase. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
open class ScreenRulesTest {
    @get:Rule
    val compose = createComposeRule()

    private val device = Device()

    /** [grouped] is false for a panel that still has the body it had before the redesign. */
    private fun holds(play: Script, screen: Screen.InGame = Screen.Now, grouped: Boolean = true) {
        val app = device.start(play, screen)
        compose.setContent { Shell(app) }
        compose.waitForIdle()
        compose.assertOneBrass()
        if (grouped) compose.assertGrouped()
    }

    @Test
    fun `picking strategy cards`() = holds(game(startIn = Phase.Strategy))

    @Test
    fun `every card picked`() = holds(game(startIn = Phase.Strategy) { pick(1, 2, 3, 4, 5, 6) })

    @Test
    fun `a turn`() = holds(
        game(startIn = Phase.Strategy) {
            pick(1, 2, 3, 4, 5, 6)
            startActionPhase()
        },
    )

    @Test
    fun `the secondaries, with a speaker owed`() = holds(
        game(startIn = Phase.Strategy) {
            pick(3, 2, 1, 4, 5, 6)
            startActionPhase()
            while (state.activeSeat() != ANNA) endTurn()
            play(3)
        },
    )

    private fun status(steps: Int) = game(seats = 6) {
        state.unrevealed().take(2).forEach { reveal(it.id) }
        everyonePasses()
        StatusStep.entries.take(steps).forEach { step -> act { finishStep(step) } }
    }

    @Test
    fun `scoring in the status phase`() = holds(status(steps = 0))

    @Test
    fun `revealing in the status phase`() = holds(status(steps = 1))

    @Test
    fun `the steps at the table`() = holds(status(steps = 2))

    @Test
    fun `the agenda phase before a card is found`() = holds(game { agendaPhase() }, grouped = false)

    @Test
    fun `a ballot`() = holds(
        game {
            agendaPhase()
            openAgenda()
        },
        grouped = false,
    )

    @Test
    fun `a game that is over`() = holds(game { endGame(ANNA) })

    @Test
    fun tools() = holds(game(), Screen.Tools)
}

/** The same on a tablet, where the side pane stands beside Now. */
@Config(qualifiers = TABLET)
class ScreenRulesTabletTest : ScreenRulesTest()
