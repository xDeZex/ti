package orrery.app.ui.timeline

import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.captureRoboImage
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
import orrery.app.shoot
import orrery.game.round.StatusStep
import orrery.game.round.finishStep
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.game

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TimelineShots {
    @get:Rule
    val compose = createComposeRule()

    @Test
    @Config(qualifiers = PHONE)
    fun phone() = shoot("timeline-phone")

    @Test
    @Config(qualifiers = TABLET)
    fun tablet() = shoot("timeline-tablet")

    @Test
    @Config(qualifiers = PHONE)
    fun `rewind preview on phone`() = shootPreview("timeline-rewind-phone")

    @Test
    @Config(qualifiers = TABLET)
    fun `rewind preview on tablet`() = shootPreview("timeline-rewind-tablet")

    @Test
    @Config(qualifiers = PHONE)
    fun `corrections in the app on phone`() = shootCorrect("timeline-correct-phone")

    @Test
    @Config(qualifiers = TABLET)
    fun `corrections in the app on tablet`() = shootCorrect("timeline-correct-tablet")

    private fun shootCorrect(name: String) {
        show()
        compose.onNodeWithText("Correct").performClick()
        compose.shoot(name)
    }

    private fun show() {
        val play = game(seats = 6) {
            endTurn()
            everyonePasses()
            StatusStep.entries.forEach { step -> act { finishStep(step) } }
            finishStatus()
            points(ANNA, 3)
            points(BEN, 4)
        }
        val app = Device().start(play, Screen.Timeline)
        compose.setContent { Shell(app) }
    }

    private fun shoot(name: String) {
        show()
        compose.shoot(name)
    }

    private fun shootPreview(name: String) {
        show()
        // The third button down: any will do for a picture.
        compose.onAllNodesWithContentDescription("Rewind to here: ", substring = true)[2].performClick()
        compose.onNode(isDialog()).captureRoboImage("build/outputs/roborazzi/$name.png")
    }
}
