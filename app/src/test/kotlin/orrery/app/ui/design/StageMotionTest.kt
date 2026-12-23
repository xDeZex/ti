package orrery.app.ui.design

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import orrery.app.PHONE
import orrery.app.drawn
import orrery.game.PlayerColor
import orrery.game.Seat
import orrery.game.SeatId

/** What moves on the stage when the evening does, and what is read out. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = PHONE)
class StageMotionTest {
    @get:Rule
    val compose = createComposeRule()

    private var ink = Color.Unspecified

    /** Where the line under the current phase begins: nothing else on the bar has as long a run of its colour. */
    private fun marker(): Int {
        val pixels = (compose.onRoot().fetchSemanticsNode().root as RootForTest).drawn()
        var longest = 0
        var start = 0
        for (y in 0 until pixels.height) {
            var run = 0
            for (x in 0 until pixels.width) {
                run = if (pixels[x, y] == ink) run + 1 else 0
                if (run > longest) {
                    longest = run
                    start = x - run + 1
                }
            }
        }
        return start
    }

    @Test
    fun `the marker moves to the next phase within the time of a handover`() {
        var current by mutableIntStateOf(0)
        compose.setContent {
            OrreryTheme {
                ink = MaterialTheme.colorScheme.onSurface
                StageBar(2, listOf("Strategy", "Action", "Status"), current)
            }
        }
        compose.waitForIdle()
        val first = marker()
        compose.mainClock.autoAdvance = false
        current = 1
        Snapshot.sendApplyNotifications() // No frame of its own does that while the clock stands.
        compose.mainClock.advanceTimeBy(HANDOVER_MILLIS / 2L)
        val between = marker()
        compose.mainClock.advanceTimeBy(HANDOVER_MILLIS.toLong())
        val second = marker()
        assertTrue(between in first + 1 until second, "$first, $between, $second")
        compose.mainClock.advanceTimeBy(HANDOVER_MILLIS.toLong())
        assertEquals(second, marker())
    }

    @Test
    fun `whose turn it is is read out when it changes`() {
        compose.setContent {
            OrreryTheme { StageHead(Seat(SeatId(0), "Anna", PlayerColor.Red), support = null, next = null) }
        }
        compose.onNodeWithText("Anna")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
    }
}
