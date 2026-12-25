package orrery.game.agenda

import orrery.catalog.Agenda
import orrery.catalog.AgendaId
import orrery.catalog.AgendaOutcome
import orrery.catalog.AgendaPoints
import orrery.catalog.AgendaType
import orrery.catalog.Ruleset
import orrery.catalog.agendaPoints
import orrery.catalog.discardsAllLaws
import orrery.catalog.executesElected
import orrery.catalog.imperialRiderSource
import orrery.catalog.pointLeavingWith
import orrery.catalog.repealsElectedLaw
import orrery.catalog.speakerRider
import orrery.game.SeatId
import orrery.game.event.AgendaOpened
import orrery.game.event.AgendaResolved
import orrery.game.event.GameEvent
import orrery.game.event.LawEnacted
import orrery.game.event.LawRemoved
import orrery.game.event.RiderPlayed
import orrery.game.event.SpeakerSet
import orrery.game.event.VoteCast
import orrery.game.event.VoteChanged
import orrery.game.log.GameState
import orrery.game.log.after
import orrery.game.round.speaker
import orrery.game.score.Grant
import orrery.game.score.PointChange
import orrery.game.score.VpSource
import orrery.game.score.grants
import orrery.game.score.points
import orrery.game.score.revocations
import orrery.game.setup.isPlaying
import orrery.game.setup.nextPlayingAfter
import orrery.game.setup.seat
import orrery.game.setup.seatsPlaying

/** Puts the next agenda on the table, typed in by hand. Nothing while one is open. */
fun GameState.openAgenda(
    name: String = "",
    type: AgendaType = AgendaType.Directive,
    outcome: AgendaOutcome = AgendaOutcome.ForAgainst,
): List<GameEvent> = open(AgendaOpened(name.trim(), type = type, outcome = outcome))

/** Puts [card] on the table. Nothing while one is open. */
fun GameState.openAgenda(card: Agenda): List<GameEvent> =
    open(AgendaOpened(card.name, card.id, card.type, card.outcome))

/** Puts the law of [secondVote] back on the table. Nothing while there is none or an agenda is open. */
fun GameState.openSecondVote(): List<GameEvent> {
    val law = secondVote() ?: return emptyList()
    val kind = law.card?.let(setup.ruleset::agenda)?.outcome ?: when (law.elected) {
        Choice.For, Choice.Against -> AgendaOutcome.ForAgainst
        is Choice.Player -> AgendaOutcome.ElectPlayer
        is Choice.Named -> AgendaOutcome.ElectPlanet
    }
    return open(AgendaOpened(law.name, law.card, AgendaType.Law, kind))
}

private fun GameState.open(event: AgendaOpened): List<GameEvent> =
    if (agenda.open == null) listOf(event) else emptyList()

/**
 * [seat] backs [choice]. The screen names the voter it showed, so that a second tap cannot vote for the next one, and
 * the agenda it showed as [on], as every act on the open agenda does. Nothing when there are no votes, the vote would
 * not count or another agenda is open.
 */
fun GameState.castVote(choice: Choice, votes: Int, seat: SeatId, on: AgendaOnTable? = onTable()): List<GameEvent> =
    if (votes > 0 && on == onTable()) counted(VoteCast(seat, settled(choice), votes)) else emptyList()

/** [seat] abstains. Nothing when its vote would not count, or [on] is no longer open. */
fun GameState.abstain(seat: SeatId, on: AgendaOnTable? = onTable()): List<GameEvent> =
    if (on == onTable()) counted(VoteCast(seat)) else emptyList()

/**
 * [seat]'s vote is now [votes] for [choice], or an abstention without a choice: votes added later, or a mistake put
 * right. Nothing when the seat has not voted or is out of the game, when that is its vote already, or for a choice
 * without votes.
 */
fun GameState.changeVote(choice: Choice?, votes: Int, seat: SeatId, on: AgendaOnTable? = onTable()): List<GameEvent> {
    val cast = agenda.open?.votes?.find { it.seat == seat }
    if (on != onTable() || cast == null || !isPlaying(seat)) return emptyList()
    if (choice != null && votes <= 0) return emptyList()
    val vote = VoteChanged(seat, choice?.let { settled(it) }, if (choice == null) 0 else votes)
    val same = cast.choice == vote.choice && cast.votes == vote.votes
    return if (!same && mayReplace(vote)) listOf(vote) else emptyList()
}

