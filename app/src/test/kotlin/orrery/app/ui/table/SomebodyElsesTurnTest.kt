package orrery.app.ui.table

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import orrery.app.Claims
import orrery.app.Device
import orrery.app.FakeSharing
import orrery.app.LARGEST_TEXT
import orrery.app.LONG_NAMES
import orrery.app.PHONE
import orrery.app.SMALL_PHONE
import orrery.app.SMALL_PHONE_SIDEWAYS
import orrery.app.Screen
import orrery.app.SharingState
import orrery.app.Shell
import orrery.game.SeatId
import orrery.game.round.Phase
import orrery.game.setup.renameSeat
import orrery.store.TableLook
import orrery.testkit.Script
import orrery.testkit.game

/** The name on "Pass for" and "End turn" is what keeps a player from passing for the wrong one, so it must be read. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE) // Measures the text for real.
@Config(qualifiers = PHONE)
class SomebodyElsesTurnTest {
    @get:Rule
    val compose = createComposeRule()

    /** [turns] turns into the action phase, on the device of the last seat. */
    private fun show(play: Script, turns: Int, flat: Boolean) {
        repeat(turns) { play.endTurn() }
        val app = Device().start(play, Screen.Table)
        app.chooseTable(TableLook(flat = flat))
        val mine = Claims(mine = setOf(play.state.setup.seats.last().id))
        compose.setContent { Shell(app, sharing = FakeSharing(SharingState.Following(connected = true), mine)) }
    }

    /** What the button that says [text] shows of it, as far as the eye can tell. */
    private fun shown(text: String): String {
        val results = mutableListOf<TextLayoutResult>()
        compose.onNode(hasText(text) or hasContentDescription(text), useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        val layout = results.single()
        assertTrue(layout.multiParagraph.height <= layout.size.height + 1, "$text is cut")
        return (0 until layout.lineCount).joinToString(" ") {
            layout.layoutInput.text.text.substring(layout.getLineStart(it), layout.getLineEnd(it, visibleEnd = true))
        }
    }

    private fun assertSaysWhose(name: String, least: String = name) {
        val pass = shown("Pass for $name")
        assertTrue("Pass for" in pass && least in pass, pass)
        val end = shown("End $name's turn")
        assertTrue("End" in end && "turn" in end && least in end, end)
    }

    private fun dealt(seats: Int, names: List<String>? = null) = game(seats, startIn = Phase.Strategy) {
        pick(*(1..if (seats <= 4) seats * 2 else seats).toList().toIntArray())
        startActionPhase()
        names?.forEachIndexed { at, name -> if (at < seats) act { renameSeat(SeatId(at), name) } }
    }

    @Test
    fun `a flat phone with three to an edge says whose turn is passed or ended`() {
        show(dealt(seats = 8), turns = 1, flat = true)
        assertSaysWhose("Ben")
    }

    @Test
    fun `also of one with a longer name on the other edge`() {
        show(dealt(seats = 8), turns = 6, flat = true)
        assertSaysWhose("Greta")
    }

    @Test
    fun `a long name is cut at its end, not the act`() {
        show(dealt(seats = 8, LONG_NAMES), turns = 2, flat = true)
        assertSaysWhose(LONG_NAMES[2], least = "Bartholom")
    }

    @Test
    @Config(qualifiers = PHONE, fontScale = 1.3f)
    fun `with larger text too`() {
        show(dealt(seats = 7, LONG_NAMES), turns = 2, flat = true)
        assertSaysWhose(LONG_NAMES[2], least = "Bartholo")
    }

    @Test
    @Config(qualifiers = SMALL_PHONE, fontScale = LARGEST_TEXT)
    fun `standing with the largest text`() {
        show(dealt(seats = 3, LONG_NAMES), turns = 1, flat = false)
        assertSaysWhose(LONG_NAMES[1], least = "Maximilia")
    }

    @Test
    @Config(qualifiers = SMALL_PHONE_SIDEWAYS)
    fun `on its side beside two cards to play`() {
        show(dealt(seats = 3), turns = 1, flat = false)
        assertSaysWhose("Ben")
    }

    @Test
    @Config(qualifiers = SMALL_PHONE_SIDEWAYS)
    fun `on its side a long name keeps its start`() {
        show(dealt(seats = 3, LONG_NAMES), turns = 1, flat = false)
        assertSaysWhose(LONG_NAMES[1], least = "Maxim")
    }
}
