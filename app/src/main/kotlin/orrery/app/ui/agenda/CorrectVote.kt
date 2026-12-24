package orrery.app.ui.agenda

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import orrery.app.ui.design.ListRow
import orrery.app.ui.design.SearchField
import orrery.app.ui.design.SeatGlyph
import orrery.app.ui.design.Section
import orrery.app.ui.design.Sheet
import orrery.game.SeatId
import orrery.game.agenda.Choice
import orrery.game.agenda.Resolution
import orrery.game.agenda.correctVote
import orrery.game.agenda.inPlay
import orrery.game.agenda.needsPointFor
import orrery.game.agenda.outcomes
import orrery.game.agenda.pointsChanged
import orrery.game.agenda.pointsInDoubt
import orrery.game.agenda.sameAs
import orrery.game.agenda.word
import orrery.game.log.Command
import orrery.game.log.GameState
import orrery.game.setup.nameOf
import orrery.game.setup.seat

/** What the [vote] on a law really ended in: every outcome, with the points that change with it. */
@Composable
internal fun CorrectVote(state: GameState, vote: Resolution, onAct: (Command) -> Unit, onClose: () -> Unit) {
    // An outcome waiting for who controls the planet.
    var pending by remember { mutableStateOf<Choice?>(null) }
    val correct = { outcome: Choice, pointTo: SeatId? ->
        onAct { correctVote(vote, outcome, pointTo) }
        onClose()
    }
    val now = state.inPlay(vote)?.elected ?: vote.outcome.takeIf { it == Choice.Against }
    Sheet("Correct the vote", onClose) {
        Text("${vote.name}, round ${vote.round}", style = MaterialTheme.typography.titleLarge)
        val planet = pending
        if (planet != null) {
            WhoControls(state, planet, { correct(planet, it) }) { pending = null }
            return@Sheet
        }
        Text("Everything played since stays.", style = MaterialTheme.typography.bodyMedium)
        val outcomes = state.outcomes(vote)
        var typed by remember { mutableStateOf("") }
        val named = outcomes.none { it !is Choice.Named }
        if (named) SearchField("Name", typed, { typed = it })
        val name = typed.trim()
        val found = outcomes.filter { !named || state.word(it).contains(name, ignoreCase = true) }
        val own = Choice.Named(name).takeIf { named && name.isNotEmpty() && found.isEmpty() }
        if (found.isEmpty() && own == null) return@Sheet
        Section(null) {
            (found + listOfNotNull(own)).forEach { outcome ->
                val asks = state.needsPointFor(vote)
                val isNow = now?.sameAs(outcome) == true
                val change = if (asks || isNow) emptyMap() else state.pointsChanged(state.correctVote(vote, outcome))
                val seat = (outcome as? Choice.Player)?.let { state.seat(it.seat) }
                ListRow(
                    state.word(outcome),
                    {
                        when {
                            isNow -> onClose()
                            asks -> pending = outcome
                            else -> correct(outcome, null)
                        }
                    },
                    support = if (isNow) {
                        "As it is now"
                    } else {
                        listOf(state.pointsText(change), state.doubtText(vote, outcome))
                            .filter { it.isNotEmpty() }.joinToString(". ").ifEmpty { null }
                    },
                    leading = seat?.let { { SeatGlyph(it.color) } },
                    selected = isNow,
                )
            }
        }
    }
}

/** What the correction leaves alone, as nothing tells whether the vote gave it. */
private fun GameState.doubtText(vote: Resolution, outcome: Choice): String {
    val names = pointsInDoubt(vote, outcome).joinToString(transform = ::nameOf)
    return if (names.isEmpty()) "" else "Points that may not be from this vote stay ($names): check them on Score"
}

/** "Ben gains 1 VP, Cleo loses 1 VP". */
internal fun GameState.pointsText(changes: Map<SeatId, Int>): String = changes.entries.joinToString { (seat, points) ->
    if (points > 0) "${nameOf(seat)} gains $points VP" else "${nameOf(seat)} loses ${-points} VP"
}
