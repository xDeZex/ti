package orrery.app.ui.design

import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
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
import orrery.app.PHONE
import orrery.app.PHONE_SIDEWAYS
import orrery.app.TABLET
import orrery.app.against
import orrery.app.cover
import orrery.game.PlayerColor
import orrery.game.Seat
import orrery.game.SeatId
import orrery.game.log.Advice

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class DesignTest {
    @get:Rule
    val compose = createComposeRule()

    private fun show(content: @Composable () -> Unit) = compose.setContent { OrreryTheme { Window(content) } }

    private fun tap(text: String) = compose.onNodeWithText(text).performClick()

    private fun SemanticsNodeInteraction.bounds() = fetchSemanticsNode().boundsInRoot

    @Test
    fun `the stepper moves by one and stops at the ends of its range`() {
        var value by mutableIntStateOf(1)
        show { Stepper("Fleet", value, { value = it }, 0..2) }
        val plus = compose.onNodeWithContentDescription("Fleet plus 1")
        val minus = compose.onNodeWithContentDescription("Fleet minus 1")
        plus.performClick()
        assertEquals(2, value)
        plus.assertIsNotEnabled()
        minus.performClick()
        minus.performClick()
        assertEquals(0, value)
        minus.assertIsNotEnabled()
        plus.assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
    }

    @Test
    @Config(qualifiers = TABLET)
    fun `the keys grow on a tablet`() {
        show { Stepper("Fleet", 1, {}, 0..2) }
        compose.onNodeWithContentDescription("Fleet plus 1").assertWidthIsAtLeast(64.dp).assertHeightIsAtLeast(64.dp)
    }

    /** Upright and turned a quarter, as the middle of the table view nests it. */
    private fun expandedWays(): List<Boolean> {
        val ways = mutableMapOf<Int, Boolean>()
        show {
            Box(Modifier.fillMaxSize()) {
                for (turns in 0..1) {
                    Rotated(turns, Modifier.matchParentSize()) {
                        Window {
                            ways[turns] =
                                LocalExpanded.current
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
        return ways.toSortedMap().values.toList()
    }

    @Test
    fun `an upright phone is compact, also what is turned in it`() = assertEquals(listOf(false, false), expandedWays())

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS)
    fun `a phone on its side is wide but too low for two panes`() = assertEquals(listOf(false, false), expandedWays())

    @Test
    @Config(qualifiers = TABLET)
    fun `a tablet is expanded, but not what is turned in it`() = assertEquals(listOf(true, false), expandedWays())

    @Test
    fun `the number pad types, deletes and clears`() {
        var value by mutableIntStateOf(0)
        show { NumberPad(value, { value = it }) }
        tap("4")
        tap("0")
        tap("7")
        assertEquals(407, value)
        compose.onNodeWithContentDescription("Entered 407").assertIsDisplayed()
        tap("Delete")
        assertEquals(40, value)
        tap("9")
        tap("9")
        tap("9")
        assertEquals(4099, value)
        tap("Clear")
        assertEquals(0, value)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE) // Measures the text for real.
    fun `an undo label takes the width while there is nothing to redo`() {
        var redo by mutableStateOf<String?>(null)
        val undo = "Ben played Politics as a secondary"
        show { UndoBar(undo, redo, {}, {}) }
        val alone = compose.onNodeWithText("Undo: $undo").bounds().width
        val room = compose.onRoot().bounds().width
        assertTrue(alone > room / 2, "$alone of $room")
        redo = "Anna ended the action phase"
        compose.waitForIdle()
        assertTrue(compose.onNodeWithText("Undo: $undo").bounds().width <= room / 2)
        compose.onNodeWithText("Redo: $redo").assertIsDisplayed()
    }

    @Test
    fun `a page scrolls between the system bars, not under them`() {
        lateinit var view: View
        compose.setContent {
            view = LocalView.current
            OrreryTheme { Page { repeat(60) { QuietButton("Row $it", {}) } } }
        }
        compose.runOnIdle { view.cover(top = 100, bottom = 80) }
        val height = compose.onRoot().bounds().height
        for (row in listOf(30, 59, 0)) {
            compose.onNodeWithText("Row $row").performScrollTo()
            val seen = compose.onAllNodesWithText("Row", substring = true).fetchSemanticsNodes()
                .map { it.boundsInRoot }.filter { it.height > 0 }
            assertTrue(seen.minOf { it.top } >= 100 && seen.maxOf { it.bottom } <= height - 80, "$row: $seen")
        }
    }

    @Test
    fun `advice gives its reasons and both ways out`() {
        val taps = mutableListOf<String>()
        val advice = listOf(Advice("a", "Ben has passed."), Advice("b", "It is not the action phase."))
        show { AdviceSheet(advice, { taps += "anyway" }, { taps += "cancel" }) }
        advice.forEach { compose.onNodeWithText(it.text).assertIsDisplayed() }
        tap("Anyway")
        tap("Cancel")
        assertEquals(listOf("anyway", "cancel"), taps)
    }

    @Test
    fun `touch turns with what is rotated`() {
        var turns by mutableIntStateOf(0)
        var tapped by mutableStateOf("")
        show {
            Rotated(turns, Modifier.testTag("turned")) {
                Row {
                    QuietButton("First", { tapped = "First" })
                    QuietButton("Second", { tapped = "Second" })
                }
            }
        }
        val room = compose.onNodeWithTag("turned")
        val upright = room.bounds()
        for (turn in 0..3) {
            turns = turn
            compose.waitForIdle()
            val first = compose.onNodeWithText("First").bounds().center
            val second = compose.onNodeWithText("Second").bounds().center
            when (turn) {
                0 -> assertTrue(first.x < second.x)
                1 -> assertTrue(first.y < second.y)
                2 -> assertTrue(first.x > second.x)
                else -> assertTrue(first.y > second.y)
            }
            val bounds = room.bounds()
            assertEquals(if (turn % 2 == 0) upright.width else upright.height, bounds.width, "turn $turn")
            for (name in listOf("Second", "First")) {
                tap(name)
                assertEquals(name, tapped, "turn $turn")
            }
        }
    }

    @Test
    fun `the ring says whose turn it is`() {
        val seats = listOf(Seat(SeatId(0), "Anna", PlayerColor.Red), Seat(SeatId(1), "Ben", PlayerColor.Black))
        show { InitiativeRing(seats, SeatId(1), SeatId(0), emptySet()) }
        compose.onNodeWithContentDescription("Ben's turn, then Anna").assertIsDisplayed()
    }

    @Test
    fun `every player colour can be read as text on both themes`() {
        val grounds = mapOf(
            false to listOf(Color(0xFF0E1116), Color(0xFF1A2029)),
            true to listOf(Color(0xFFF4F0E6), Color(0xFFFFFFFF)),
        )
        for ((day, surfaces) in grounds) {
            for (surface in surfaces) {
                for (player in PlayerColor.entries) {
                    val pair = listOf(player.shade(day).luminance(), surface.luminance()).sorted()
                    val contrast = (pair[1] + 0.05f) / (pair[0] + 0.05f)
                    assertTrue(contrast >= 4.5f, "$player day=$day: $contrast")
                }
            }
        }
    }

    @Test
    fun `every player's mark stands out 3 to 1 on every ground, by night and by day`() {
        val faint = mutableListOf<String>()
        compose.setContent {
            for (day in listOf(false, true)) {
                OrreryTheme(day) {
                    val colors = MaterialTheme.colorScheme
                    val grounds = listOf(colors.background, colors.surfaceContainer, colors.surfaceContainerHighest)
                    for (color in PlayerColor.entries) {
                        val ratio = grounds.minOf { color.shade(day).against(it) }
                        if (ratio < 3) faint += "$color, day $day: $ratio"
                    }
                }
            }
        }
        compose.runOnIdle { assertEquals(emptyList(), faint) }
    }
}
