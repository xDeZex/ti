package orrery.app.ui.agenda

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import orrery.app.ui.design.LocalExpanded
import orrery.app.ui.design.rememberHandover
import orrery.game.SeatId
import orrery.game.agenda.OpenAgenda
import orrery.game.agenda.agendasThisRound
import orrery.game.agenda.nonVoters
import orrery.game.agenda.voter
import orrery.game.log.Command
import orrery.game.log.GameState

/**
 * The agendas of a round, one at a time, and the way to the next round. [onAnyway] acts past any advice. [balloting] is
 * the seat whose ballot lies open in a sheet: to change its vote, or to vote though it is not asked. An expanded window
 * has the votes and who is next beside this, unless [side] is false.
 */
@Composable
fun AgendaPanel(
    state: GameState,
    onAct: (Command) -> Unit,
    onAnyway: (Command) -> Unit,
    balloting: MutableState<SeatId?>,
    side: Boolean = true,
) {
    val open = state.agenda.open
    // The dock holds another act in the same place once the vote moves on, so a second tap must not reach it.
    val busy = rememberHandover(listOf<Any?>(open == null, state.voter(), state.agendasThisRound().size)).moving
    if (open == null) {
        BetweenAgendas(state, onAct, busy)
    } else {
        OnTheTable(state, open, onAct, onAnyway, busy, balloting, beside = side && LocalExpanded.current)
    }
}

@Composable
private fun OnTheTable(
    state: GameState,
    open: OpenAgenda,
    onAct: (Command) -> Unit,
    onAnyway: (Command) -> Unit,
    busy: Boolean,
    balloting: MutableState<SeatId?>,
    beside: Boolean,
) {
    // A rider that is added changes the agenda, which closes the sheet.
    var riding by remember(open) { mutableStateOf(false) }
    var inSheet by balloting
    val voter = state.voter()
    // Riders come before the first vote.
    val onRide = { riding = true }.takeIf { open.votes.isEmpty() }
    val votes = @Composable { CastVotes(state, open) { inSheet = it.seat } }
    val nonVoters = @Composable { NonVoters(state) { inSheet = it } }
    if (voter == null) {
        val more = @Composable {
            onRide?.let { RiderButton(it) }
            nonVoters()
        }
        Voted(
            state,
            open,
            onAct,
            busy,
            votes.takeUnless { beside || open.votes.isEmpty() },
            more.takeIf { onRide != null || state.nonVoters().isNotEmpty() },
        )
    } else {
        Ballot(state, open, voter, onAct, busy, onRide, votes, nonVoters, beside)
    }
    if (riding) {
        Advised(state, onAct, onAnyway) { act -> RiderSheet(state, open, act) { riding = false } }
    }
    inSheet?.let { seat ->
        Advised(state, onAct, onAnyway) { act -> BallotSheet(state, open, seat, act) { inSheet = null } }
    }
}