private fun GameState.counted(vote: VoteCast): List<GameEvent> = if (mayRecord(vote)) listOf(vote) else emptyList()

/**
 * A rider or other prediction by [seat] on the open agenda. An [imperial] one is worth a point when it comes true.
 * One that [bars] keeps the seat from voting on the agenda, as an [imperial] one always does.
 * Nothing when no agenda is open, the seat is not at the table, the prediction cannot be or the seat has that rider
 * on this agenda already.
 */
fun GameState.playRider(
    seat: SeatId,
    prediction: Choice,
    imperial: Boolean = false,
    name: String = "",
    bars: Boolean = false,
    on: AgendaOnTable? = onTable(),
): List<GameEvent> {
    val open = agenda.open
    if (open == null || on != onTable() || !isPlaying(seat) || !isPossible(prediction)) return emptyList()
    val source = if (imperial) setup.ruleset.imperialRiderSource() else null
    val called = name.trim().ifEmpty { if (imperial) "Imperial Rider" else "" }
    val rider = Rider(seat, settled(prediction), called, source, barsVote = bars && !imperial)
    return if (open.has(rider)) {
        emptyList()
    } else {
        listOf(RiderPlayed(seat, rider.prediction, called, source, rider.barsVote))
    }
}

/**
 * Ends the open agenda with [outcome], together with what that does to the laws and the score. [pointTo] is who
 * controls an elected planet, asked for when [needsPointFor] says so. [was] is the card a hidden agenda turned out to
 * be, which is then what is resolved. Nothing when no agenda is open or the outcome cannot be, the votes are no longer
 * the [votes] the screen showed, or the agenda cannot be that card.
 */
fun GameState.resolveAgenda(
    outcome: Choice,
    pointTo: SeatId? = null,
    on: AgendaOnTable? = onTable(),
    votes: List<Vote>? = agenda.open?.votes,
    was: AgendaId? = null,
): List<GameEvent> {
    val open = agenda.open
    if (open == null || on != onTable() || votes != open.votes || !isPossible(outcome)) return emptyList()
    val shown = if (was == null) this else revealedAs(was)
    return shown?.resolved(outcome, pointTo, was).orEmpty()
}

private fun GameState.resolved(outcome: Choice, pointTo: SeatId?, was: AgendaId?): List<GameEvent> {
    val voted = votedOn() ?: return emptyList()
    val result = settled(outcome)
    val gone = lawsLeaving(voted, result).flatMap { leaving(it) }
    // Points are measured without those that leave with a card.
    val after = after(gone)
    val points = after.cardPoints(voted, result, pointTo) + after.riderPoints(voted, result)
    return listOf(AgendaResolved(result, was)) + gone + lawEnacted(voted, result) + after.grants(points, clamp = true) +
        listOfNotNull(speakerAfter(voted, result, speaker()).takeIf { it != speaker() }?.let(::SpeakerSet))
}

/**
 * Who has the speaker token after [open] ended in [outcome], where [holder] had it: the card passes it on when it elected
 * the speaker, and then a rider that came true takes it.
 */
internal fun GameState.speakerAfter(open: OpenAgenda, outcome: Choice, holder: SeatId): SeatId {
    val executed = outcome == Choice.Player(holder) && setup.ruleset.executesElected(open.card)
    val taker = open.riders.lastOrNull {
        it.name == setup.ruleset.speakerRider() && it.prediction.sameAs(outcome) && isPlaying(it.seat)
    }
    return taker?.seat ?: nextPlayingAfter(holder)?.takeIf { executed } ?: holder
}

/**
 * Takes a law out of play. The points it gave stay, but for one that goes with its card. Nothing when it is not in
 * play.
 */
fun GameState.removeLaw(law: LawId): List<GameEvent> = agenda.laws.find { it.id == law }?.let { leaving(it) }.orEmpty()

