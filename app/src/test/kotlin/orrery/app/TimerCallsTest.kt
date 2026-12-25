package orrery.app

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import orrery.app.ui.timer.following
import orrery.app.ui.timer.timed
import orrery.game.SeatId
import orrery.game.clock.Countdown
import orrery.game.clock.TimerRules
import orrery.game.clock.TimerSignal
import orrery.game.clock.countdown
import orrery.game.clock.pauseClock
import orrery.game.clock.setTimer
import orrery.game.event.ClockPaused
import orrery.game.event.ClockResumed
import orrery.game.log.Command
import orrery.game.round.answerSecondary
import orrery.game.round.endTurn
import orrery.game.score.adjustPoints
import orrery.store.TimerSignals
import orrery.testkit.BEN
import orrery.testkit.CLEO
import orrery.testkit.Script
import orrery.testkit.game

private const val SECOND = 1_000L
private const val MINUTE = 60_000L

/** What the turn timer calls out, and what it asks about time away. Five minutes a turn, ten in the bank. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class TimerCallsTest {
    @get:Rule
    val compose = createComposeRule()

    private val device = Device()
    private val sight = Backgrounding()

    /** The process whose screen is shown; null while there is none. */
    private var shown by mutableStateOf<AppState?>(null)

    private fun show(app: AppState) {
        shown = app
        compose.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides sight) { shown?.let { key(it) { Shell(it) } } }
        }
    }

    private fun play(rules: TimerRules? = TimerRules.Default, screen: Screen.InGame = Screen.Now): AppState {
        val script = game(seats = 3) { if (rules != null) act { setTimer(rules) } }
        return device.start(script, screen).also(::show)
    }

    private fun pass(millis: Long) {
        device.clock.time += millis
        compose.mainClock.advanceTimeBy(millis.coerceAtMost(2 * SECOND))
        compose.waitForIdle()
    }

    private fun leave() = compose.runOnIdle { sight.leave() }

    private fun comeBack() {
        compose.runOnIdle { sight.comeBack() }
        compose.waitForIdle()
    }

    /** Android takes the process while it is out of sight; a new one shows the game again. */
    private fun killed(after: Long): AppState {
        compose.runOnIdle { shown = null }
        compose.waitForIdle()
        device.clock.time += after
        val app = device.start()
        compose.runOnIdle {
            shown = app
            sight.comeBack()
        }
        compose.waitForIdle()
        return app
    }

    private fun countdown(app: AppState): Countdown =
        checkNotNull(app.session.state.value!!.game.countdown(device.clock.time))

    private fun asked() = compose.onAllNodesWithText("Count that time", substring = true)

    @Test
    fun `each signal comes once, as its time passes`() {
        play()
        pass(4 * MINUTE + 29 * SECOND)
        assertEquals(emptyList(), device.alarm.signals)
        pass(SECOND)
        assertEquals(listOf(TimerSignal.Nearly), device.alarm.signals)
        pass(30 * SECOND)
        pass(9 * MINUTE)
        pass(MINUTE)
        val all = TimerSignal.entries
        assertEquals(all, device.alarm.signals)
        pass(10 * MINUTE)
        assertEquals(all, device.alarm.signals)
    }

    @Test
    fun `the table view calls too, the way the device is set`() {
        val app = play(screen = Screen.Table)
        app.chooseTimerSignals(TimerSignals(sound = false))
        pass(5 * MINUTE)
        assertEquals(listOf(TimerSignal.Over to TimerSignals(sound = false)), device.alarm.calls)
    }

    @Test
    fun `a limit that passed out of sight calls once on return`() {
        val app = play()
        leave()
        pass(11 * MINUTE)
        assertEquals(emptyList(), device.alarm.signals)
        comeBack()
        assertEquals(listOf(TimerSignal.Over), device.alarm.signals)
        compose.onNodeWithText("Count it").performClick()
        pass(SECOND)
        assertEquals(4 * MINUTE - SECOND, countdown(app).bank)
        leave()
        pass(SECOND)
        comeBack()
        assertEquals(listOf(TimerSignal.Over), device.alarm.signals)
    }

    @Test
    fun `of several limits that passed out of sight the last calls`() {
        play()
        leave()
        pass(16 * MINUTE)
        comeBack()
        assertEquals(listOf(TimerSignal.BankEmpty), device.alarm.signals)
    }

    @Test
    fun `a warning that passed out of sight does not call`() {
        play()
        leave()
        pass(4 * MINUTE + 45 * SECOND)
        comeBack()
        pass(SECOND)
        assertEquals(emptyList(), device.alarm.signals)
    }

    @Test
    fun `the turn of somebody else that ran out meanwhile calls too`() {
        val app = play()
        leave()
        pass(MINUTE)
        // On another device, or from the notification: the game goes on behind the dark screen.
        compose.runOnIdle { app.session.perform { endTurn() } }
        pass(6 * MINUTE)
        comeBack()
        assertEquals(listOf(TimerSignal.Over), device.alarm.signals)
    }

    @Test
    fun `nothing on return where the game went on in time`() {
        val app = play()
        leave()
        pass(6 * MINUTE)
        compose.runOnIdle { app.session.perform { endTurn() } }
        comeBack()
        assertEquals(emptyList(), device.alarm.signals)
    }

    @Test
    fun `no limit passes while the clock stands, also when it was stopped and went on out of sight`() {
        val app = play()
        leave()
        pass(MINUTE)
        // As the app itself stops the clock for a battle, and lets it go on.
        compose.runOnIdle { app.session.perform { listOf(ClockPaused, ClockPaused) } }
        pass(20 * MINUTE)
        comeBack()
        pass(SECOND)
        assertEquals(emptyList(), device.alarm.signals)
        leave()
        compose.runOnIdle { app.session.perform { listOf(ClockResumed, ClockResumed) } }
        pass(MINUTE)
        comeBack()
        assertEquals(emptyList(), device.alarm.signals)
        leave()
        pass(4 * MINUTE)
        comeBack()
        assertEquals(listOf(TimerSignal.Over), device.alarm.signals)
    }

    @Test
    fun `nothing on opening a game`() {
        play().also { compose.runOnIdle { shown = null } }
        device.clock.time += 20 * MINUTE
        compose.runOnIdle { shown = device.start() }
        pass(2 * SECOND)
        assertEquals(emptyList(), device.alarm.signals)
    }

    @Test
    fun `nothing while paused`() {
        val app = play()
        compose.runOnIdle { app.session.perform { pauseClock() } }
        pass(20 * MINUTE)
        assertEquals(emptyList(), device.alarm.signals)
    }

    @Test
    fun `nothing after undo, redo or other rules`() {
        val app = play()
        pass(4 * MINUTE + 50 * SECOND)
        device.alarm.calls.clear()
        compose.runOnIdle { app.session.perform { endTurn() } }
        pass(SECOND)
        compose.runOnIdle { app.session.undo() }
        pass(SECOND)
        compose.runOnIdle { app.session.redo() }
        pass(SECOND)
        compose.runOnIdle { app.session.undo() }
        compose.runOnIdle { app.session.perform { setTimer(TimerRules.Default.copy(turn = MINUTE)) } }
        pass(SECOND)
        assertEquals(emptyList(), device.alarm.signals)
    }

    @Test
    fun `a time set back a little makes no signal twice`() {
        val app = play()
        pass(4 * MINUTE + 30 * SECOND)
        device.clock.time -= SECOND
        pass(SECOND)
        device.clock.time -= SECOND
        // Another act, after which the countdowns are looked at afresh.
        compose.runOnIdle { app.session.perform { adjustPoints(BEN, 1) } }
        pass(2 * SECOND)
        assertEquals(listOf(TimerSignal.Nearly), device.alarm.signals)
    }

    @Test
    fun `a game without a timer calls nothing`() {
        play(rules = null)
        pass(30 * MINUTE)
        assertEquals(emptyList(), device.alarm.signals)
    }

    @Test
    fun `after a kill the countdown is right and the absence is measured from leaving`() {
        play()
        pass(9 * MINUTE)
        leave()
        val app = killed(after = 2 * MINUTE)
        // Eleven minutes since the last tap, two of them out of sight.
        asked().assertCountEquals(0)
        assertEquals(0 to 4 * MINUTE, countdown(app).let { it.allowance.toInt() to it.bank })
        compose.onNodeWithText("4:00").assertIsDisplayed()
    }

    @Test
    fun `leaving it out after a kill gives back exactly what went by`() {
        val first = play()
        pass(4 * MINUTE)
        val before = countdown(first)
        leave()
        val app = killed(after = 12 * MINUTE)
        compose.onNodeWithText("Away for 12 min. Count that time?").assertIsDisplayed()
        // The answer takes a while, which counts.
        device.clock.time += 20 * SECOND
        compose.onNodeWithText("Leave it out").performClick()

        val after = countdown(app)
        assertEquals(before.allowance - 20 * SECOND, after.allowance)
        assertEquals(before.bank, after.bank)
        assertEquals(after, countdown(device.start()))
    }

    @Test
    fun `a question left open is asked again, and an answered one is not`() {
        val first = play()
        pass(4 * MINUTE)
        val before = countdown(first)
        leave()
        killed(after = 12 * MINUTE)
        // Swiped away with the question open, and opened again soon.
        leave()
        killed(after = MINUTE)
        leave()
        pass(MINUTE)
        comeBack()
        val app = killed(after = MINUTE)
        compose.onNodeWithText("Away for 15 min. Count that time?").assertIsDisplayed()
        compose.onNodeWithText("Leave it out").performClick()
        assertEquals(before.bank to before.allowance, countdown(app).let { it.bank to it.allowance })

        leave()
        killed(after = MINUTE)
        asked().assertCountEquals(0)
    }

    @Test
    fun `an act that arrived meanwhile ends the absence`() {
        val app = play()
        leave()
        pass(10 * MINUTE)
        compose.runOnIdle { app.session.perform { adjustPoints(BEN, 1) } }
        pass(MINUTE)
        comeBack()
        asked().assertCountEquals(0)
    }

    @Test
    fun `without a timer the time away is measured from the last tap, as ever`() {
        play(rules = null)
        pass(9 * MINUTE)
        leave()
        killed(after = 2 * MINUTE)
        compose.onNodeWithText("Away for 11 min. Count that time?").assertIsDisplayed()
    }

    /** The phone of [mine], or the shared table when null, among several devices. */
    private fun shared(mine: SeatId? = null, script: Script = timed()): AppState {
        val app = device.start(script)
        shown = app
        val sharing = FakeSharing(HOSTING, Claims(mine = setOfNotNull(mine)))
        compose.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides sight) { Shell(app, sharing = sharing) }
        }
        return app
    }

    /** An act, and the screen that it leads to. */
    private fun act(app: AppState, command: Command) {
        compose.runOnIdle { app.session.perform(command) }
        compose.waitForIdle()
    }

    @Test
    fun `a phone calls only for who plays on it`() {
        val app = shared(BEN)
        pass(5 * MINUTE)
        assertEquals(emptyList(), device.alarm.signals)
        act(app) { endTurn() }
        pass(5 * MINUTE)
        assertEquals(listOf(TimerSignal.Over), device.alarm.signals)
    }

    @Test
    fun `the shared table calls for all`() {
        shared()
        pass(5 * MINUTE)
        assertEquals(listOf(TimerSignal.Over), device.alarm.signals)
    }

    @Test
    fun `a strategy card that is followed calls on the phones of those who have not answered`() {
        val app = shared(BEN, script = following())
        act(app) { answerSecondary(CLEO, used = true) }
        pass(MINUTE + 30 * SECOND)
        assertEquals(listOf(TimerSignal.Nearly), device.alarm.signals)
        compose.runOnIdle { app.session.undo() }
        act(app) { answerSecondary(BEN, used = true) }
        pass(MINUTE)
        assertEquals(listOf(TimerSignal.Nearly), device.alarm.signals)
    }

    @Test
    fun `what the whole table does calls on every phone`() {
        shared(BEN, script = timed { everyonePasses() })
        pass(5 * MINUTE)
        assertEquals(listOf(TimerSignal.Over), device.alarm.signals)
    }

    /** The time of the host became known, or known better. */
    @Test
    fun `a clock that is set to another device's calls nothing out by that`() {
        val app = device.start(timed())
        var ahead = 0L
        compose.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides sight) {
                val session by app.session.state.collectAsState()
                TimerCalls(session!!, app, TimerSignaller(app, MutableStateFlow(Claims())), ahead = { ahead })
            }
        }
        pass(SECOND)
        ahead = 14 * MINUTE + 30 * SECOND
        pass(ahead)
        assertEquals(emptyList(), device.alarm.signals)
        pass(30 * SECOND)
        assertEquals(listOf(TimerSignal.BankEmpty), device.alarm.signals)
    }

    @Test
    fun `a clock that was ahead by more than the time left still calls once it is put right`() {
        val app = device.start(timed())
        val fast = 20 * MINUTE
        var ahead = 0L
        device.clock.time += fast
        compose.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides sight) {
                val session by app.session.state.collectAsState()
                TimerCalls(session!!, app, TimerSignaller(app, MutableStateFlow(Claims())), ahead = { ahead })
            }
        }
        pass(SECOND)
        device.clock.time -= fast
        ahead = -fast
        pass(2 * SECOND)
        assertEquals(emptyList(), device.alarm.signals)
        pass(5 * MINUTE)
        assertEquals(listOf(TimerSignal.Over), device.alarm.signals)
    }

    private val calls = MutableStateFlow<Call?>(null)
    private var ticks = 0

    /** A phone on which only calls are felt beside the timer. */
    private fun felt(): AppState {
        val app = device.start(timed())
        val haptics = object : HapticFeedback {
            override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
                ticks++
            }
        }
        compose.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides sight, LocalHapticFeedback provides haptics) {
                val session by app.session.state.collectAsState()
                val signaller = remember { TimerSignaller(app, MutableStateFlow(Claims())) }
                TickOnCall(calls, signaller::takesOver)
                TimerCalls(session!!, app, signaller)
            }
        }
        compose.waitForIdle()
        return app
    }

    private fun call() {
        compose.runOnIdle { calls.value = Call("one", "Anna: your turn") }
        compose.waitForIdle()
    }

    @Test
    fun `a call with no signal near is felt at once`() {
        felt()
        call()
        assertEquals(1 to emptyList(), ticks to device.alarm.signals)
    }

    @Test
    fun `a call just before a signal is felt as the signal alone`() {
        felt()
        pass(4 * MINUTE + 29 * SECOND + 500)
        call()
        pass(SECOND)
        assertEquals(0 to listOf(TimerSignal.Nearly), ticks to device.alarm.signals)
    }

    @Test
    fun `a call just after a signal is felt as the signal alone`() {
        felt()
        pass(4 * MINUTE + 30 * SECOND)
        call()
        pass(SECOND)
        assertEquals(0 to listOf(TimerSignal.Nearly), ticks to device.alarm.signals)
    }

    @Test
    fun `a call is felt all the same when the signal after it does not come`() {
        val app = felt()
        pass(4 * MINUTE + 29 * SECOND + 500)
        call()
        act(app) { pauseClock() }
        pass(2 * SECOND)
        assertEquals(1 to emptyList(), ticks to device.alarm.signals)
    }

    @Test
    fun `a call is felt beside a signal that is only heard`() {
        val app = felt()
        app.chooseTimerSignals(TimerSignals(vibration = false))
        pass(4 * MINUTE + 29 * SECOND + 500)
        call()
        pass(SECOND)
        assertEquals(1 to listOf(TimerSignal.Nearly), ticks to device.alarm.signals)
    }

    @Test
    fun `without a timer, too, a second absence leaves the first one in question`() {
        play(rules = null)
        pass(MINUTE)
        leave()
        pass(12 * 60 * MINUTE)
        comeBack()
        compose.onNodeWithText("Away for 12 h 00. Count that time?").assertIsDisplayed()
        leave()
        pass(9 * 60 * MINUTE)
        comeBack()
        compose.onNodeWithText("Away for 21 h 00. Count that time?").assertIsDisplayed()
    }
}
