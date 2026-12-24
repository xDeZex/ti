package orrery.game.agenda

import orrery.catalog.AgendaOutcome
import orrery.catalog.AgendaPoints
import orrery.catalog.AgendaType
import orrery.catalog.agendaPoints
import orrery.game.SeatId
import orrery.game.event.GameEvent
import orrery.game.event.LawEnacted
import orrery.game.event.LawRemoved
import orrery.game.event.VpGranted
import orrery.game.event.VpRevoked
import orrery.game.log.GameState
import orrery.game.log.after
import orrery.game.score.Grant
import orrery.game.score.PointChange
import orrery.game.score.VpSource
import orrery.game.score.grants
import orrery.game.score.points
import orrery.game.score.revocations
import orrery.game.setup.seatsPlaying

// What the table decided about a law, put right long after the vote. The vote itself stays as it was recorded.

/** The vote that put [law] in play; null for a law without a name, as nothing tells it from another. */
fun GameState.voteOn(law: Law): Resolution? = votedIn(law)?.takeIf { it.name.isNotEmpty() }

/** The vote that put [law] in play, with a name or without. */
internal fun GameState.votedIn(law: Law): Resolution? = agenda.resolved.find { it.effect.law == law.id }

/** The last vote of every name that is not in play, oldest first: voted down, or out of play since. */
fun GameState.votesOnLawsGone(): List<Resolution> = agenda.resolved
    .filter { it.name.isNotEmpty() }
    .groupBy { it.name.lowercase() }.values
    .map { it.last() }
    .filter { it.effect.type == AgendaType.Law && inPlay(it) == null }
    .sortedBy { agenda.resolved.indexOf(it) }

/** The law in play that [vote] was about. */
fun GameState.inPlay(vote: Resolution): Law? = agenda.laws.find { it.id == vote.effect.law }

/** What the vote on a law can have ended in: For and Against, every player, or the names its card allows. */
fun GameState.outcomes(vote: Resolution): List<Choice> = when (vote.voted(this).kind) {
    AgendaOutcome.ForAgainst -> listOf(Choice.For, Choice.Against)
    AgendaOutcome.ElectPlayer -> seatsPlaying().map { Choice.Player(it.id) }
    else -> electable(vote.voted(this)).map(Choice::Named)
}

/** Whether [correctVote] needs to know who controls the elected planet, which gives a point. */
fun GameState.needsPointFor(vote: Resolution): Boolean = pointsOf(vote) == AgendaPoints.PlanetController

/**
 * The law of [vote] is as if the vote had ended in [outcome]: in play with whom or what it names, or not, and the
 * points of its card and of riders with it, but for those [pointsInDoubt]. [pointTo] is who controls an elected planet.
 * Everything played since stays. Nothing when that is so already, the outcome cannot be, or [vote] is no longer as the
 * screen showed it.
 */
fun GameState.correctVote(vote: Resolution, outcome: Choice, pointTo: SeatId? = null): List<GameEvent> {
    val law = inPlay(vote)
    val stands = if (law == null) vote in votesOnLawsGone() else vote in agenda.resolved
    if (!stands || !isPossible(outcome) || law?.elected?.sameAs(outcome) == true) return emptyList()
    val due = pointsDue(vote, outcome, pointTo)
    val given = given(vote)
    val doubted = doubted(vote, outcome)
    val taken = given.filter { grant -> due.none { it.isFor(grant) } }
    val missing = due.filter { point ->
        given.none { point.isFor(it) } &&
            doubted.none { it.source == point.source && (it.seat == point.seat || it.source == cardSource(vote)) }
    }
    val gone = listOfNotNull(law?.let { LawRemoved(it.id) }) + revocations(taken)
    val enacted = LawEnacted(LawId(agenda.lastLaw.number + 1), law?.name ?: vote.name, outcome, vote.effect.card)
        .takeIf { outcome != Choice.Against }
    return gone + listOfNotNull(enacted) + after(gone).grants(missing, clamp = true)
}

/**
 * The seats with a point that may be one [vote] gave or one entered by hand, which nothing tells: [correctVote] with [outcome]
 * leaves it and gives none in its place.
 */
fun GameState.pointsInDoubt(vote: Resolution, outcome: Choice): Set<SeatId> =
    doubted(vote, outcome).map { it.seat }.toSet()

/** The live points of the card and the riders of [vote] that are known to be its own. */
private fun GameState.given(vote: Resolution): List<Grant> = score.grants.filter { it.id in vote.effect.points }

private fun GameState.doubted(vote: Resolution, outcome: Choice): List<Grant> {
    val known = agenda.resolved.flatMap { it.effect.points }.toSet()
    val loose = score.grants.filter { it.id !in known && it.points > 0 && it.round >= vote.round }
    val given = given(vote)
    val card = cardSource(vote).takeIf { source -> given.none { it.source == source } }
    // Out of play, the vote may have been put right to Against already, which leaves no trace but the riders' points.
    val stood = inPlay(vote)?.let { listOf(it.elected) } ?: listOf(vote.outcome, Choice.Against)
    val riders = vote.agenda.riders.filter { rider -> (stood + outcome).any { rider.prediction.sameAs(it) } }
        .filter { rider -> given.none { it.seat == rider.seat && it.source == rider.point() } }
    return loose.filter { grant ->
        grant.source == card || riders.any { it.seat == grant.seat && it.point() == grant.source }
    }
}

private fun Rider.point(): VpSource? = source?.let(VpSource::Named)

private fun PointChange.isFor(grant: Grant) = seat == grant.seat && source == grant.source

/** How [events] would change the scores, by seat; seats whose score stays are left out. */
fun GameState.pointsChanged(events: List<GameEvent>): Map<SeatId, Int> {
    if (events.none { it is VpGranted || it is VpRevoked }) return emptyMap()
    val then = after(events)
    return setup.seats.associate { it.id to then.points(it.id) - points(it.id) }.filterValues { it != 0 }
}

/** The agenda of this vote as it was decided. */
private fun Resolution.voted(state: GameState): OpenAgenda {
    val card = effect.card?.let(state.setup.ruleset::agenda)
    return agenda.copy(card = effect.card, type = effect.type, kind = card?.outcome ?: agenda.kind)
}

private fun GameState.pointsOf(vote: Resolution) = openCard(vote.voted(this))?.let(setup.ruleset::agendaPoints)

private fun GameState.cardSource(vote: Resolution): VpSource? =
    openCard(vote.voted(this))?.vpSourceId?.let(VpSource::Named)

private fun GameState.pointsDue(vote: Resolution, outcome: Choice, pointTo: SeatId?): List<PointChange> {
    val holder = when (pointsOf(vote)) {
        AgendaPoints.ElectedPlayer -> (outcome as? Choice.Player)?.seat
        AgendaPoints.PlanetController -> pointTo
        else -> null
    }
    val held = cardSource(vote)?.let { source -> holder?.let { PointChange(it, 1, source) } }
    val riders = vote.agenda.riders.filter { it.prediction.sameAs(outcome) }
        .mapNotNull { rider -> rider.point()?.let { PointChange(rider.seat, 1, it) } }
    return listOfNotNull(held) + riders
}
