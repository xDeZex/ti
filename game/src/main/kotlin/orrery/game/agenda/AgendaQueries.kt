package orrery.game.agenda

import orrery.catalog.Agenda
import orrery.catalog.AgendaId
import orrery.catalog.AgendaOutcome
import orrery.catalog.AgendaPoints
import orrery.catalog.AgendaType
import orrery.catalog.Objective
import orrery.catalog.PlanetExclusion
import orrery.catalog.PlanetKind
import orrery.catalog.agendaPoints
import orrery.catalog.executesElected
import orrery.catalog.givesPicksAway
import orrery.catalog.mayVote
import orrery.catalog.repealsElectedLaw
import orrery.catalog.votesFirst
import orrery.game.SeatId
import orrery.game.event.VpRevoked
import orrery.game.log.Advice
import orrery.game.log.GameState
import orrery.game.round.speaker
import orrery.game.score.VpSource
import orrery.game.score.scoredSecrets
import orrery.game.setup.isEliminated
import orrery.game.setup.nameOf
import orrery.game.setup.seat
import orrery.game.setup.seatsPlaying

/** A round has this many agendas; a card can add more. */
const val AGENDAS_PER_ROUND = 2

private const val MECATOL_REX = "Mecatol Rex"

/**
 * Why [seat] is not asked to vote on the open agenda, though the table can have it vote anyway. Null when it is asked.
 */
fun GameState.voteBar(seat: SeatId): Advice? = when {
    !setup.ruleset.mayVote(seat(seat)?.faction) ->
        Advice("agenda.cannotVote", "${nameOf(seat)}'s faction does not vote on agendas.")

    agendasThisRound().any {
        setup.ruleset.executesElected(it.agenda.card) && it.outcome == Choice.Player(seat)
    } -> Advice(
        "agenda.executed",
        "${nameOf(seat)} was elected by Public Execution and has no votes for the rest of this agenda phase.",
    )

    agenda.open?.riders.orEmpty().any { it.seat == seat && it.keepsFromVoting } ->
        Advice("agenda.rider", "${nameOf(seat)} played a rider and cannot vote on this agenda.")

    else -> null
}

/**
 * Clockwise from the speaker's left, the speaker last, as far as no faction says otherwise. A seat with a [voteBar]
 * is left out.
 */
fun GameState.votingOrder(): List<SeatId> {
    val rules = setup.ruleset
    val speaker = speaker()
    val (first, rest) = generateSequence(speaker.clockwise(setup.seats.size)) { it.clockwise(setup.seats.size) }
        .take(setup.seats.size)
        .filter { !isEliminated(it) && voteBar(it) == null }
        .partition { rules.votesFirst(seat(it)?.faction) }
    return first + rest
}

/** Who has yet to vote on the open agenda, in [votingOrder]. Empty when none is open. */
fun GameState.votersToCome(): List<SeatId> {
    val open = agenda.open ?: return emptyList()
    return votingOrder().filter { seat -> open.votes.none { it.seat == seat } }
}

/** Whose vote is next. Null when no agenda is open or everyone has voted. */
fun GameState.voter(): SeatId? = votersToCome().firstOrNull()

/** The seats with a [voteBar] that have not voted anyway on the open agenda, in table order. */
fun GameState.nonVoters(): List<SeatId> {
    val open = agenda.open ?: return emptyList()
    return seatsPlaying()
        .filter { seat -> voteBar(seat.id) != null && open.votes.none { it.seat == seat.id } }
        .map { it.id }
}

/** The cards this game can draw whose name contains [search], by name. */
fun GameState.agendaCards(search: String = ""): List<Agenda> =
    setup.ruleset.agendas().filter { it.name.contains(search.trim(), ignoreCase = true) }.sortedBy { it.name }

/**
 * The law that was put back to the vote in this round and is still in play, until an agenda of its name is resolved:
 * that one is its second vote. Null when there is none. One the table never recorded is forgotten with its round.
 */
fun GameState.secondVote(): Law? {
    val called = roundSoFar().first
    return agenda.laws.find { it.name.equals(called, ignoreCase = true) }
}

/**
 * For each of [agendasThisRound], which of the round's agendas it is, from 1. A second vote is part of the agenda that
 * called for it and has its number.
 */
fun GameState.agendaNumbers(): List<Int> = roundSoFar().second

/** How many of the round's agendas are decided. */
fun GameState.agendasDone(): Int = agendaNumbers().lastOrNull() ?: 0

