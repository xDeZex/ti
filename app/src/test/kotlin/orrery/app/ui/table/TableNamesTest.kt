package orrery.app.ui.table

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.text.TextLayoutResult
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import orrery.app.Device
import orrery.app.PHONE
import orrery.app.PHONE_SIDEWAYS
import orrery.app.Screen
import orrery.app.Shell
import orrery.app.TABLET
import orrery.game.SeatId
import orrery.game.clock.TimerRules
import orrery.game.round.Phase
import orrery.game.round.endTurn
import orrery.game.setup.renameSeat
import orrery.store.TableLook
import orrery.testkit.Script
import orrery.testkit.game

/** Whose turn it is and what they can do is what the table view is for: none of it is cut. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = PHONE)
class TableNamesTest {
    @get:Rule
    val compose = createComposeRule()

    private fun show(play: Script, flat: Boolean, timer: TimerRules? = null) {
        val app = Device().start(play, Screen.Table, timer)
        app.chooseTable(TableLook(flat = flat))
        compose.setContent { Shell(app) }
    }

    /** [seats] players, the one [turns] turns round having the move, under the name [name]. */
    private fun named(seats: Int, turns: Int, name: String) = game(seats = seats, startIn = Phase.Strategy) {
        act { renameSeat(SeatId(turns), name) }
        pick(*(1..seats).toList().toIntArray())
        startActionPhase()
        repeat(turns) { act { endTurn() } }
    }

    /** Wherever [text] is written, all of it is. */
    private fun assertNeverCut(text: String) {
        val nodes = compose.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes()
        assertTrue(nodes.isNotEmpty(), "$text is not written")
        nodes.forEach { node ->
            val results = mutableListOf<TextLayoutResult>()
            node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
            val layout = results.single()
            assertFalse(layout.isLineEllipsized(layout.lineCount - 1), "$text is cut")
        }
    }

    @Test
    @Config(qualifiers = TABLET)
    fun `lying flat on a tablet, the name of a player at a short side is whole`() {
        show(named(3, turns = 1, "Christopher-James"), flat = true)
        assertNeverCut("Christopher-James")
    }

    @Test
    fun `lying flat on a phone, the name in the middle is whole`() {
        show(named(3, turns = 1, "Maximilian-Johann"), flat = true)
        assertNeverCut("Maximilian-Johann")
    }

    @Test
    // A tablet less its system bars, which leaves a side tile less than the screen's height says.
    @Config(qualifiers = "w1280dp-h740dp-land-hdpi")
    fun `lying flat, a long name is whole on a tile at a short side`() {
        val play = game(seats = 8, startIn = Phase.Strategy) {
            act { renameSeat(SeatId(3), "Christopher-James") }
            pick(1, 2, 3, 4, 5, 6, 7, 8)
            startActionPhase()
        }
        show(play, flat = true)
        assertNeverCut("Christopher-James")
    }

    @Test
    fun `lying flat on a phone with eight players, the name in the middle is whole`() {
        show(named(8, turns = 0, "Maximilian-Johann"), flat = true)
        assertNeverCut("Maximilian-Johann")
    }

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS)
    fun `on a phone on its side every card to play is named whole beside the clock`() {
        show(
            game(seats = 3, startIn = Phase.Strategy) {
                pick(1, 6, 7, 4, 2, 3)
                startActionPhase()
            },
            flat = false,
            timer = TimerRules.Default,
        )
        assertNeverCut("Play Leadership")
        assertNeverCut("Play Construction")
    }
}
