package orrery.app.ui.agenda

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.LocalExpanded
import orrery.app.ui.design.Padded
import orrery.app.ui.design.SeatGlyph
import orrery.app.ui.design.SecondaryButton
import orrery.app.ui.design.Section
import orrery.app.ui.design.Sheet
import orrery.app.ui.design.rememberTick
import orrery.game.SeatId
import orrery.game.agenda.Choice
import orrery.game.agenda.OpenAgenda
import orrery.game.agenda.castVote
import orrery.game.agenda.changeVote
import orrery.game.agenda.onTable
import orrery.game.agenda.voteBar
import orrery.game.log.Command
import orrery.game.log.GameState
import orrery.game.setup.seat

/**
 * The ballot of a [voter] whose turn it is not: one that has voted gets its vote as it was cast, to change, and one
 * that is not asked can vote anyway, but has nothing to abstain from. Whatever is cast changes the agenda, and that
 * closes the sheet.
 */
@Composable
internal fun BallotSheet(
    state: GameState,
    open: OpenAgenda,
    voter: SeatId,
    onAct: (Command) -> Unit,
    onClose: () -> Unit,
) {
    val seat = state.seat(voter) ?: return
    val cast = open.votes.firstOrNull { it.seat == voter }
    val draft = rememberBallotDraft(state, open, voter, cast)
    val tick = rememberTick()
    val on = state.onTable()
    val change = { choice: Choice?, votes: Int ->
        state.actOrClose({ changeVote(choice, votes, voter, on) }, onAct, onClose)
    }
    val acts = @Composable {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (cast != null) SecondaryButton("Abstain", { change(null, 0) }, Modifier.weight(2f))
            Column(Modifier.weight(3f)) {
                Cast(draft) { choice, votes ->
                    tick()
                    if (cast != null) change(choice, votes) else onAct { castVote(choice, votes, voter, on) }
                }
            }
        }
    }
    val does = if (cast == null) "votes anyway" else "changes the vote"
    val wide = LocalExpanded.current
    val act: (@Composable () -> Unit)? = if (wide) {
        null
    } else {
        {
            Awaited(draft)
            acts()
        }
    }
    Sheet("${seat.name} $does", onClose, glyph = { SeatGlyph(seat.color) }, act) {
        if (cast == null) state.voteBar(voter)?.let { Text(it.text, style = MaterialTheme.typography.bodyMedium) }
        Section(open.question()) {
            Padded { Choosing(state, open, draft.choice, if (wide) 3 else 2) { draft.choice = it } }
            Padded {
                if (wide) BesidePad(draft, acts) {} else Votes(draft, Modifier.fillMaxWidth())
            }
        }
    }
}

/** A sheet closes when the agenda changes; a [command] that finds nothing to do would leave it open, so it closes. */
internal fun GameState.actOrClose(command: Command, onAct: (Command) -> Unit, onClose: () -> Unit) =
    if (command().isEmpty()) onClose() else onAct(command)