/** The name still waiting for its second vote, and the [agendaNumbers]. */
private fun GameState.roundSoFar(): Pair<String?, List<Int>> {
    var called: String? = null
    var number = 0
    val numbers = agendasThisRound().map { resolution ->
        if (resolution.name.equals(called, ignoreCase = true)) called = null else number++
        calledBack(resolution)?.let { called = it }
        number
    }
    return called to numbers
}

/** The name of the law [resolution] put back to the vote. */
private fun GameState.calledBack(resolution: Resolution): String? {
    val elected = resolution.outcome as? Choice.Named ?: return null
    val again = resolution.agenda.kind == AgendaOutcome.ElectLaw &&
        !setup.ruleset.repealsElectedLaw(resolution.agenda.card)
    return elected.name.takeIf { again }
}

/**
 * The open agenda as it is decided: the second vote on a law is that law's card voted again, also when its name was
 * typed in.
 */
internal fun GameState.votedOn(): OpenAgenda? {
    val open = agenda.open ?: return null
    val law = secondVote()?.takeIf { it.name.equals(open.name, ignoreCase = true) } ?: return open
    return open.copy(type = AgendaType.Law, card = open.card ?: law.card)
}

/** The catalog card of [open], when it was picked from there. */
fun GameState.openCard(open: OpenAgenda): Agenda? = open.card?.let(setup.ruleset::agenda)

/** Whether resolving the open agenda gives a point to whoever controls the elected planet, who must be named. */
fun GameState.needsPointFor(): Boolean {
    val card = votedOn()?.let(::openCard) ?: return false
    return setup.ruleset.agendaPoints(card) == AgendaPoints.PlanetController
}

/** Whether the open agenda rewards or punishes those who voted for it, so that its votes have to be entered. */
fun GameState.needsVotes(): Boolean {
    val card = votedOn()?.let(::openCard) ?: return false
    return setup.ruleset.agendaPoints(card) == AgendaPoints.ForVoters
}

/** Which agenda is on the table, to tell it from the one before or after. */
data class AgendaOnTable(val resolved: Int, val card: AgendaId?, val name: String)

/** Null while no agenda is open. */
fun GameState.onTable(): AgendaOnTable? = agenda.open?.let { AgendaOnTable(agenda.resolved.size, it.card, it.name) }

/** The laws in play, oldest first. */
fun GameState.laws(): List<Law> = agenda.laws

/** The points that leave with [law] when it is taken out of play, by seat. Empty for most laws. */
fun GameState.pointsLeaving(law: LawId): Map<SeatId, Int> {
    val revoked = removeLaw(law).filterIsInstance<VpRevoked>().map { it.grant }.toSet()
    return score.grants.filter { it.id in revoked }.groupBy { it.seat }
        .mapValues { (_, grants) -> grants.sumOf { it.points } }
        .filterValues { it > 0 }
}

/** Where the point of [law]'s card comes from; null for a card without one. */
internal fun GameState.pointOf(law: Law): VpSource? =
    law.card?.let(setup.ruleset::agenda)?.vpSourceId?.let(VpSource::Named)

/** The round the table passed [law] in, whoever holds it since. One that was never voted on has the round it came in. */
fun GameState.passedIn(law: Law): Int = votedIn(law)?.round ?: law.round

/** Whether a law in play has whoever picks a strategy card give it to another player. */
fun GameState.picksGivenAway(): Boolean =
    agenda.laws.any { setup.ruleset.givesPicksAway(it.card) && it.elected == Choice.For }

/**
 * The laws [seat] owns: those that elected it, and a card with a point of its own where it got that point last. Such a
 * card may have moved on from the player it elected, and who was elected before keeps the point without the card.
 */
fun GameState.lawsOwnedBy(seat: SeatId): List<Law> = agenda.laws.filter { law ->
    val source = pointOf(law)
    val holders = score.grants.filter { it.source == source }.groupBy { it.seat }
        .filterValues { grants -> grants.sumOf { it.points } > 0 }.keys
    val elected = (law.elected as? Choice.Player)?.seat
    val latest = score.grants.lastOrNull { it.source == source && it.points > 0 && it.seat in holders }?.seat
    elected != null && seat == (latest ?: elected)
}

/**
 * What can be voted for on the open agenda: For and Against, or every player. Where a name is elected, the names
 * voted for so far. Empty when no agenda is open.
 */
