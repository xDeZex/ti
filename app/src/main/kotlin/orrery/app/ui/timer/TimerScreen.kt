package orrery.app.ui.timer

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.ListRow
import orrery.app.ui.design.LocalReadOnly
import orrery.app.ui.design.LocalTable
import orrery.app.ui.design.RunningTimer
import orrery.app.ui.design.ScrollingPane
import orrery.app.ui.design.SeatGlyph
import orrery.app.ui.design.SeatRow
import orrery.app.ui.design.SeatState
import orrery.app.ui.design.Section
import orrery.app.ui.design.SwitchRow
import orrery.app.ui.design.TextAction
import orrery.app.ui.design.TimeKeys
import orrery.app.ui.design.TimerOptions
import orrery.app.ui.design.TwoPanes
import orrery.app.ui.design.countdown
import orrery.app.ui.design.isTextLarge
import orrery.game.Seat
import orrery.game.clock.TimerRules
import orrery.game.clock.bank
import orrery.game.clock.changeBank
import orrery.game.clock.given
import orrery.game.clock.restartDecision
import orrery.game.clock.setTimer
import orrery.game.clock.topUpBanks
import orrery.game.log.Command
import orrery.game.log.GameState
import orrery.game.score.isOver
import orrery.game.setup.seat
import orrery.game.setup.seatsPlaying
import orrery.store.TimerSignals

private const val MINUTE = 60_000L

/** Wider than this, a row's control is too far from its name. */
private val ColumnWidth = 640.dp

/**
 * The turn timer of a running game: what it allows, what each player has left, and how it calls on this device. Its
 * clocks run in [timer], and [lastRules] is what it allowed when it last ran in this game, null where it never did.
 */
@Composable
fun TimerScreen(
    state: GameState,
    timer: RunningTimer?,
    signals: TimerSignals,
    onSignals: (TimerSignals) -> Unit,
    onAct: (Command) -> Unit,
    lastRules: TimerRules? = null,
) {
    // A game that takes no acts, or is over, is only looked at.
    val fixed = LocalReadOnly.current || state.isOver()
    val settings = state.clock.timer
    val table = LocalTable.current

    val options: @Composable () -> Unit = {
        Section(null, Modifier.widthIn(max = ColumnWidth)) {
            TimerOptions(
                settings.rules,
                lastRules ?: TimerRules.Default,
                if (fixed) {
                    null
                } else {
                    { change ->
                        // Among several devices a step starts from what is shown here. On one alone nobody else can have
                        // changed it, and of two quick taps the second starts from what the first one made.
                        if (table?.others() == true) {
                            onAct { setTimer(change(settings.rules), from = settings.rules) }
                        } else {
                            onAct { setTimer(change(this.clock.timer.rules)) }
                        }
                    }
                },
            )
        }
    }
    val rest: @Composable () -> Unit = {
        if (settings.rules != null) {
            timer?.let { Restart(it, onAct) }
            Banks(state, timer, onAct)
            if (!fixed) {
                Section("Signals", Modifier.widthIn(max = ColumnWidth), note = "On this device") {
                    SwitchRow("Sound", signals.sound, { onSignals(signals.copy(sound = it)) })
                    SwitchRow("Vibration", signals.vibration, { onSignals(signals.copy(vibration = it)) })
                }
            }
        }
    }

    TwoPanes(side = rest) {
        ScrollingPane { expanded ->
            options()
            if (!expanded) rest()
        }
    }
}

@Composable
private fun Restart(timer: RunningTimer, onAct: (Command) -> Unit) {
    val decision by remember(timer) { derivedStateOf { timer.countdown?.decision } }
    val restarts = timer.game.clock.timer.restarts
    decision?.let { running ->
        Section("Running now", Modifier.widthIn(max = ColumnWidth)) {
            val seat = running.seat?.let(timer.game::seat)
            ListRow(
                "Start ${seat?.let { "${it.name}'s" } ?: "the table's"} clock again",
                { onAct { restartDecision(running, restarts) } },
                leading = seat?.let { { SeatGlyph(it.color, Modifier.size(24.dp)) } },
            )
        }
    }
}

/** Without a [timer] that runs the banks are only looked at, as they stood at the last act. */
@Composable
private fun Banks(state: GameState, timer: RunningTimer?, onAct: (Command) -> Unit) {
    val given = state.clock.timer.given
    val everyone: (@Composable () -> Unit)? =
        if (timer == null) null else ({ TextAction("Everyone +1:00", { onAct { topUpBanks(MINUTE, given) } }) })
    Section("Banks", Modifier.widthIn(max = ColumnWidth), action = everyone) {
        state.seatsPlaying().forEach { seat ->
            if (timer == null) {
                val left = state.bank(seat.id, state.clock.lastAt ?: 0) ?: 0
                SeatRow(seat, SeatState.Waiting, support = "Bank ${countdown(left)}")
            } else {
                val keys: @Composable () -> Unit = { BankKeys(seat, timer.bank(seat.id), state.given(seat.id), onAct) }
                if (isTextLarge()) {
                    Column {
                        SeatRow(seat, SeatState.Waiting)
                        Box(Modifier.align(Alignment.End).padding(horizontal = 16.dp)) { keys() }
                    }
                } else {
                    SeatRow(seat, SeatState.Waiting, trailing = keys)
                }
            }
        }
    }
}

@Composable
private fun BankKeys(seat: Seat, left: Long, given: Long, onAct: (Command) -> Unit) = TimeKeys(
    countdown(left),
    less = "${seat.name}: one minute less",
    more = "${seat.name}: one minute more",
    onLess = { onAct { changeBank(seat.id, -MINUTE, given) } },
    onMore = { onAct { changeBank(seat.id, MINUTE, given) } },
    canLess = left > 0,
)
