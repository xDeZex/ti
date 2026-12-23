package orrery.game.agenda

import orrery.catalog.Agenda
import orrery.catalog.AgendaOutcome
import orrery.catalog.AgendaPoints
import orrery.catalog.AgendaType
import orrery.catalog.agendaPoints
import orrery.catalog.imperialRiderSource
import orrery.catalog.repealsElectedLaw
import orrery.game.SeatId
import orrery.game.event.AgendaOpened
import orrery.game.event.AgendaResolved
import orrery.game.event.GameEvent
import orrery.game.event.LawEnacted
import orrery.game.event.LawRemoved
import orrery.game.event.RiderPlayed
import orrery.game.event.VoteCast
import orrery.game.log.GameState
import orrery.game.round.speaker
import orrery.game.score.PointChange
import orrery.game.score.VpSource
import orrery.game.score.grants
import orrery.game.score.points
import orrery.game.setup.seat

/** Puts the next agenda on the table, typed in by hand. Nothing while one is open. */
fun GameState.openAgenda(
    name: String = "",
    type: AgendaType = AgendaType.Directive,
    outcome: AgendaOutcome = AgendaOutcome.ForAgainst,
): List<GameEvent> = open(AgendaOpened(name.trim(), type = type, outcome = outcome))

/** Puts [card] on the table. Nothing while one is open. */
fun GameState.openAgenda(card: Agenda): List<GameEvent> =
    open(AgendaOpened(card.name, card.id, card.type, card.outcome))

private fun GameState.open(event: AgendaOpened): List<GameEvent> =
    if (agenda.open == null) listOf(event) else emptyList()

/**
 * [seat] backs [choice]. The screen names the voter it showed, so that a second tap cannot vote for the next one.
 * Nothing when there are no votes or the vote would not count.
 */
fun GameState.castVote(choice: Choice, votes: Int, seat: SeatId): List<GameEvent> =
    if (votes > 0) counted(VoteCast(seat, choice.trimmed(), votes)) else emptyList()

/** [seat] abstains. Nothing when its vote would not count. */
fun GameState.abstain(seat: SeatId): List<GameEvent> = counted(VoteCast(seat))

private fun GameState.counted(vote: VoteCast): List<GameEvent> = if (mayRecord(vote)) listOf(vote) else emptyList()

/**
 * A rider or other prediction by [seat] on the open agenda. An [imperial] one is worth a point when it comes true.
 * Nothing when no agenda is open, the seat is not at the table, the prediction cannot be or the seat has that rider
 * on this agenda already.
 */
fun GameState.playRider(
    seat: SeatId,
    prediction: Choice,
    imperial: Boolean = false,
    name: String = "",
): List<GameEvent> {
    val open = agenda.open
    if (open == null || seat(seat) == null || !isPossible(prediction)) return emptyList()
    val source = if (imperial) setup.ruleset.imperialRiderSource() else null
    val called = name.trim().ifEmpty { if (imperial) "Imperial Rider" else "" }
    val rider = Rider(seat, prediction.trimmed(), called, source)
    return if (open.has(rider)) emptyList() else listOf(RiderPlayed(seat, rider.prediction, called, source))
}

/**
 * Ends the open agenda with [outcome], together with what that does to the laws and the score. [pointTo] is who
 * controls an elected planet, asked for when [needsPointFor] says so. Nothing when no agenda is open or the outcome
 * cannot be.
 */
fun GameState.resolveAgenda(outcome: Choice, pointTo: SeatId? = null): List<GameEvent> {
    val open = agenda.open
    if (open == null || !isPossible(outcome)) return emptyList()
    val result = outcome.trimmed()
    val points = cardPoints(open, result, pointTo) + riderPoints(open, result)
    return listOf(AgendaResolved(result)) + lawChanges(open, result) + grants(points, clamp = true)
}

/** Takes a law out of play; the points it gave stay. Nothing when it is not in play. */
fun GameState.removeLaw(law: LawId): List<GameEvent> =
    if (agenda.laws.any { it.id == law }) listOf(LawRemoved(law)) else emptyList()

private fun GameState.lawChanges(open: OpenAgenda, outcome: Choice): List<GameEvent> = buildList {
    if (open.type == AgendaType.Law && outcome != Choice.Against) {
        val name = open.name.ifEmpty { "Unnamed law" }
        add(LawEnacted(LawId(agenda.lastLaw.number + 1), name, outcome, open.card))
    }
    if (open.kind == AgendaOutcome.ElectLaw && setup.ruleset.repealsElectedLaw(open.card) &&
        outcome is Choice.Named
    ) {
        agenda.laws.find { it.name.equals(outcome.name, ignoreCase = true) }?.let { add(LawRemoved(it.id)) }
    }
}

private fun GameState.cardPoints(open: OpenAgenda, outcome: Choice, pointTo: SeatId?): List<PointChange> {
    val card = openCard(open) ?: return emptyList()
    val source = card.vpSourceId?.let(VpSource::Named) ?: return emptyList()
    val changes: List<Pair<SeatId, Int>> = when (setup.ruleset.agendaPoints(card)) {
        null -> emptyList()

        AgendaPoints.ElectedPlayer -> listOfNotNull((outcome as? Choice.Player)?.let { it.seat to 1 })

        AgendaPoints.PlanetController ->
            listOfNotNull(pointTo?.takeIf { outcome is Choice.Named && seat(it) != null }?.let { it to 1 })

        AgendaPoints.ForVoters -> {
            val change = if (outcome == Choice.For) 1 else -1
            open.votes.filter { it.choice == Choice.For }.map { it.seat to change }
        }

        AgendaPoints.LeadersOrTrailers -> {
            val scores = setup.seats.map { it.id to points(it.id) }
            val extreme = if (outcome == Choice.For) scores.maxOf { it.second } else scores.minOf { it.second }
            scores.filter { it.second == extreme }.map { it.first to 1 }
        }
    }
    return changes.map { (seat, change) -> PointChange(seat, change, source) }
}

/** A point for every prediction that came true and is worth one, in speaker order. */
private fun GameState.riderPoints(open: OpenAgenda, outcome: Choice): List<PointChange> = open.riders
    .filter { it.prediction == outcome }
    .sortedBy { (it.seat.index - speaker().index).mod(setup.seats.size) }
    .mapNotNull { rider -> rider.source?.let { PointChange(rider.seat, 1, VpSource.Named(it)) } }

/** So that a name typed with a stray space counts as the same one. */
private fun Choice.trimmed(): Choice = if (this is Choice.Named) Choice.Named(name.trim()) else this
