package orrery.app

import android.media.AudioManager
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleStartEffect
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import orrery.app.ui.design.untilNextSecond
import orrery.game.GameId
import orrery.game.clock.Countdown
import orrery.game.clock.TimerSignal
import orrery.game.clock.countdown
import orrery.game.log.GameState

/** How far the time may be set back and the moment already reached still hold. */
private const val SET_BACK = 5_000L

/** What the turn timer had when the game went out of sight: [before], looked at as [looked] and with that [shift]. */
private class LeftAt(val id: GameId, val game: GameState, val looked: Long, val shift: Long, val before: Countdown?) {
    /** The countdown to go on from in [now], whose time is ahead by [ahead]. Another decision began in between. */
    fun before(now: GameState, ahead: Long): Countdown? {
        val moved = ahead - shift
        val then = if (abs(moved) > SET_BACK) game.countdown(looked + moved) else before
        val since = now.countdown(now.clock.since ?: return then)
        return if (then?.decision == since?.decision) then else since
    }
}

/**
 * Calls out what the turn timer passes while the game is in sight, and tells [StayAwake] while it counts down. It looks
 * afresh whenever the game changes. Of what passed out of sight only a limit is called, once and on return: that
 * somebody's time is over holds still, a warning of it does not. [ahead] is how far the game's time is ahead of the device's: when that is found out, or found to be another,
 * no time has passed.
 */
@Composable
internal fun TimerCalls(
    session: SessionState,
    app: AppState,
    signaller: TimerSignaller,
    ahead: () -> Long = { app.sharing.offset },
) {
    val game = session.game
    val timed = !session.readOnly && game.clock.timer.rules != null
    val awake = LocalAwake.current
    val scope = rememberCoroutineScope()
    // The latest moment looked at, kept from one state of the game to the next: a time corrected by a little does not
    // go back past it, so nothing is crossed twice.
    val reached = remember { AtomicLong() }
    val left = remember { AtomicReference<LeftAt?>() }

    fun now(): Long = app.clock.now().let { now ->
        reached.updateAndGet { if (now in it - SET_BACK..it) it else now }
    }
    LifecycleStartEffect(game, timed) {
        var shift = ahead()
        var looked = now()
        var before = if (timed) game.countdown(looked) else null

        fun counting() = !game.clock.paused && (before?.left ?: 0) > 0

        fun call(signal: TimerSignal) {
            signaller.call(signal)
            awake.touched()
        }
        val away = left.getAndSet(null)?.takeIf { it.id == session.id }
        if (away != null && !game.clock.paused) signaller.missed(game, away.before(game, shift), before)?.let(::call)
        awake.counting = counting()
        val watch = scope.launch {
            // Also with nothing left to count: a time that is corrected can bring some back.
            while (!game.clock.paused) {
                delay(before?.untilNextSecond() ?: break)
                val moved = ahead() - shift
                if (abs(moved) > SET_BACK) before = game.countdown(looked + moved)
                shift += moved
                looked = now()
                val after = game.countdown(looked)
                signaller.signal(game, before, after)?.let(::call)
                before = after
                awake.counting = counting()
            }
        }
        onStopOrDispose {
            watch.cancel()
            // Not where the game has only changed.
            val isLeft = !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
            if (isLeft) left.compareAndSet(null, LeftAt(session.id, game, looked, shift, before))
        }
    }
    // The volume keys set the signals' stream also while nothing sounds.
    val activity = LocalActivity.current
    DisposableEffect(activity, timed) {
        if (timed) activity?.volumeControlStream = AudioManager.STREAM_MUSIC
        onDispose { if (timed) activity?.volumeControlStream = AudioManager.USE_DEFAULT_STREAM_TYPE }
    }
}
