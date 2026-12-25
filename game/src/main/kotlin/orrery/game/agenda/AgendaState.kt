package orrery.game.agenda

import orrery.catalog.AgendaId
import orrery.catalog.AgendaOutcome
import orrery.catalog.AgendaRedraw
import orrery.catalog.AgendaType
import orrery.catalog.VpSourceId
import orrery.game.SeatId
import orrery.game.event.AgendaEvent
import orrery.game.event.AgendaOpened
import orrery.game.event.AgendaResolved
import orrery.game.event.GameEvent
import orrery.game.event.LawEnacted
import orrery.game.event.LawRemoved
import orrery.game.event.RiderPlayed
import orrery.game.event.VoteCast
import orrery.game.event.VoteChanged
import orrery.game.log.Advice
import orrery.game.log.GameState
import orrery.game.round.speaker
import orrery.game.score.points
import orrery.game.setup.nameOf
import orrery.game.setup.seat
import orrery.game.setup.seatsPlaying

data class Vote(val seat: SeatId, val choice: Choice?, val votes: Int)

data class Rider(
    val seat: SeatId,
    val prediction: Choice,
    val name: String,
    val source: VpSourceId?,
    val barsVote: Boolean = false,
) {
    /** A card with a point is always a rider, whatever an older log says. */
    val keepsFromVoting: Boolean get() = barsVote || source != null
}

/** The agenda being voted on. [votes] are in the order they were cast, abstentions included. */
data class OpenAgenda(
    val name: String,
    val card: AgendaId? = null,
    val type: AgendaType = AgendaType.Directive,
    val kind: AgendaOutcome = AgendaOutcome.ForAgainst,
    val votes: List<Vote> = emptyList(),
    val riders: List<Rider> = emptyList(),
)

