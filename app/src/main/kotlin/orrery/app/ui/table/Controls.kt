package orrery.app.ui.table

import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import orrery.app.lowBattery
import orrery.app.ui.design.tappable
import orrery.game.clock.pauseClock
import orrery.game.clock.phaseTime
import orrery.game.log.Command
import orrery.game.log.GameState
import orrery.game.score.isOver
import orrery.store.TableLook
import orrery.store.Theme

/**
 * What changes the view and not the game. Quiet, because it is used once an evening. [way] is the way out and how the
 * view lies, [rest] everything else; without [room] to lie flat there is no choice of it.
 */
@Composable
internal fun Controls(
    state: GameState,
    now: Long,
    onAct: (Command) -> Unit,
    theme: Theme,
    onTheme: (Theme) -> Unit,
    look: TableLook,
    onLook: (TableLook) -> Unit,
    onBack: () -> Unit,
    room: Boolean,
    way: Boolean,
    rest: Boolean,
) = FlowRow(Modifier.fillMaxWidth().padding(horizontal = 8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
    val other = if (theme == Theme.Day) Theme.Night else Theme.Day
    if (way) Control("Back", onClick = onBack)
    if (rest && !state.clock.paused && !state.isOver()) Control("Pause") { onAct { pauseClock() } }
    if (way && room) Control(if (look.flat) "Stand" else "Flat") { onLook(look.copy(flat = !look.flat)) }
    if (rest) Control(other.name) { onTheme(other) }
    if (way && room && look.flat) {
        Control("Turn", "Turn the middle") { onLook(look.copy(turn = (look.turn + 1) % 4)) }
        // Never reset: the count of seats is another one in the next game.
        Control("Shift", "Shift the seats") { onLook(look.copy(shift = (look.shift + 1) % SHIFTS)) }
    }
    if (!rest) return@FlowRow
    val phase = state.round.phase
    Text(
        "${phase.name} ${spell(state.phaseTime(phase, now))}",
        Modifier.padding(horizontal = 12.dp),
        style = MaterialTheme.typography.titleMedium,
    )
    lowBattery()?.let { charge ->
        Text("Battery $charge %", Modifier.padding(horizontal = 12.dp), style = MaterialTheme.typography.titleMedium)
    }
}

/** Divisible by every count of seats, so that going round is the same as standing still. */
private const val SHIFTS = 840

@Composable
private fun Control(text: String, description: String = text, onClick: () -> Unit) = TextButton(
    onClick,
    Modifier.tappable().semantics { contentDescription = description },
    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
) { Text(text, style = MaterialTheme.typography.titleMedium) }
