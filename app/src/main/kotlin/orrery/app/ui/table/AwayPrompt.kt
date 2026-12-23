package orrery.app.ui.table

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import orrery.app.SessionState
import orrery.app.ui.design.PrimaryButton
import orrery.app.ui.design.SecondaryButton
import orrery.app.ui.design.grouped
import orrery.app.wakesOnTouch
import orrery.game.GameId
import orrery.game.clock.AWAY_AFTER
import orrery.game.clock.leaveOutAway
import orrery.game.clock.timeSinceLastAct
import orrery.game.log.Command
import orrery.store.Clock

/**
 * Asks whether the time away counts when a game comes back after a long while: the app was closed or behind another
 * one. A long turn with the game in sight is no time away, however long nobody taps.
 * With a turn timer the moment the app left is also written down with [keepLeft], for [keptLeft] to find after Android
 * has killed the app. It stays until the question is answered, or until there is none: [forgetLeft].
 *
 * @param ask false where this device going out of sight does not mean that the table is away
 */
@Composable
fun AwayPrompt(
    session: SessionState,
    clock: Clock,
    onAct: (Command) -> Unit,
    keepLeft: (GameId, Long) -> Unit,
    keptLeft: (GameId) -> Long?,
    forgetLeft: (GameId) -> Unit,
    ask: Boolean = true,
) {
    val current by rememberUpdatedState(session)
    val asks by rememberUpdatedState(ask)
    var leftAt by remember { mutableStateOf<Long?>(null) }
    var away by rememberSaveable { mutableLongStateOf(0) }
    var askedAt by rememberSaveable { mutableLongStateOf(0) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LifecycleStartEffect(Unit) {
        val now = clock.now()
        // The latest record and not the latest live act: an undo is a tap, too.
        val timed = current.game.clock.timer.rules != null
        val kept = if (timed) keptLeft(current.id) else null
        val since = maxOf(leftAt ?: 0, kept ?: 0, current.log.records.last().at)
        val gap = minOf(now - since, current.game.timeSinceLastAct(now))
        if (gap >= AWAY_AFTER && !current.readOnly && asks) {
            away = gap
            askedAt = current.game.clock.lastAt ?: 0
        }
        if (timed && away == 0L) forgetLeft(current.id)
        onStopOrDispose {
            val timedNow = current.game.clock.timer.rules != null
            // With a timer an open question keeps its moment: leaving again does not answer it.
            val open = timedNow && away != 0L
            val left = clock.now()
            if (!open) leftAt = left
            // Disposed while still in sight, the players went elsewhere in the app: that is measured from the last tap.
            val hidden = !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
            if (timedNow && hidden && !open) keepLeft(current.id, left)
        }
    }
    if (away == 0L || !ask) return
    val answered = {
        away = 0
        if (current.game.clock.timer.rules != null) forgetLeft(current.id)
    }
    // The clocks count it anyway, so there is nothing to write down.
    val countIt = { answered() }
    val leaveItOut = {
        val millis = away
        val asked = askedAt
        answered()
        onAct { leaveOutAway(millis, asked) }
    }
    AlertDialog(
        onDismissRequest = countIt,
        modifier = Modifier.wakesOnTouch().grouped(),
        title = { Text("Away for ${spell(away)}. Count that time?") },
        confirmButton = { PrimaryButton("Leave it out", leaveItOut) },
        dismissButton = { SecondaryButton("Count it", countIt) },
    )
}
