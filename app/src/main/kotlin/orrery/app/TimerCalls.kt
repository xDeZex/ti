package orrery.app

import android.media.AudioManager
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.compose.LifecycleStartEffect
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import orrery.app.ui.design.untilNextSecond
import orrery.game.clock.countdown

/** How far the time may be set back and the moment already reached still hold. */
private const val SET_BACK = 5_000L

/**
 * Calls out what the turn timer passes while the game is in sight, and tells [StayAwake] while it counts down. It looks
 * afresh whenever the game changes or comes back into sight, so only time passing in front of the players makes a
 * signal. [ahead] is how far the game's time is ahead of the device's: when that is found out, or found to be another,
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

    fun now(): Long = app.clock.now().let { now ->
        reached.updateAndGet { if (now in it - SET_BACK..it) it else now }
    }
    LifecycleStartEffect(game, timed) {
        var shift = ahead()
        var looked = now()
        var before = if (timed) game.countdown(looked) else null

        fun counting() = !game.clock.paused && (before?.left ?: 0) > 0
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
                signaller.signal(game, before, after)?.let {
                    signaller.call(it)
                    awake.touched()
                }
                before = after
                awake.counting = counting()
            }
        }
        onStopOrDispose { watch.cancel() }
    }
    // The volume keys set the signals' stream also while nothing sounds.
    val activity = LocalActivity.current
    DisposableEffect(activity, timed) {
        if (timed) activity?.volumeControlStream = AudioManager.STREAM_MUSIC
        onDispose { if (timed) activity?.volumeControlStream = AudioManager.USE_DEFAULT_STREAM_TYPE }
    }
}
