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
import androidx.lifecycle.compose.LifecycleStartEffect
import orrery.app.SessionState
import orrery.app.ui.design.PrimaryButton
import orrery.app.ui.design.SecondaryButton
import orrery.app.ui.design.grouped
import orrery.app.wakesOnTouch
import orrery.game.clock.AWAY_AFTER
import orrery.game.clock.leaveOutAway
import orrery.game.clock.timeSinceLastAct
import orrery.game.log.Command
import orrery.store.Clock

/**
 * Asks whether the time away counts when a game comes back after a long while: the app was closed or behind another
 * one. A long turn with the game in sight is no time away, however long nobody taps.
 */
@Composable
fun AwayPrompt(session: SessionState, clock: Clock, onAct: (Command) -> Unit) {
    val current by rememberUpdatedState(session)
    var leftAt by remember { mutableStateOf<Long?>(null) }
    var away by rememberSaveable { mutableLongStateOf(0) }
    LifecycleStartEffect(Unit) {
        val now = clock.now()
        // The latest record and not the latest live act: an undo is a tap, too.
        val since = maxOf(leftAt ?: 0, current.log.records.last().at)
        val gap = minOf(now - since, current.game.timeSinceLastAct(now))
        if (gap >= AWAY_AFTER && !current.readOnly) away = gap
        onStopOrDispose { leftAt = clock.now() }
    }
    if (away == 0L) return
    // The clocks count it anyway, so there is nothing to write down.
    val countIt = { away = 0 }
    val leaveItOut = {
        val millis = away
        away = 0
        onAct { leaveOutAway(millis) }
    }
    AlertDialog(
        onDismissRequest = countIt,
        modifier = Modifier.wakesOnTouch().grouped(),
        title = { Text("Away for ${spell(away)}. Count that time?") },
        confirmButton = { PrimaryButton("Leave it out", leaveItOut) },
        dismissButton = { SecondaryButton("Count it", countIt) },
    )
}
