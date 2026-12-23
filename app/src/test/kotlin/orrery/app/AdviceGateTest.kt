package orrery.app

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import orrery.game.event.TurnEnded
import orrery.game.log.Advice
import orrery.game.round.activeSeat
import orrery.game.round.endTurn
import orrery.game.score.adjustPoints
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.game

private const val REASON = "Not so fast."

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class AdviceGateTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val device = Device()
    private var app = device.start(game(seats = 3))
    private var screen by mutableStateOf<Screen.InGame>(Screen.Now)

    private val acts get() = app.session.state.value!!.log.liveActs.size
    private val active get() = app.session.state.value!!.game.activeSeat()

    /** Ending a turn is advised against, a point is not. */
    private fun show() = compose.setContent {
        AdviceGate(
            app.session,
            screen,
            advice = { _, _, events ->
                if (events.any { it is TurnEnded }) listOf(Advice("test", REASON)) else emptyList()
            },
        ) { act ->
            Column {
                Button({ act { endTurn() } }) { Text("End") }
                Button({ act { adjustPoints(ANNA, 1) } }) { Text("Point") }
                // Both before the screen is drawn again, as two quick taps would be.
                Button({
                    act { adjustPoints(ANNA, 1) }
                    act { endTurn() }
                }) { Text("Both") }
            }
        }
    }

    private fun sheetIsGone() = compose.onNodeWithText(REASON).assertDoesNotExist()

    @Test
    fun `an act nothing speaks against is done at once`() {
        show()
        compose.tapAsShown("Point")
        sheetIsGone()
        assertEquals(2, acts)
    }

    @Test
    fun `an advised act waits and is done once by Anyway`() {
        show()
        compose.tapAsShown("End")
        compose.onNodeWithText(REASON).assertIsDisplayed()
        assertEquals(1, acts)

        compose.tapAsShown("Anyway")
        sheetIsGone()
        assertEquals(2, acts)
        assertEquals(BEN, active)
    }

    @Test
    fun `Cancel drops a waiting act`() {
        show()
        compose.tapAsShown("End")
        compose.tapAsShown("Cancel")
        sheetIsGone()
        assertEquals(1, acts)
    }

    @Test
    fun `a tap beside the sheet cancels and reaches nothing under it`() {
        show()
        compose.tapAsShown("End")
        compose.tapAsShown("Point")
        sheetIsGone()
        assertEquals(1, acts)
    }

    @Test
    fun `the back gesture drops a waiting act`() {
        show()
        compose.tapAsShown("End")
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        sheetIsGone()
        assertEquals(1, acts)
    }

    @Test
    fun `a change of the game drops a waiting act`() {
        show()
        compose.tapAsShown("End")
        // Not by a tap: the scrim takes those.
        compose.runOnIdle { app.session.perform { adjustPoints(ANNA, 1) } }
        sheetIsGone()
        compose.runOnIdle { app.session.undo() }
        sheetIsGone()
        assertEquals(1, acts)
    }

    @Test
    fun `a change of the screen drops a waiting act for good`() {
        show()
        compose.tapAsShown("End")
        compose.runOnIdle { screen = Screen.Score }
        sheetIsGone()
        compose.runOnIdle { screen = Screen.Now }
        sheetIsGone()
        assertEquals(1, acts)
    }

    @Test
    fun `an act is judged on the game as it is now, not as it was drawn`() {
        show()
        compose.tapAsShown("Both")
        compose.onNodeWithText(REASON).assertIsDisplayed()
        compose.tapAsShown("Anyway")
        assertEquals(3, acts)
    }

    @Test
    fun `a game that cannot be changed asks nothing`() {
        device.damageOpenGame()
        app = device.start()
        show()
        compose.tapAsShown("End")
        sheetIsGone()
        assertEquals(ANNA, active)
    }
}
