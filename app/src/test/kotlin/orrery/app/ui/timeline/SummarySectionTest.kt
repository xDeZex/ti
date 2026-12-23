package orrery.app.ui.timeline

import android.graphics.Bitmap
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.github.takahirom.roborazzi.captureRoboImage
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import orrery.app.PHONE
import orrery.app.SessionState
import orrery.app.shoot
import orrery.app.ui.design.OrreryTheme
import orrery.app.ui.design.ScrollingPane
import orrery.app.ui.design.Window
import orrery.testkit.game

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = PHONE)
class SummarySectionTest {
    @get:Rule
    val compose = createComposeRule()

    private var shared: Bitmap? = null

    private fun show(session: SessionState) = compose.setContent {
        OrreryTheme { Window { ScrollingPane { SummarySection(session, onShare = { shared = it }) } } }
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
    fun `shows the time each seat and phase took`() {
        val play = game(seats = 3) {
            now += 89_000
            endTurn()
        }
        show(play.session())
        compose.onNodeWithText("Round 1, still playing").assertExists()
        says("Anna took 1 min 30 s")
        compose.onNodeWithText("Action phase: 1 min 30 s").assertExists()
    }

    @Test
    fun `sharing hands over a picture`() {
        show(summaryGame().session())
        // Robolectric draws a frame only when one is captured, and the picture is recorded as it is drawn.
        compose.shoot("summary-share-page")
        compose.onNodeWithText("Share as image").performScrollTo().performClick()
        compose.waitUntil { shared != null }
        assertTrue(shared!!.height > shared!!.width)
        shared!!.captureRoboImage("build/outputs/roborazzi/summary-shared.png")
    }
}
