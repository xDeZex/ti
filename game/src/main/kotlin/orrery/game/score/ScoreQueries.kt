package orrery.game.score

import orrery.catalog.Objective
import orrery.catalog.ObjectiveId
import orrery.catalog.VpSourceEntry
import orrery.catalog.VpValue
import orrery.game.GrantId
import orrery.game.Seat
import orrery.game.SeatId
import orrery.game.log.GameState
import orrery.game.round.Phase
import orrery.game.round.initiativeOrder
import orrery.game.round.speaker

data class Standing(val seat: Seat, val points: Int)

/** The sum of the seat's live grants, not below 0 and not above the target. */
fun GameState.points(seat: SeatId): Int = granted(seat).coerceIn(0, setup.ruleset.config.vpTarget)

/** Whether a winner has been declared and the game not reopened since. */
fun GameState.isOver(): Boolean = score.winner != null

/** Best first; equal scores in table order. */
fun GameState.standings(): List<Standing> =
    setup.seats.map { Standing(it, points(it.id)) }.sortedByDescending { it.points }

/** Public objectives of this game's boxes that are still face down. */
fun GameState.unrevealed(): List<Objective> = setup.ruleset.objectives()
    .filter { it.type == Objective.Type.Public && it.id !in score.revealed }

/** The public objectives face up, in the order they were turned. */
fun GameState.revealedObjectives(): List<Objective> = score.revealed.mapNotNull { setup.ruleset.objective(it) }

fun GameState.objectiveName(id: ObjectiveId): String = setup.ruleset.objective(id)?.name ?: id.value

fun GameState.hasScored(seat: SeatId, objective: ObjectiveId): Boolean =
    score.grants.any { it.seat == seat && it.source == VpSource.Objective(objective) }

/** The secrets the seat has, scored or not. One until told otherwise, and never fewer than it has scored. */
fun GameState.secretCount(seat: SeatId): Int = maxOf(score.secretCounts[seat] ?: 1, scoredSecrets(seat).size)

fun GameState.scoredSecrets(seat: SeatId): List<Objective> = ledger(seat)
    .mapNotNull { grant -> (grant.source as? VpSource.Objective)?.let { setup.ruleset.objective(it.id) } }
    .filter { it.type == Objective.Type.Secret }
    .distinct()

/** The secret objectives of this game's boxes. */
fun GameState.secretObjectives(): List<Objective> =
    setup.ruleset.objectives().filter { it.type == Objective.Type.Secret }

/** The seat's live grants, oldest first. */
fun GameState.ledger(seat: SeatId): List<Grant> = score.grants.filter { it.seat == seat }

fun GameState.sourceName(source: VpSource): String = when (source) {
    is VpSource.Objective -> objectiveName(source.id)
    VpSource.Custodians -> "Custodians"
    VpSource.Imperial -> "Imperial"
    is VpSource.Named -> setup.ruleset.vpSource(source.id)?.name ?: source.id.value
    is VpSource.Manual -> source.note.ifEmpty { "By hand" }
}

private val OBJECTIVE_SOURCES = setOf("public_objective", "secret_objective")

/** The sources points can be added from by name; objectives are scored by card instead. */
fun GameState.addableSources(): List<VpSourceEntry> =
    setup.ruleset.vpSources().filter { it.vp != VpValue.Fixed(0) && it.id.value !in OBJECTIVE_SOURCES }

/** Whether the point can move to another seat or be lost. */
fun GameState.isMovable(grant: Grant): Boolean =
    grant.source is VpSource.Named && setup.ruleset.vpSource(grant.source.id)?.losable == true

/** Someone has taken the custodians token, so there are agenda phases from now on. */
fun GameState.custodiansTaken(): Boolean = score.grants.any { it.source == VpSource.Custodians && it.points > 0 }

/**
 * Who would win if the game ended now; null once it has ended or while nobody is at the target. The earliest to
 * arrive wins; among those arriving together, the first in initiative, in the agenda phase in speaker order. One
 * status phase's points count as together: they are scored in initiative order, in whatever order they are tapped.
 */
fun GameState.contender(): SeatId? {
    if (isOver()) return null
    val order = if (round.phase == Phase.Agenda) speakerOrder() else initiativeOrder()
    // minByOrNull keeps the first of equals, so the order breaks ties.
    return order.mapNotNull { seat -> arrival(seat)?.let { seat to it } }.minByOrNull { it.second }?.first
}

/** When the seat got to the target it is still at. */
private fun GameState.arrival(seat: SeatId): Long? {
    var sum = 0
    var since: Grant? = null
    ledger(seat).forEach {
        sum += it.points
        since = if (sum >= setup.ruleset.config.vpTarget) since ?: it else null
    }
    return since?.let { reached ->
        if (reached.phase != Phase.Status) return reached.at
        score.grants.filter { it.phase == Phase.Status && it.round == reached.round }.minOf { it.at }
    }
}

/** Clockwise from the speaker, whatever cards are held. */
private fun GameState.speakerOrder(): List<SeatId> =
    generateSequence(speaker()) { it.clockwise(setup.seats.size) }.take(setup.seats.size).toList()

private const val PUBLIC_DECK = 10

/** Whether every public objective of the deck has been turned up, so that the next reveal ends the game. */
fun GameState.deckSpent(): Boolean = score.revealed.size >= PUBLIC_DECK

/** The seat with the most points, the first in initiative among equals. */
fun GameState.leader(): SeatId = initiativeOrder().maxByOrNull { points(it) } ?: speaker()

/** The id for the next `VpGranted`. An act with several grants counts on from it. */
fun GameState.nextGrant(): GrantId = GrantId(score.lastGrant.number + 1)

/** The unclamped sum. */
internal fun GameState.granted(seat: SeatId): Int = score.grants.filter { it.seat == seat }.sumOf { it.points }
