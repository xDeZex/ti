package orrery.app.ui.table

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import orrery.app.lowBattery
import orrery.app.stagePhases
import orrery.app.ui.design.LocalExpanded
import orrery.app.ui.design.LocalLow
import orrery.app.ui.design.LocalReadOnly
import orrery.app.ui.design.OrreryIcons
import orrery.app.ui.design.StageBar
import orrery.app.ui.design.TextAction
import orrery.app.ui.design.grouped
import orrery.app.ui.design.tappable
import orrery.game.clock.pauseClock
import orrery.game.clock.phaseTime
import orrery.game.log.Command
import orrery.game.log.GameState
import orrery.game.score.isOver
import orrery.store.TableLook
import orrery.store.Theme

/** The phase with its time, and the battery while it is low: the table view covers the system's own sign of it. */
@Composable
internal fun clockLine(state: GameState, now: Long): String {
    val phase = state.round.phase
    val battery = lowBattery()?.let { "Battery $it %" }
    return listOfNotNull("${phase.name} ${spell(state.phaseTime(phase, now))}", battery).joinToString(" · ")
}

/** Where the evening is, and the [controls]: beside it where the window is wide, under it on an upright phone. */
@Composable
internal fun TableBar(state: GameState, now: Long, paused: Boolean, controls: @Composable () -> Unit) {
    val phases = stagePhases(state)
    val stage = @Composable {
        StageBar(
            round = state.round.number,
            phases = phases.map { it.name },
            current = phases.indexOf(state.round.phase),
            note = if (paused) "Paused" else clockLine(state, now),
        )
    }
    if (LocalExpanded.current || LocalLow.current) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { stage() }
            controls()
        }
    } else {
        Column {
            stage()
            controls()
        }
    }
}

/**
 * What changes the view and not the game. Quiet, because it is used once an evening. [way] is the way out and how the
 * view lies, [rest] everything else; without [room] to lie flat there is no choice of it.
 */
@Composable
internal fun Controls(
    state: GameState,
    onAct: (Command) -> Unit,
    theme: Theme,
    onTheme: (Theme) -> Unit,
    look: TableLook,
    onLook: (TableLook) -> Unit,
    onBack: () -> Unit,
    room: Boolean,
    way: Boolean,
    rest: Boolean,
) = FlowRow(Modifier.grouped().padding(horizontal = 4.dp), itemVerticalAlignment = Alignment.CenterVertically) {
    if (way) Control("Leave table view", OrreryIcons.Back, onClick = onBack)
    if (rest && !state.clock.paused && !state.isOver() && !LocalReadOnly.current) {
        Control("Pause", OrreryIcons.Pause) { onAct { pauseClock() } }
    }
    if (way && room) {
        Control(if (look.flat) "Stand" else "Flat", OrreryIcons.Table) { onLook(look.copy(flat = !look.flat)) }
    }
    if (rest) {
        if (theme == Theme.Day) {
            Control("Night", OrreryIcons.Moon) { onTheme(Theme.Night) }
        } else {
            Control("Day", OrreryIcons.Sun) { onTheme(Theme.Day) }
        }
    }
    if (way && room && look.flat) {
        Control("Turn", OrreryIcons.Turn, "Turn the middle") { onLook(look.copy(turn = (look.turn + 1) % 4)) }
        // Never reset: the count of seats is another one in the next game.
        Control("Shift", OrreryIcons.Shift, "Shift the seats") { onLook(look.copy(shift = (look.shift + 1) % SHIFTS)) }
    }
}

/** Divisible by every count of seats, so that going round is the same as standing still. */
private const val SHIFTS = 840

/** Always with its word: the view is used too seldom for the icon to be known. On a phone the word stands under it. */
@Composable
private fun Control(text: String, icon: ImageVector, description: String = text, onClick: () -> Unit) {
    val described = Modifier.semantics { contentDescription = description }
    if (LocalExpanded.current || LocalLow.current) {
        TextAction(text, onClick, described, icon)
    } else {
        TextButton(
            onClick,
            described.tappable(),
            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(icon, contentDescription = null, Modifier.size(20.dp))
                Text(text, maxLines = 1, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
