package orrery.app

import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import orrery.app.ui.now.NowScreen
import orrery.game.log.Advice
import orrery.testkit.game

private const val HELD_BACK = "Ben has not played their strategy card yet."

/** The sheet over Now. Nothing advises yet, so the advice is made up and Now is framed here as Nav does it. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AdviceGateShots {
    @get:Rule
    val compose = createComposeRule()

    @Test
    @Config(qualifiers = PHONE)
    fun phone() = shoot("advice-phone", scale = 0.5)

    @Test
    @Config(qualifiers = TABLET)
    fun tablet() = shoot("advice-tablet", scale = 1.0)

    /** Not [shoot] of the shell: what lies under the scrim is faint on purpose, so only the sheet's texts are judged. */
    private fun shoot(name: String, scale: Double) {
        val app = Device().start(game(seats = 6) { endTurn() }, Screen.Now)
        val session = app.session.state.value!!
        compose.setContent {
            StillTheme {
                AdviceGate(
                    app.session,
                    Screen.Now,
                    advice = { _, _ -> listOf(Advice("test", HELD_BACK)) },
                ) { act ->
                    GameFrame(session, Screen.Now, {}, {}, {}) { NowScreen(session.game, act, agenda = {}) }
                }
            }
        }
        compose.onNodeWithText("Pass").performClick()
        // The sheet is a window of its own, over the game that the picture does not hold.
        val window = compose.onNode(isDialog())
        val record = RoborazziOptions.RecordOptions(resizeScale = scale)
        failAtEnd { window.captureRoboImage(golden(name), roborazziOptions = RoborazziOptions(recordOptions = record)) }
        val sheet = listOf(HELD_BACK, "Cancel", "Anyway").map { "\"$it\"" }
        val faint = window.faintTexts().filter { fault -> sheet.any { it in fault } }
        assertEquals(emptyList(), window.smallTargets() + faint)
    }
}
