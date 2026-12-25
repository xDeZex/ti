package orrery.app.ui.agenda

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import orrery.app.ui.design.LocalExpanded
import orrery.app.ui.design.rememberForAgenda
import orrery.app.ui.design.rememberGuard
import orrery.app.ui.design.unlessReadOnly
import orrery.game.SeatId
import orrery.game.agenda.OpenAgenda
import orrery.game.agenda.agendasThisRound
import orrery.game.agenda.needsVotes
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
    val busy = rememberGuard(listOf(open == null, state.voter(), state.agendasThisRound().size))
    val half = LocalHalfVote.current
    // Nobody votes: whoever is asked again after an undo starts afresh.
    if (state.voter() == null) SideEffect { half?.forget() }
    if (open == null) {
        // A key and no input of what is saved: that is brought back whatever its inputs were, also for the next agenda.
        key(state.round.number, state.agendasThisRound().size) { BetweenAgendas(state, onAct, busy) }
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
    var riding by rememberRiding(open)
    var counted by rememberForAgenda(state, false)
    var inSheet by balloting
    val voter = state.voter()
    // Riders come before the first vote.
    val onRide = unlessReadOnly { riding = true }?.takeIf { open.votes.isEmpty() }
    val onOpenBallot = { seat: SeatId -> inSheet = seat }
    if (voter == null) {
        Voted(state, open, onAct, busy, onRide, onOpenBallot, beside)
    } else {
        val onCounted = unlessReadOnly { counted = true }?.takeIf { open.votes.isEmpty() && !state.needsVotes() }
        Ballot(state, open, voter, onAct, busy, onRide, onCounted, onOpenBallot, beside)
    }
    if (riding) {
        Advised(state, onAct, onAnyway) { act -> RiderSheet(state, open, act) { riding = false } }
    }
    if (counted) {
        Advised(state, onAct, onAnyway) { act -> CountedSheet(state, open, act) { counted = false } }
    }
    inSheet?.let { seat ->
        Advised(state, onAct, onAnyway) { act -> BallotSheet(state, open, seat, act) { inSheet = null } }
    }
}