/**
 * The law whose card gave the point [held] names [to] as its holder, where the seat that has the point owns it. Nothing
 * where it names [to] already.
 */
internal fun GameState.lawMovingWith(held: Grant, to: SeatId): List<GameEvent> = lawsOwnedBy(held.seat)
    .firstOrNull { pointOf(it) == held.source }
    ?.takeIf { it.elected != Choice.Player(to) }
    ?.let { reElected(it, Choice.Player(to)) }.orEmpty()

/**
 * [law] with [elected] in place of what it named. The card is taken out and put in again, which every released version
 * reads; [passedIn] still finds the round it was passed in.
 */
private fun GameState.reElected(law: Law, elected: Choice): List<GameEvent> =
    listOf(LawRemoved(law.id), LawEnacted(LawId(agenda.lastLaw.number + 1), law.name, elected, law.card))

private fun GameState.leaving(law: Law): List<GameEvent> {
    val source = setup.ruleset.pointLeavingWith(law.card)?.let(VpSource::Named)
    return listOf(LawRemoved(law.id)) + revocations(score.grants.filter { it.source == source })
}

/** The laws that resolving [open] takes out of play. */
private fun GameState.lawsLeaving(open: OpenAgenda, outcome: Choice): List<Law> {
    // A second vote replaces the law, whatever it ends in.
    val replaced = secondVote()?.takeIf { it.name.equals(open.name, ignoreCase = true) }
    val repealed = (outcome as? Choice.Named)?.takeIf { open.repeals(setup.ruleset) }
        ?.let { elected -> agenda.laws.find { it.name.equals(elected.name, ignoreCase = true) } }
    val scrapped = if (outcome == Choice.For && setup.ruleset.discardsAllLaws(open.card)) agenda.laws else emptyList()
    return (listOfNotNull(replaced, repealed) + scrapped).distinct()
}

/** Whether the law this elects leaves play. */
internal fun OpenAgenda.repeals(ruleset: Ruleset): Boolean =
    kind == AgendaOutcome.ElectLaw && ruleset.repealsElectedLaw(card)

private fun GameState.lawEnacted(open: OpenAgenda, outcome: Choice): List<GameEvent> {
    if (open.type != AgendaType.Law || outcome == Choice.Against) return emptyList()
    val name = open.name.ifEmpty { "Unnamed law" }
    return listOf(LawEnacted(LawId(agenda.lastLaw.number + 1), name, outcome, open.card))
}

/** What the card gives and takes. The vote was held at [scores] with the seats [playing]. */
internal fun GameState.cardPoints(
    open: OpenAgenda,
    outcome: Choice,
    pointTo: SeatId?,
    scores: Map<SeatId, Int> = setup.seats.associate { it.id to points(it.id) },
    playing: List<SeatId> = seatsPlaying().map { it.id },
): List<PointChange> {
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
            val counted = playing.mapNotNull(scores::get)
            val extreme = if (outcome == Choice.For) counted.maxOrNull() else counted.minOrNull()
            playing.filter { scores[it] == extreme }.map { it to 1 }
        }
    }
    return changes.map { (seat, change) -> PointChange(seat, change, source) }
}

/** A point for every prediction that came true and is worth one, in speaker order. */
internal fun GameState.riderPoints(open: OpenAgenda, outcome: Choice): List<PointChange> = open.riders
    .filter { it.prediction.sameAs(outcome) }
    .sortedBy { (it.seat.index - speaker().index).mod(setup.seats.size) }
    .mapNotNull { rider -> rider.source?.let { PointChange(rider.seat, 1, VpSource.Named(it)) } }

/**
 * [choice] as the table knows it: a name without stray spaces, in the spelling first known from the suggestions, an
 * earlier vote or a rider.
 */
private fun GameState.settled(choice: Choice): Choice {
    if (choice !is Choice.Named) return choice
    val typed = choice.name.trim()
    val used = agenda.open?.votes.orEmpty().map { it.choice } + agenda.open?.riders.orEmpty().map { it.prediction }
    val known = suggestions("") + used.filterIsInstance<Choice.Named>().map { it.name }
    return Choice.Named(known.firstOrNull { it.equals(typed, ignoreCase = true) } ?: typed)
}
