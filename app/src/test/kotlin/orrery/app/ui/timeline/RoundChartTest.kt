package orrery.app.ui.timeline

import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import kotlin.math.abs
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import orrery.app.PHONE
import orrery.app.drawn
import orrery.app.ui.design.OrreryTheme
import orrery.app.ui.design.Window
import orrery.app.ui.design.shade
import orrery.game.PlayerColor
import orrery.game.log.RoundScores
import orrery.game.setup.defaultSeats

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = PHONE)
class RoundChartTest {
    @get:Rule
    val compose = createComposeRule()

    /** The share of the flattest stretch of a seat's line that is inked, between two of its marks. */
    private fun inked(color: PlayerColor): Float {
        val seat = defaultSeats(3).first().copy(color = color)
        val rounds = (1..3).map { RoundScores(it, mapOf(seat.id to 5)) }
        compose.setContent { OrreryTheme { Window { RoundChart(rounds, listOf(seat), 10) } } }
        compose.waitForIdle()
        val pixels = (compose.onNode(isRoot()).fetchSemanticsNode().root as RootForTest).drawn()
        val tint = color.shade(day = false)
        fun isInk(x: Int, y: Int) = pixels[x, y].let {
            abs(it.red - tint.red) + abs(it.green - tint.green) + abs(it.blue - tint.blue) < 0.3f
        }
        // Rounds 1 to 3 stand level; this stretch lies between the marks of the first two.
        val columns = (pixels.width * 0.4f).toInt()..(pixels.width * 0.5f).toInt()
        val chart = 0 until (200 * pixels.width / 411)
        return chart.maxOf { y -> columns.count { isInk(it, y) }.toFloat() / columns.count() }
    }

    @Test
    fun `a line is told from the others by its dashes, not only its colour`() {
        val share = inked(PlayerColor.Blue)

        assertTrue(share in 0.3f..0.9f, "inked $share")
    }
}
