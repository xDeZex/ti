package orrery.game.agenda

import orrery.catalog.AgendaOutcome
import orrery.catalog.AgendaPoints
import orrery.catalog.AgendaType
import orrery.catalog.agendaPoints
import orrery.catalog.discardsAllLaws
import orrery.catalog.executesElected
import orrery.catalog.speakerRider
import orrery.game.SeatId
import orrery.game.event.GameEvent
import orrery.game.event.LawEnacted
import orrery.game.event.LawRemoved
import orrery.game.event.VpGranted
import orrery.game.event.VpRevoked
import orrery.game.log.GameState
import orrery.game.log.after
import orrery.game.round.Phase
import orrery.game.round.giveSpeaker
import orrery.game.round.speaker
import orrery.game.round.speakerOwed
import orrery.game.score.Grant
import orrery.game.score.PointChange
import orrery.game.score.VpSource
import orrery.game.score.grants
import orrery.game.score.isOver
import orrery.game.score.points
import orrery.game.score.revocations
import orrery.game.setup.isPlaying
import orrery.game.setup.seatsPlaying

// What the table decided, put right long after the vote. The vote itself stays as it was recorded.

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

/**
 * The votes on directives with a name that something the app keeps hangs on, oldest first: points, or the speaker token.
 * What else a directive did is on the table, and there is nothing to put right here.
 */
fun GameState.votesOnDirectives(): List<Resolution> = agenda.resolved.filter { vote ->
    val riders = vote.agenda.riders.any { it.source != null || it.name == setup.ruleset.speakerRider() }
    vote.name.isNotEmpty() && vote.effect.type == AgendaType.Directive &&
        (riders || pointsOf(vote) != null || setup.ruleset.executesElected(vote.effect.card))
}

/** The law in play that [vote] was about. */
fun GameState.inPlay(vote: Resolution): Law? = agenda.laws.find { it.id == vote.effect.law }

/** What the [vote] can have ended in: For and Against, every player, or the names its card allows. */
fun GameState.outcomes(vote: Resolution): List<Choice> = when (vote.voted(this).kind) {
    AgendaOutcome.ForAgainst -> listOf(Choice.For, Choice.Against)
    AgendaOutcome.ElectPlayer -> seatsPlaying().map { Choice.Player(it.id) }
    else -> electable(vote.voted(this)).map(Choice::Named)
}

/** Whether [correctVote] needs to know who controls the elected planet, which gives a point. */
fun GameState.needsPointFor(vote: Resolution): Boolean = pointsOf(vote) == AgendaPoints.PlanetController

/**
 * The game is as if [vote] had ended in [outcome]: its law in play with whom or what it names, or not, the points of its
 * card and of riders with it, but for those [pointsInDoubt], and the speaker token as [speakerMoving] says. [pointTo]
 * is who controls an elected planet. Everything played since stays. Nothing when that is so already, the outcome cannot
 * be, or [vote] is no longer as the screen showed it.
 */
fun GameState.correctVote(vote: Resolution, outcome: Choice, pointTo: SeatId? = null): List<GameEvent> {
    val law = inPlay(vote)
    val listed = if (law == null) vote in votesOnLawsGone() + votesOnDirectives() else vote in agenda.resolved
    if (!listed || !isPossible(outcome) || law?.elected?.sameAs(outcome) == true) return emptyList()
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
        .takeIf { vote.effect.type == AgendaType.Law && outcome != Choice.Against }
    val token = speakerMoving(vote, outcome)?.let { giveSpeaker(it) }.orEmpty()
    return gone + listOfNotNull(enacted) + after(gone).grants(missing, clamp = true) + token
}

/** Who gets the speaker token when [correctVote] puts [vote] right to [outcome]; null when it stays. */
fun GameState.speakerMoving(vote: Resolution, outcome: Choice): SeatId? =
    speakerDue(vote, outcome)?.takeIf { tokenFollows(vote) && it != speaker() && isPlaying(it) && !isOver() }

/**
 * Whether [vote] had a hand on the speaker token, but [correctVote] leaves it where it is: something else has moved it
 * since, or an earlier correction that left no other trace, or the strategy card being played is about to.
 */
fun GameState.speakerStays(vote: Resolution): Boolean {
    val rider = vote.agenda.riders.any { it.name == setup.ruleset.speakerRider() }
    return !isOver() && !tokenFollows(vote) && (rider || setup.ruleset.executesElected(vote.effect.card))
}

/** Whether [vote], on a directive, was about laws in play, which [correctVote] neither takes out nor brings back. */
fun GameState.lawsStay(vote: Resolution): Boolean = vote.effect.type == AgendaType.Directive &&
    (setup.ruleset.discardsAllLaws(vote.effect.card) || vote.voted(this).repeals(setup.ruleset))

/** Whom the [vote] as recorded keeps from voting in the phase that is on, whatever [correctVote] makes of it. */
fun GameState.stillBarred(vote: Resolution): SeatId? = (vote.outcome as? Choice.Player)?.seat?.takeIf {
    isPlaying(it) && !isOver() && round.phase == Phase.Agenda && vote in agendasThisRound() &&
        setup.ruleset.executesElected(vote.agenda.card)
}

private fun GameState.tokenFollows(vote: Resolution) = !vote.effect.moved && !speakerOwed()

/** Who has the speaker token if [vote] ended in [outcome] and nothing else moved it. */
private fun GameState.speakerDue(vote: Resolution, outcome: Choice): SeatId? =
    vote.effect.speaker?.let { speakerAfter(vote.voted(this), outcome, it) }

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
    // Out of play, the vote may have been put right to Against already, which leaves no trace but the riders' points. What
    // a directive was put right to leaves no other trace at all.
    val stood = inPlay(vote)?.let { listOf(it.elected) } ?: listOf(vote.outcome, Choice.Against)
    val directive = vote.effect.type == AgendaType.Directive
    val riders = vote.agenda.riders
        .filter { rider -> directive || (stood + outcome).any { rider.prediction.sameAs(it) } }
        .filter { rider -> given.none { it.seat == rider.seat && it.source == rider.point() } }
    return loose.filter { grant ->
        grant.source == card || riders.any { it.seat == grant.seat && it.point() == grant.source }
    }
}

internal fun Rider.point(): VpSource? = source?.let(VpSource::Named)

private fun PointChange.isFor(grant: Grant) = seat == grant.seat && source == grant.source &&
    (points > 0) == (grant.points > 0)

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

/** What the card and the riders had to give, or take, at the scores the vote was held at. */
private fun GameState.pointsDue(vote: Resolution, outcome: Choice, pointTo: SeatId?): List<PointChange> {
    val voted = vote.voted(this)
    val scores = vote.effect.scores.toMutableMap()
    val card = cardPoints(voted, outcome, pointTo, vote.effect.scores, vote.effect.playing)
    return (card + riderPoints(voted, outcome)).filter { change ->
        val before = scores.getOrDefault(change.seat, 0)
        scores[change.seat] = (before + change.points).coerceAtLeast(0)
        scores[change.seat] != before
    }
}
