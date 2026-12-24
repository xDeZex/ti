package orrery.app.ui.timeline

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.captureRoboImage
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import orrery.app.PHONE
import orrery.app.SessionState
import orrery.app.StillTheme
import orrery.app.TABLET
import orrery.app.failAtEnd
import orrery.app.golden
import orrery.app.shoot
import orrery.app.ui.design.LocalBarActs
import orrery.app.ui.design.TopBar
import orrery.app.ui.design.Window
import orrery.game.clock.TimerRules
import orrery.game.clock.setTimer
import orrery.testkit.game

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = PHONE)
class SummarySectionTest {
    @get:Rule
    val compose = createComposeRule()

    private var shared: Bitmap? = null

    private lateinit var view: View

    private fun show(session: SessionState) = compose.setContent {
        view = LocalView.current
        val bar = LocalBarActs.current
        StillTheme {
            Window {
                Column {
                    TopBar("Timeline", null, actions = bar.acts)
                    SummarySection(session, onShare = { shared = it })
                }
            }
        }
    }

    /** Robolectric draws no frame on its own, and the picture to share is recorded as it is drawn. */
    private fun drawFrame() = compose.runOnIdle {
        val window = view.rootView
        window.draw(Canvas(Bitmap.createBitmap(window.width, window.height, Bitmap.Config.ARGB_8888)))
    }

    private fun says(description: String) = compose.onNodeWithContentDescription(description).assertExists()

    @Test
    fun `shows the winner, the standings, the rounds and the sources`() {
        show(summaryGame().session())
        compose.onNodeWithText("Ben wins").assertExists()
        says("1. Ben 8")
        says("2. Anna 6")
        says("Ben by round: 4, 6, 8")
        says("Ben: 8 points")
        says("Ben: Public objectives 1")
        says("Ben: Custodians 1")
        says("Ben: By hand 6")
    }

    @Test
    fun `the winner is the first text of the summary`() {
        show(summaryGame().session())

        fun texts(node: SemanticsNode): List<String> =
            node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } + node.children.flatMap(::texts)
        val summary = compose.onNodeWithTag(SUMMARY, useUnmergedTree = true).fetchSemanticsNode()

        assertEquals("Ben wins", texts(summary).first())
    }

    @Test
    fun `shows the time each seat and phase took`() {
        val play = game(seats = 3) {
            now += 89_000
            endTurn()
        }
        show(play.session())
        compose.onNodeWithText("Round 1, still playing").assertExists()
        says("Anna took 1 min 30 s")
        compose.onNodeWithText("Action phase: 1 min 30 s").assertExists()
        // One round is all the time there is, which the phases say already.
        compose.onNodeWithText("Round 1:", substring = true).assertDoesNotExist()
        compose.onNodeWithText("on average", substring = true).assertDoesNotExist()
    }

    @Test
    fun `shows the time of each round, and that the one in play goes on`() {
        val play = game(seats = 3) {
            now += 89_000
            everyonePasses()
            nextRound()
            startActionPhase()
            now += 59_000
            endTurn()
        }
        show(play.session())
        compose.onNodeWithText("Round 1: 1 min 33 s").assertExists()
        compose.onNodeWithText("Round 2 so far: 1 min 1 s").assertExists()
    }

    @Test
    fun `no round of a finished game goes on`() {
        show(summaryGame().session())
        compose.onNodeWithText("Round 3: ", substring = true).assertExists()
        compose.onNodeWithText("so far", substring = true).assertDoesNotExist()
    }

    @Test
    fun `tells what a turn timer saw, and nothing of one where there was none`() {
        val play = game(seats = 3) {
            act { setTimer(TimerRules.Default.copy(bank = 60_000)) }
            now += 7 * 60_000 - 1_000
            endTurn()
            now += 59_000
            endTurn()
        }
        show(play.session())
        compose.onNodeWithText("1 turn, 7 min 0 s on average, longest 7 min 0 s").assertExists()
        compose.onNodeWithText("1 min 0 s from the bank, 1 min 0 s over").assertExists()
        compose.onNodeWithText("1 turn, 1 min 0 s on average, longest 1 min 0 s").assertExists()
    }

    @Test
    fun `sharing hands over a picture`() {
        show(summaryGame().session())
        drawFrame()
        compose.shoot("summary-share-page")
        compose.onNodeWithText("Share as image").performClick()
        compose.waitUntil { shared != null }
        assertTrue(shared!!.height > shared!!.width)
        failAtEnd { shared!!.captureRoboImage(golden("summary-shared")) }
    }

    @Test
    @Config(qualifiers = TABLET)
    fun `the picture shared from a tablet holds both columns to the end`() {
        show(summaryGame().session())
        drawFrame()
        compose.onNodeWithText("Share as image").performClick()
        compose.waitUntil { shared != null }

        val whole = compose.onNodeWithTag(SUMMARY).fetchSemanticsNode().size
        assertEquals(whole.width to whole.height, shared!!.width to shared!!.height)
        failAtEnd { shared!!.captureRoboImage(golden("summary-shared-tablet")) }
    }
}
