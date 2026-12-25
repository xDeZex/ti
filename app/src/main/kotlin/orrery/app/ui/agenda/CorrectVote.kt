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
import orrery.catalog.AgendaType
import orrery.game.SeatId
import orrery.game.agenda.Choice
import orrery.game.agenda.Resolution
import orrery.game.agenda.correctVote
import orrery.game.agenda.inPlay
import orrery.game.agenda.lawsStay
import orrery.game.agenda.needsPointFor
import orrery.game.agenda.outcomes
import orrery.game.agenda.pointsChanged
import orrery.game.agenda.pointsInDoubt
import orrery.game.agenda.sameAs
import orrery.game.agenda.speakerMoving
import orrery.game.agenda.speakerStays
import orrery.game.agenda.stillBarred
import orrery.game.agenda.word
import orrery.game.log.Command
import orrery.game.log.GameState
import orrery.game.setup.nameOf
import orrery.game.setup.seat

/** What the [vote] really ended in: every outcome, with the points and the speaker that change with it. */
@Composable
internal fun CorrectVote(state: GameState, vote: Resolution, onAct: (Command) -> Unit, onClose: () -> Unit) {
    // An outcome waiting for who controls the planet.
    var pending by remember { mutableStateOf<Choice?>(null) }
    val correct = { outcome: Choice, pointTo: SeatId? ->
        onAct { correctVote(vote, outcome, pointTo) }
        onClose()
    }
    val directive = vote.effect.type == AgendaType.Directive
    // What a directive was put right to is not kept, so its rows say what each would change.
    val now = state.inPlay(vote)?.elected ?: vote.outcome.takeIf { it == Choice.Against && !directive }
    Sheet("Correct the vote", onClose) {
        Text("${vote.name}, round ${vote.round}", style = MaterialTheme.typography.titleLarge)
        val planet = pending
        if (planet != null) {
            WhoControls(state, planet, { correct(planet, it) }) { pending = null }
            return@Sheet
        }
        val timeline = "So does the outcome on the timeline.".takeIf { directive }
        val stays = listOfNotNull("Everything played since stays.", timeline) + state.staysToo(vote)
        Text(stays.joinToString(" "), style = MaterialTheme.typography.bodyMedium)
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
                val events = if (asks || isNow) emptyList() else state.correctVote(vote, outcome)
                val nothing = directive && events.isEmpty()
                val seat = (outcome as? Choice.Player)?.let { state.seat(it.seat) }
                ListRow(
                    state.word(outcome),
                    {
                        when {
                            isNow -> onClose()
                            asks -> pending = outcome
                            else -> correct(outcome, null)
                        }
                    }.takeUnless { nothing },
                    support = if (isNow) {
                        "As it is now"
                    } else {
                        listOf(
                            if (directive && outcome.sameAs(vote.outcome)) "As recorded" else "",
                            state.pointsText(state.pointsChanged(events)),
                            state.speakerText(vote, outcome),
                            state.doubtText(vote, outcome),
                        ).filter { it.isNotEmpty() }.joinToString(". ").ifEmpty { "Nothing changes".takeIf { nothing } }
                    },
                    leading = seat?.let { { SeatGlyph(it.color) } },
                    selected = isNow,
                )
            }
        }
    }
}

/** What this vote was about and the correction does not touch, a sentence each. */
private fun GameState.staysToo(vote: Resolution): List<String> = listOfNotNull(
    "The speaker stays: change it by hand if need be.".takeIf { speakerStays(vote) },
    "The laws stay as they are: put them right one by one.".takeIf { lawsStay(vote) },
    stillBarred(vote)?.let { "Voting in this phase goes by the record: ${nameOf(it)} is not asked, but can vote." },
)

private fun GameState.speakerText(vote: Resolution, outcome: Choice): String =
    speakerMoving(vote, outcome)?.let { "${nameOf(it)} becomes speaker" }.orEmpty()

/** What the correction leaves alone, as nothing tells whether the vote gave it. */
private fun GameState.doubtText(vote: Resolution, outcome: Choice): String {
    val names = pointsInDoubt(vote, outcome).joinToString(transform = ::nameOf)
    return if (names.isEmpty()) "" else "Points that may not be from this vote stay ($names): check them on Score"
}

/** "Ben gains 1 VP, Cleo loses 1 VP". */
internal fun GameState.pointsText(changes: Map<SeatId, Int>): String = changes.entries.joinToString { (seat, points) ->
    if (points > 0) "${nameOf(seat)} gains $points VP" else "${nameOf(seat)} loses ${-points} VP"
}
