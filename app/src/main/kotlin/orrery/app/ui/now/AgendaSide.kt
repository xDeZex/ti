package orrery.app.ui.now

import androidx.compose.runtime.Composable
import orrery.app.ui.design.ListRow
import orrery.app.ui.design.MenuAct
import orrery.app.ui.design.RowMenu
import orrery.app.ui.design.SeatGlyph
import orrery.app.ui.design.SeatRow
import orrery.app.ui.design.SeatState
import orrery.app.ui.design.Section
import orrery.game.SeatId
import orrery.game.agenda.Choice
import orrery.game.agenda.backing
import orrery.game.agenda.laws
import orrery.game.agenda.voter
import orrery.game.agenda.votingOrder
import orrery.game.log.GameState
import orrery.game.round.speaker
import orrery.game.setup.nameOf
import orrery.game.setup.seat
import orrery.game.setup.seatsPlaying

/**
 * Beside the agenda phase: who votes in which order and what they have cast, and the laws in play. A cast vote is
 * changed from its menu.
 */
@Composable
internal fun AgendaSide(state: GameState, onChangeVote: (SeatId) -> Unit) {
    val order = state.votingOrder()
    val votes = state.agenda.open?.votes.orEmpty()
    val voter = state.voter()
    val voted = votes.map { it.seat }
    val next = if (voter == null) null else order.firstOrNull { it != voter && it !in voted }
    Section("Voting order") {
        // Who is not asked comes last.
        (order + state.seatsPlaying().map { it.id }.filter { it !in order }).mapNotNull(state::seat).forEach { seat ->
            SeatRow(
                seat,
                when (seat.id) {
                    voter -> SeatState.Active
                    next -> SeatState.Next
                    else -> SeatState.Waiting
                },
                support = state.ballot(seat.id, asked = seat.id in order),
                trailing = if (seat.id in voted) {
                    { RowMenu(seat.name, listOf(MenuAct("Change vote") { onChangeVote(seat.id) })) }
                } else {
                    null
                },
            )
        }
    }
    val laws = state.laws()
    if (laws.isEmpty()) return
    Section("Laws in play") {
        laws.forEach { law ->
            val elected = (law.elected as? Choice.Player)?.let { state.seat(it.seat) }
            ListRow(
                law.name,
                onClick = null,
                support = state.word(law.elected),
                leading = if (elected != null) ({ SeatGlyph(elected.color) }) else null,
            )
        }
    }
}

/** What [seat] has cast or that it does not vote, and whether it is the speaker, who decides a tie. */
private fun GameState.ballot(seat: SeatId, asked: Boolean): String? {
    val vote = agenda.open?.votes?.firstOrNull { it.seat == seat }
    val said = when {
        vote != null -> vote.choice?.let { backing(it, vote.votes) } ?: "abstains"
        !asked -> "does not vote"
        else -> null
    }
    return listOfNotNull(said, "speaker".takeIf { seat == speaker() }).joinToString(" · ").ifEmpty { null }
}

private fun GameState.word(choice: Choice) = when (choice) {
    Choice.For -> "For"
    Choice.Against -> "Against"
    is Choice.Player -> nameOf(choice.seat)
    is Choice.Named -> choice.name
}
