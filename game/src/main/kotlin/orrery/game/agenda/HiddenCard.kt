package orrery.game.agenda

import orrery.catalog.AgendaId
import orrery.catalog.AgendaOutcome
import orrery.game.log.GameState

/**
 * This with the hidden card on the table turned over: the agenda is [card] now, and what was voted for by name is what
 * that card elects. Null unless a hidden card is voted on and [card] can be it.
 */
fun GameState.revealedAs(card: AgendaId): GameState? {
    val open = agenda.open?.takeIf { it.kind == AgendaOutcome.HiddenAgenda } ?: return null
    val shown = setup.ruleset.agenda(card)?.takeIf { it.outcome != AgendaOutcome.HiddenAgenda } ?: return null
    val revealed = open.copy(
        name = shown.name,
        card = shown.id,
        type = shown.type,
        kind = shown.outcome,
        votes = open.votes.map { vote -> vote.copy(choice = vote.choice?.let { meant(it, shown.outcome) }) },
        riders = open.riders.map { it.copy(prediction = meant(it.prediction, shown.outcome)) },
    )
    return copy(agenda = agenda.copy(open = revealed))
}

/** What [choice], a name as long as the card was hidden, is among the outcomes of a [kind]. */
private fun GameState.meant(choice: Choice, kind: AgendaOutcome): Choice {
    val name = (choice as? Choice.Named)?.name?.trim() ?: return choice
    val known = when (kind) {
        AgendaOutcome.ForAgainst -> listOf(Choice.For, Choice.Against)
        AgendaOutcome.ElectPlayer -> setup.seats.map { Choice.Player(it.id) }
        else -> emptyList()
    }
    return known.find { word(it).equals(name, ignoreCase = true) } ?: choice
}
