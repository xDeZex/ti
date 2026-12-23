package orrery.game.agenda

import orrery.catalog.Agenda
import orrery.catalog.AgendaOutcome
import orrery.catalog.AgendaPoints
import orrery.catalog.Objective
import orrery.catalog.PlanetExclusion
import orrery.catalog.PlanetKind
import orrery.catalog.agendaPoints
import orrery.catalog.mayVote
import orrery.catalog.votesFirst
import orrery.game.SeatId
import orrery.game.log.GameState
import orrery.game.round.speaker
import orrery.game.setup.seat

/** A round has this many agendas; a card can add more. */
const val AGENDAS_PER_ROUND = 2

private const val MECATOL_REX = "Mecatol Rex"

/** Clockwise from the speaker's left, the speaker last, as far as no faction says otherwise. */
fun GameState.votingOrder(): List<SeatId> {
    val rules = setup.ruleset
    val speaker = speaker()
    val (first, rest) = generateSequence(speaker.clockwise(setup.seats.size)) { it.clockwise(setup.seats.size) }
        .take(setup.seats.size)
        .filter { rules.mayVote(seat(it)?.faction) }
        .partition { rules.votesFirst(seat(it)?.faction) }
    return first + rest
}

/** Whose vote is next. Null when no agenda is open or everyone has voted. */
fun GameState.voter(): SeatId? {
    val open = agenda.open ?: return null
    return votingOrder().firstOrNull { seat -> open.votes.none { it.seat == seat } }
}

/** The seats whose faction does not vote and that have not voted anyway on the open agenda, in table order. */
fun GameState.nonVoters(): List<SeatId> {
    val open = agenda.open ?: return emptyList()
    return setup.seats
        .filter { seat -> !setup.ruleset.mayVote(seat.faction) && open.votes.none { it.seat == seat.id } }
        .map { it.id }
}

/** The cards this game can draw whose name contains [search], by name. */
fun GameState.agendaCards(search: String = ""): List<Agenda> =
    setup.ruleset.agendas().filter { it.name.contains(search.trim(), ignoreCase = true) }.sortedBy { it.name }

/** The catalog card of [open], when it was picked from there. */
internal fun GameState.openCard(open: OpenAgenda): Agenda? = open.card?.let(setup.ruleset::agenda)

/** Whether resolving the open agenda gives a point to whoever controls the elected planet, who must be named. */
fun GameState.needsPointFor(): Boolean {
    val card = agenda.open?.let(::openCard) ?: return false
    return setup.ruleset.agendaPoints(card) == AgendaPoints.PlanetController
}

/** The laws in play, oldest first. */
fun GameState.laws(): List<Law> = agenda.laws

/**
 * What can be voted for on the open agenda: For and Against, or every player. Where a name is elected, the names
 * voted for so far. Empty when no agenda is open.
 */
fun GameState.choices(): List<Choice> {
    val open = agenda.open ?: return emptyList()
    return when (open.kind) {
        AgendaOutcome.ForAgainst -> listOf(Choice.For, Choice.Against)

        AgendaOutcome.ElectPlayer -> setup.seats.map { Choice.Player(it.id) }

        AgendaOutcome.ElectPlanet,
        AgendaOutcome.ElectSecretObjective,
        AgendaOutcome.ElectLaw,
        AgendaOutcome.ElectStrategyCard,
        AgendaOutcome.HiddenAgenda,
        -> open.votes.mapNotNull { it.choice as? Choice.Named }.distinct()
    }
}

/**
 * Names that contain [typed], to elect from: planets the card allows, strategy cards, secret objectives or the laws
 * in play. Empty for every other kind of agenda.
 */
fun GameState.suggestions(typed: String): List<String> {
    val open = agenda.open ?: return emptyList()
    val rules = setup.ruleset
    val names = when (open.kind) {
        AgendaOutcome.ElectPlanet -> electablePlanets(openCard(open))

        AgendaOutcome.ElectStrategyCard -> rules.strategyCards().map { it.name }

        AgendaOutcome.ElectSecretObjective ->
            rules.objectives().filter { it.type == Objective.Type.Secret }.map { it.name }.sorted()

        AgendaOutcome.ElectLaw -> agenda.laws.map { it.name }.distinct()

        AgendaOutcome.ForAgainst,
        AgendaOutcome.ElectPlayer,
        AgendaOutcome.HiddenAgenda,
        -> emptyList()
    }
    return names.filter { it.contains(typed.trim(), ignoreCase = true) }
}

/** The planets [card] lets the table elect, by name; without a card, any planet. Space stations never count. */
private fun GameState.electablePlanets(card: Agenda?): List<String> {
    val trait = card?.planetTrait
    val excludes = card?.planetExcludes.orEmpty()
    return setup.ruleset.planets()
        .filter { planet ->
            planet.kind != PlanetKind.SpaceStation &&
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
        if (vote.choice != null) tally[vote.choice] = tally.getOrDefault(vote.choice, 0) + vote.votes
    }
    return tally
}

/**
 * The outcomes with the most votes. Several mean a tie, which the speaker decides. Empty when nothing is on the
 * tally yet.
 */
fun GameState.leading(): List<Choice> {
    val tally = tally()
    val most = tally.values.maxOrNull()
    return tally.filterValues { it == most }.keys.toList()
}

/** What this round's agenda phase has decided so far, oldest first. */
fun GameState.agendasThisRound(): List<Resolution> = agenda.resolved.filter { it.round == round.number }
