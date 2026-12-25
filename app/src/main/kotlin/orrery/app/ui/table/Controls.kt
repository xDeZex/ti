package orrery.app.ui.table

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import orrery.app.lowBattery
import orrery.app.stagePhases
import orrery.app.ui.design.BarAction
import orrery.app.ui.design.LocalExpanded
import orrery.app.ui.design.LocalLow
import orrery.app.ui.design.LocalReadOnly
import orrery.app.ui.design.Menu
import orrery.app.ui.design.MenuAct
import orrery.app.ui.design.OrreryIcons
import orrery.app.ui.design.StageBar
import orrery.app.ui.design.grouped
import orrery.game.clock.pauseClock
import orrery.game.clock.thisPhaseTime
import orrery.game.log.Command
import orrery.game.log.GameState
import orrery.game.score.isOver
import orrery.store.TableLook
import orrery.store.Theme

/** The phase with its time in this round, and the battery while it is low: the table view covers the system's own sign of it. */
@Composable
internal fun clockLine(state: GameState, now: Long): String =
    withBattery("${state.round.phase.name} ${spell(state.thisPhaseTime(now))}")

@Composable
private fun withBattery(line: String): String =
    listOfNotNull(line, lowBattery()?.let { "Battery $it %" }).joinToString(" · ")

/**
 * Where the evening is, and the [controls]: beside it where the window is wide, under it on an upright phone. The
 * [timer] stands under both, but between them where the window is low.
 */
@Composable
internal fun TableBar(
    state: GameState,
    now: Long,
    paused: Boolean,
    timer: @Composable () -> Unit = {},
    controls: @Composable () -> Unit,
) {
    val phases = stagePhases(state)
    val stage = @Composable {
        StageBar(
            round = state.round.number,
            phases = phases.map { it.name },
            current = phases.indexOf(state.round.phase),
            note = if (paused) withBattery("Paused") else clockLine(state, now),
        )
    }
    if (LocalExpanded.current || LocalLow.current) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { stage() }
            if (LocalLow.current) timer()
            controls()
        }
    } else {
        Column {
            stage()
            controls()
        }
    }
    if (!LocalLow.current) timer()
}

/**
 * What changes the view and not the game. Quiet, because it is used once an evening. [way] is the way out and how the
 * view lies, [rest] everything else; without [room] to lie flat there is no choice of it. Where it is [tight] what leads
 * elsewhere and the light are in a menu.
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
    onScore: () -> Unit,
    onCombat: () -> Unit,
    room: Boolean,
    way: Boolean,
    rest: Boolean,
    tight: Boolean = LocalLow.current,
) = FlowRow(Modifier.grouped().padding(horizontal = 4.dp), itemVerticalAlignment = Alignment.CenterVertically) {
    if (way) Control("Leave", OrreryIcons.Back, "Leave table view", onBack)
    if (rest && !state.clock.paused && !state.isOver() && !LocalReadOnly.current) {
        Control("Pause", OrreryIcons.Pause) { onAct { pauseClock() } }
    }
    if (way && room) {
        Control(if (look.flat) "Stand" else "Flat", OrreryIcons.Table) { onLook(look.copy(flat = !look.flat)) }
    }
    val rare = listOf(
        MenuAct("Score", OrreryIcons.Score, run = onScore),
        MenuAct("Combat", OrreryIcons.Combat, run = onCombat),
        if (theme == Theme.Day) {
            MenuAct("Night", OrreryIcons.Moon) { onTheme(Theme.Night) }
        } else {
            MenuAct("Day", OrreryIcons.Sun) { onTheme(Theme.Day) }
        },
    )
    if (rest && !tight) rare.forEach { act -> act.icon?.let { Control(act.text, it, onClick = act.run) } }
    if (way && room && look.flat) {
        Control("Rotate", OrreryIcons.Turn, "Turn the middle") { onLook(look.copy(turn = (look.turn + 1) % 4)) }
        // Never reset: the count of seats is another one in the next game.
        Control("Seats", OrreryIcons.Shift, "Shift the seats") {
            onLook(look.copy(shift = (look.shift + 1) % SHIFTS))
        }
    }
    if (rest && tight) Menu("More", rare)
}

/** Divisible by every count of seats, so that going round is the same as standing still. */
private const val SHIFTS = 840

/** Always with its word: the view is used too seldom for the icon to be known. */
@Composable
private fun Control(text: String, icon: ImageVector, description: String = text, onClick: () -> Unit) =
    BarAction(text, icon, onClick, Modifier.semantics { contentDescription = description })
