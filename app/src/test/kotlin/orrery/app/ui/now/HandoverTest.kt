package orrery.app.ui.now

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import orrery.app.PHONE
import orrery.app.ui.design.LocalTheirs
import orrery.app.ui.design.OrreryTheme
import orrery.app.ui.design.Window
import orrery.game.event.GameEvent
import orrery.game.event.TurnEnded
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.CLEO
import orrery.testkit.Script
import orrery.testkit.game

/** A game that goes on as it is played, and what the screen has sent for it. */
private class Played(private val play: Script = game(seats = 3)) {
    private var state by mutableStateOf(play.state)
    private var theirs by mutableStateOf(false)
    val sent = mutableListOf<GameEvent>()
    var ticks = 0
        private set

    private val haptics = object : HapticFeedback {
        override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
            ticks++
        }
    }

    /** What another device does in the same game. */
    fun elsewhere(act: Script.() -> Unit) {
        play.act()
        state = play.state
        theirs = true
        Snapshot.sendApplyNotifications() // No frame of its own does that while the clock stands.
    }

    fun showIn(compose: ComposeContentTestRule) = compose.setContent {
        CompositionLocalProvider(LocalHapticFeedback provides haptics, LocalTheirs provides theirs) {
            OrreryTheme {
                Window {
                    NowScreen(
                        state,
                        { command ->
                            sent += state.command()
                            play.act(command)
                            state = play.state
                            theirs = false
                        },
                        agenda = {},
                    )
                }
            }
        }
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class HandoverTest {
    @get:Rule
    val compose = createComposeRule()

    private val played = Played()

    private fun endTurn() = compose.onNodeWithText("End turn").performClick()

    @Test
    fun `a second tap while the turn moves on ends nobody's turn`() {
        played.showIn(compose)
        compose.mainClock.autoAdvance = false
        endTurn()
        compose.mainClock.advanceTimeBy(50)
        compose.onNodeWithText("Next: Cleo").assertExists()
        // The motion takes 200 ms, an unsure finger longer.
        repeat(2) {
            endTurn()
            compose.mainClock.advanceTimeBy(200)
            assertEquals(listOf<GameEvent>(TurnEnded(ANNA)), played.sent)
        }

        compose.mainClock.advanceTimeBy(150)
        endTurn()
        compose.mainClock.advanceTimeBy(50)
        assertEquals(listOf<GameEvent>(TurnEnded(ANNA), TurnEnded(BEN)), played.sent)
    }

    @Test
    fun `two devices that end the same turn end one`() {
        played.showIn(compose)
        compose.mainClock.autoAdvance = false
        played.elsewhere { endTurn() }
        compose.mainClock.advanceTimeBy(50)
        compose.onNodeWithText("Next: Cleo").assertExists()
        compose.mainClock.advanceTimeBy(750)
        endTurn()
        compose.mainClock.advanceTimeBy(50)
        assertEquals(emptyList(), played.sent)

        compose.mainClock.advanceTimeBy(300)
        endTurn()
        compose.mainClock.advanceTimeBy(50)
        assertEquals(listOf<GameEvent>(TurnEnded(BEN)), played.sent)
    }

    @Test
    fun `a second tap does not end the next turn of a seat that is alone in the round`() {
        val alone = Played(game(seats = 3) { repeat(2) { pass() } })
        alone.showIn(compose)
        compose.mainClock.autoAdvance = false
        endTurn()
        compose.mainClock.advanceTimeBy(50)
        endTurn()
        compose.mainClock.advanceTimeBy(50)
        assertEquals(listOf<GameEvent>(TurnEnded(CLEO)), alone.sent)
    }

    @Test
    fun `End turn and Pass are felt`() {
        played.showIn(compose)
        endTurn()
        assertEquals(1, played.ticks)
        compose.onNodeWithText("Pass").performClick()
        assertEquals(2, played.ticks)
    }
}

/** With the system's animations off. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class HandoverWithoutMotionTest {
    @get:Rule
    val compose = createComposeRule(
        object : MotionDurationScale {
            override val scaleFactor = 0f
        },
    )

    @Test
    fun `the next name is there at once, and a finger is no quicker for it`() {
        val played = Played()
        played.showIn(compose)
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("End turn").performClick()
        compose.mainClock.advanceTimeByFrame()
        compose.onNodeWithText("Next: Cleo").assertExists()
        compose.mainClock.advanceTimeBy(300)
        compose.onNodeWithText("End turn").performClick()
        compose.mainClock.advanceTimeByFrame()
        assertEquals(listOf<GameEvent>(TurnEnded(ANNA)), played.sent)
        compose.mainClock.advanceTimeBy(250)
        compose.onNodeWithText("End turn").performClick()
        compose.mainClock.advanceTimeByFrame()
        assertEquals(listOf<GameEvent>(TurnEnded(ANNA), TurnEnded(BEN)), played.sent)
    }
}