fun GameState.choices(): List<Choice> {
    val open = agenda.open ?: return emptyList()
    return when (open.kind) {
        AgendaOutcome.ForAgainst -> listOf(Choice.For, Choice.Against)

        AgendaOutcome.ElectPlayer -> seatsPlaying().map { Choice.Player(it.id) }

        AgendaOutcome.ElectPlanet,
        AgendaOutcome.ElectSecretObjective,
        AgendaOutcome.ElectLaw,
        AgendaOutcome.ElectStrategyCard,
        AgendaOutcome.HiddenAgenda,
        -> open.votes.mapNotNull { it.choice as? Choice.Named }.distinctBy { it.name.lowercase() }
    }
}

/** The secrets somebody still playing has scored, by name. */
internal fun GameState.scoredByAnyone(): List<String> =
    seatsPlaying().flatMap { scoredSecrets(it.id) }.map { it.name }.distinct().sorted()

/**
 * Names that contain [typed], to elect from: planets the card allows, strategy cards, secret objectives or the laws
 * in play. Empty for every other kind of agenda. The secrets are those somebody has scored; all of them while none is
 * recorded as scored.
 */
fun GameState.suggestions(typed: String): List<String> {
    val open = agenda.open ?: return emptyList()
    return electable(open).filter { it.contains(typed.trim(), ignoreCase = true) }
}

/** Every name [open] can elect; empty where it elects none. */
internal fun GameState.electable(open: OpenAgenda): List<String> {
    val rules = setup.ruleset
    return when (open.kind) {
        AgendaOutcome.ElectPlanet -> electablePlanets(openCard(open))

        AgendaOutcome.ElectStrategyCard -> rules.strategyCards().map { it.name }

        AgendaOutcome.ElectSecretObjective -> scoredByAnyone().ifEmpty {
            rules.objectives().filter { it.type == Objective.Type.Secret }.map { it.name }.sorted()
        }

        AgendaOutcome.ElectLaw -> agenda.laws.map { it.name }.distinct()

        AgendaOutcome.ForAgainst,
        AgendaOutcome.ElectPlayer,
        AgendaOutcome.HiddenAgenda,
        -> emptyList()
    }
}

/** The planets [card] lets the table elect, by name; without a card, any planet. Stations and planet cards never count. */
private fun GameState.electablePlanets(card: Agenda?): List<String> {
    val trait = card?.planetTrait
    val excludes = card?.planetExcludes.orEmpty()
    return setup.ruleset.planets()
        .filter { planet ->
            planet.kind == PlanetKind.Planet &&
                (trait == null || trait in planet.traits) &&
                !(PlanetExclusion.HomeSystem in excludes && planet.factionHome != null) &&
                !(PlanetExclusion.MecatolRex in excludes && planet.name == MECATOL_REX)
        }
        .map { it.name }
        .sorted()
}

/**
 * The votes of the open agenda per outcome. For and Against are always there on an agenda decided by them; anything
 * else appears once it is voted for.
 */
fun GameState.tally(): Map<Choice, Int> {
    val open = agenda.open ?: return emptyMap()
    val tally = mutableMapOf<Choice, Int>()
    if (open.kind == AgendaOutcome.ForAgainst) {
        tally[Choice.For] = 0
        tally[Choice.Against] = 0
    }
    open.votes.forEach { vote ->
        if (vote.choice != null) {
            val choice = tally.keys.firstOrNull { it.sameAs(vote.choice) } ?: vote.choice
            tally[choice] = tally.getOrDefault(choice, 0) + vote.votes
        }
    }
    return tally
}

/** The [tally], the most votes first; those with as many stay in its order. */
fun GameState.talliedChoices(): List<Pair<Choice, Int>> = tally().toList().sortedByDescending { (_, votes) -> votes }

/**
 * The outcomes with the most votes. Several mean a tie, which the speaker decides. Empty when nothing is on the
 * tally yet.
 */
fun GameState.leading(): List<Choice> {
    val tally = tally()
    val most = tally.values.maxOrNull()
    return tally.filterValues { it == most }.keys.toList()
}

/** Whether no votes are on the tally, also when everyone abstained. */
fun GameState.nobodyVoted(): Boolean = tally().values.all { it == 0 }

/** The outcome the votes decide. Null on a tie and when [nobodyVoted], though For and Against then both lead. */
fun GameState.decidedChoice(): Choice? = leading().singleOrNull().takeUnless { nobodyVoted() }

/** What this round's agenda phase has decided so far, oldest first. */
fun GameState.agendasThisRound(): List<Resolution> = agenda.resolved.filter { it.round == round.number }
