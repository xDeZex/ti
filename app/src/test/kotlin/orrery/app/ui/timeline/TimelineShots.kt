package orrery.app.ui.timeline

import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
import orrery.store.Theme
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
    fun `an open act on phone`() = shootOpen("timeline-open-phone")

    @Test
    @Config(qualifiers = TABLET)
    fun `an open act on tablet`() = shootOpen("timeline-open-tablet")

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

    @Test
    @Config(qualifiers = PHONE)
    fun `by day on phone`() = shoot("timeline-day-phone", Theme.Day)

    @Test
    @Config(qualifiers = TABLET)
    fun `by day on tablet`() = shoot("timeline-day-tablet", Theme.Day)

    private fun shootCorrect(name: String) {
        show()
        compose.onNodeWithText("Correct").performClick()
        compose.shoot(name)
    }

    private fun show(theme: Theme? = null) {
        val play = game(seats = 6) {
            endTurn()
            everyonePasses()
            StatusStep.entries.forEach { step -> act { finishStep(step) } }
            finishStatus()
            points(ANNA, 3)
            points(BEN, 4)
        }
        val app = Device().start(play, Screen.Timeline)
        theme?.let(app::chooseTheme)
        compose.setContent { Shell(app) }
    }

    private fun shoot(name: String, theme: Theme? = null) {
        show(theme)
        compose.shoot(name)
    }

    /** The third act: any will do for a picture. */
    private fun open() {
        show()
        compose.onAllNodesWithTag(ACT)[2].performClick()
    }

    private fun shootOpen(name: String) {
        open()
        compose.shoot(name)
    }

    private fun shootPreview(name: String) {
        open()
        compose.onNodeWithContentDescription("Rewind to here: ", substring = true).performClick()
        compose.shoot(name, compose.onNode(isDialog()))
    }
}