data class Resolution(
    val round: Int,
    val agenda: OpenAgenda,
    val outcome: Choice,
    val effect: VoteEffect = VoteEffect(),
) {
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

        is VoteChanged -> if (open != null && state.mayReplace(event)) {
            val vote = Vote(event.seat, event.choice, if (event.choice == null) 0 else event.votes)
            agenda.copy(open = open.copy(votes = open.votes.map { if (it.seat == vote.seat) vote else it }))
        } else {
            agenda
        }

        is RiderPlayed -> {
            val rider = Rider(event.seat, event.prediction, event.name, event.source, event.barsVote)
            if (open != null && state.seat(rider.seat) != null && state.isPossible(rider.prediction) &&
                !open.has(rider)
            ) {
                agenda.copy(open = open.copy(riders = open.riders + rider))
            } else {
                agenda
            }
        }

        is AgendaResolved -> if (open != null && state.isPossible(event.outcome)) {
            val shown = event.card?.let(state::revealedAs) ?: state
            val decided = shown.agenda.open ?: open
            val voted = shown.votedOn() ?: open
            val effect = VoteEffect(
                card = voted.card,
                type = voted.type,
                speaker = state.speaker(),
                scores = state.setup.seats.associate { it.id to state.points(it.id) },
                playing = state.seatsPlaying().map { it.id },
            )
            val resolution = Resolution(state.round.number, decided, event.outcome, effect)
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
        it.barsVote == rider.barsVote &&
        (rider.source != null || it.prediction == rider.prediction)
}

/** A seat of this game that has not voted yet, with no negative votes. Whose turn it is stays advice. */
internal fun GameState.mayRecord(vote: VoteCast) = seat(vote.seat) != null &&
    vote.votes >= 0 &&
    (vote.choice == null || isPossible(vote.choice)) &&
    agenda.open?.votes?.none { it.seat == vote.seat } == true

/** A vote in place of one the seat has cast on the open agenda, with no negative votes. */
internal fun GameState.mayReplace(vote: VoteChanged) = vote.votes >= 0 &&
    (vote.choice == null || isPossible(vote.choice)) &&
    agenda.open?.votes?.any { it.seat == vote.seat } == true

/** Not a player who is not at the table, and not a blank name. */
internal fun GameState.isPossible(choice: Choice) = when (choice) {
    Choice.For, Choice.Against -> true
    is Choice.Player -> seat(choice.seat) != null
    is Choice.Named -> choice.name.isNotBlank()
}

internal fun advise(state: GameState, event: AgendaEvent): List<Advice> {
    if (event is AgendaOpened) return listOfNotNull(state.redraw(event))
    if (event !is VoteCast || state.agenda.open == null || !state.mayRecord(event)) return emptyList()
    state.voteBar(event.seat)?.let { return listOf(it) }
    if (event.seat == state.voter()) return emptyList()
    return listOf(Advice("agenda.outOfTurn", "It is not ${state.nameOf(event.seat)}'s turn to vote."))
}

/** A card there is nothing to do with. */
private fun GameState.redraw(opened: AgendaOpened): Advice? {
    if (agenda.open != null) return null
    val why = when (opened.card?.let(setup.ruleset::agenda)?.redrawIf) {
        AgendaRedraw.NoLawsInPlay -> "No law is in play".takeIf { agenda.laws.isEmpty() }
        AgendaRedraw.NoScoredSecrets -> "Nobody has scored a secret".takeIf { scoredByAnyone().isEmpty() }
        null -> null
    }
    return why?.let { Advice("agenda.redraw", "$why, so ${opened.name} is discarded and another card drawn.") }
}

internal fun summarize(state: GameState, event: AgendaEvent): String = when (event) {
    is AgendaOpened -> named(event.name, "Agenda opened")

    is VoteCast -> if (event.choice == null) {
        "${state.nameOf(event.seat)} abstained"
    } else {
        "${state.nameOf(event.seat)} voted ${state.backing(event.choice, event.votes)}"
    }

    is VoteChanged -> if (event.choice == null) {
        "${state.nameOf(event.seat)} now abstains"
    } else {
        "${state.nameOf(event.seat)} now votes ${state.backing(event.choice, event.votes)}"
    }

    is RiderPlayed -> "${state.nameOf(event.seat)} predicted ${state.word(event.prediction)}"

    is AgendaResolved -> {
        val hidden = event.card?.let(state::revealedAs)?.agenda?.open?.let { " (${it.name})" }.orEmpty()
        named(state.agenda.open?.name.orEmpty() + hidden, state.result(event.outcome))
    }

    is LawEnacted -> "Law passed: ${event.name}"

    is LawRemoved -> state.agenda.laws.find { it.id == event.law }?.let { "Law repealed: ${it.name}" }.orEmpty()
}

/**
 * The removal and the enactment in [events] that together hand a law in play to another holder, which is neither a
 * repeal nor a law passed. Null for the outcome of an agenda, and where they are not of the same card.
 */
internal fun GameState.handover(events: List<GameEvent>): Handover? {
    if (events.any { it is AgendaResolved }) return null
    val enacted = events.filterIsInstance<LawEnacted>().singleOrNull() ?: return null
    val removed = events.filterIsInstance<LawRemoved>().singleOrNull() ?: return null
    val law = agenda.laws.find { it.id == removed.law } ?: return null
    return Handover(removed, enacted).takeIf { law.card == enacted.card && law.name == enacted.name }
}

internal data class Handover(val removed: LawRemoved, val enacted: LawEnacted)

/** What [event] says as a part of [handover]; null when it is none. */
internal fun GameState.told(event: AgendaEvent, handover: Handover?): String? = when (event) {
    handover?.removed -> ""
    handover?.enacted -> "${handover.enacted.name} now with ${word(handover.enacted.elected)}"
    else -> null
}

/** "4 For" or "4 for Anna". */
fun GameState.backing(choice: Choice, votes: Int): String {
    val elected = choice is Choice.Player || choice is Choice.Named
    return "$votes ${if (elected) "for " else ""}${word(choice)}"
}

private fun named(name: String, text: String) = if (name.isEmpty()) text else "$name: $text"

private fun GameState.result(outcome: Choice) = when (outcome) {
    Choice.For, Choice.Against -> "${word(outcome)} won"
    is Choice.Player, is Choice.Named -> "${word(outcome)} elected"
}

/** [choice] as it is said at the table: a side, a seat's name or what was named. */
fun GameState.word(choice: Choice) = when (choice) {
    Choice.For -> "For"
    Choice.Against -> "Against"
    is Choice.Player -> nameOf(choice.seat)
    is Choice.Named -> choice.name
}
