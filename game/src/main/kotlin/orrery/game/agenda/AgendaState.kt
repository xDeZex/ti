package orrery.game.agenda

import orrery.catalog.AgendaId
import orrery.catalog.AgendaOutcome
import orrery.catalog.AgendaType
import orrery.catalog.Ruleset
import orrery.catalog.VpSourceId
import orrery.catalog.mayVote
import orrery.game.SeatId
import orrery.game.event.AgendaEvent
import orrery.game.event.AgendaOpened
import orrery.game.event.AgendaResolved
import orrery.game.event.LawEnacted
import orrery.game.event.LawRemoved
import orrery.game.event.RiderPlayed
import orrery.game.event.VoteCast
import orrery.game.log.Advice
import orrery.game.log.GameState
import orrery.game.setup.nameOf
import orrery.game.setup.seat

data class Vote(val seat: SeatId, val choice: Choice?, val votes: Int)

data class Rider(val seat: SeatId, val prediction: Choice, val name: String, val source: VpSourceId?)

/** The agenda being voted on. [votes] are in the order they were cast, abstentions included. */
data class OpenAgenda(
    val name: String,
    val card: AgendaId? = null,
    val type: AgendaType = AgendaType.Directive,
    val kind: AgendaOutcome = AgendaOutcome.ForAgainst,
    val votes: List<Vote> = emptyList(),
    val riders: List<Rider> = emptyList(),
)

data class Resolution(val round: Int, val agenda: OpenAgenda, val outcome: Choice) {
    val name: String get() = agenda.name
    val votes: List<Vote> get() = agenda.votes
}

data class Law(val id: LawId, val name: String, val card: AgendaId?, val elected: Choice, val round: Int)

/** [resolved] holds every agenda of the game, oldest first. */
data class AgendaState(
    val open: OpenAgenda? = null,
    val resolved: List<Resolution> = emptyList(),
    /** The laws in play, oldest first. */
    val laws: List<Law> = emptyList(),
    /** The highest law id given out, also when that law is gone. */
    val lastLaw: LawId = LawId(0),
)

internal fun reduce(state: GameState, event: AgendaEvent, at: Long): AgendaState {
    val agenda = state.agenda
    val open = agenda.open
    return when (event) {
        is AgendaOpened -> if (open == null) {
            agenda.copy(open = OpenAgenda(event.name, event.card, event.type, event.outcome))
        } else {
            agenda
        }

        is VoteCast -> if (open != null && state.mayRecord(event)) {
            val vote = Vote(event.seat, event.choice, if (event.choice == null) 0 else event.votes)
            agenda.copy(open = open.copy(votes = open.votes + vote))
        } else {
            agenda
        }

        is RiderPlayed -> {
            val rider = Rider(event.seat, event.prediction, event.name, event.source)
            if (open != null && state.seat(rider.seat) != null && state.isPossible(rider.prediction) &&
                !open.has(rider)
            ) {
                agenda.copy(open = open.copy(riders = open.riders + rider))
            } else {
                agenda
            }
        }

        is AgendaResolved -> if (open != null && state.isPossible(event.outcome)) {
            val resolution = Resolution(state.round.number, open, event.outcome)
            agenda.copy(open = null, resolved = agenda.resolved + resolution)
        } else {
            agenda
        }

        is LawEnacted -> if (event.law.number > agenda.lastLaw.number) {
            val law = Law(event.law, event.name, event.card, event.elected, state.round.number)
            agenda.copy(laws = agenda.laws + law, lastLaw = event.law)
        } else {
            agenda
        }

        is LawRemoved -> agenda.copy(laws = agenda.laws.filter { it.id != event.law })
    }
}

/**
 * Whether [rider]'s seat has that rider here already. One worth a point is a card, which a seat plays once whatever it
 * predicts; without a point, another prediction is another one.
 */
internal fun OpenAgenda.has(rider: Rider) = riders.any {
    it.seat == rider.seat &&
        it.name == rider.name &&
        it.source == rider.source &&
        (rider.source != null || it.prediction == rider.prediction)
}

/** A seat of this game that has not voted yet, with no negative votes. Whose turn it is stays advice. */
internal fun GameState.mayRecord(vote: VoteCast) = seat(vote.seat) != null &&
    vote.votes >= 0 &&
    (vote.choice == null || isPossible(vote.choice)) &&
    agenda.open?.votes?.none { it.seat == vote.seat } == true

/** Not a player who is not at the table, and not a blank name. */
internal fun GameState.isPossible(choice: Choice) = when (choice) {
    Choice.For, Choice.Against -> true
    is Choice.Player -> seat(choice.seat) != null
    is Choice.Named -> choice.name.isNotBlank()
}

internal fun advise(state: GameState, ruleset: Ruleset, event: AgendaEvent): List<Advice> {
    if (event !is VoteCast || state.agenda.open == null || !state.mayRecord(event)) return emptyList()
    val name = state.nameOf(event.seat)
    return when {
        !ruleset.mayVote(state.seat(event.seat)?.faction) ->
            listOf(Advice("agenda.cannotVote", "$name's faction does not vote on agendas."))

        event.seat != state.voter() -> listOf(Advice("agenda.outOfTurn", "It is not $name's turn to vote."))

        else -> emptyList()
    }
}

internal fun summarize(state: GameState, event: AgendaEvent): String = when (event) {
    is AgendaOpened -> named(event.name, "Agenda opened")

    is VoteCast -> if (event.choice == null) {
        "${state.nameOf(event.seat)} abstained"
    } else {
        val backed = state.word(event.choice)
        val elected = event.choice is Choice.Player || event.choice is Choice.Named
        "${state.nameOf(event.seat)} voted ${event.votes} ${if (elected) "for $backed" else backed}"
    }

    is RiderPlayed -> "${state.nameOf(event.seat)} predicted ${state.word(event.prediction)}"

    is AgendaResolved -> named(state.agenda.open?.name.orEmpty(), state.result(event.outcome))

    is LawEnacted -> "Law passed: ${event.name}"

    is LawRemoved -> state.agenda.laws.find { it.id == event.law }?.let { "Law repealed: ${it.name}" }.orEmpty()
}

private fun named(name: String, text: String) = if (name.isEmpty()) text else "$name: $text"

private fun GameState.result(outcome: Choice) = when (outcome) {
    Choice.For, Choice.Against -> "${word(outcome)} won"
    is Choice.Player, is Choice.Named -> "${word(outcome)} elected"
}

private fun GameState.word(choice: Choice) = when (choice) {
    Choice.For -> "For"
    Choice.Against -> "Against"
    is Choice.Player -> nameOf(choice.seat)
    is Choice.Named -> choice.name
}
