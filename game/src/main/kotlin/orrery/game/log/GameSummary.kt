package orrery.game.log

import orrery.catalog.Catalog
import orrery.catalog.Objective
import orrery.catalog.VpSourceId
import orrery.game.SeatId
import orrery.game.agenda.voter
import orrery.game.round.Phase
import orrery.game.round.activeSeat
import orrery.game.round.pickingSeat
import orrery.game.score.VpSource
import orrery.game.score.isOver
import orrery.game.score.ledger
import orrery.game.score.points

/** What the table saw at the end of [round]; for the last round of an unfinished game, what it sees now. */
data class RoundScores(val round: Int, val points: Map<SeatId, Int>)

/** A row of the points by source. */
sealed interface PointsFrom {
    data object PublicObjectives : PointsFrom

    data object SecretObjectives : PointsFrom

    data object Custodians : PointsFrom

    data object Imperial : PointsFrom

    data class Named(val id: VpSourceId) : PointsFrom

    data object ByHand : PointsFrom

    /**
     * Not a source: what keeping the score between 0 and the target takes from, or adds to, the sum of the grants.
     */
    data object Limit : PointsFrom
}

data class SourcePoints(val from: PointsFrom, val points: Int)

/**
 * The end of a game in numbers. Times are in milliseconds.
 *
 * @property rounds every round begun, oldest first
 * @property sources per seat; each seat's rows add up to its `points()`
 * @property seatTime per seat, the time the table waited for it; every seat has an entry
 * @property phaseTime per phase, all time in it, whether or not a seat was on the clock
 */
data class GameSummary(
    val rounds: List<RoundScores>,
    val sources: Map<SeatId, List<SourcePoints>>,
    val seatTime: Map<SeatId, Long>,
    val phaseTime: Map<Phase, Long>,
)

/**
 * The summary of the live acts, in one pass.
 *
 * Time: the interval from one live act to the next belongs to the situation the earlier one left behind. It counts for
 * that phase, and for the seat that was then on the clock: the one picking a strategy card, the active seat (also
 * while others do its secondaries), or the next voter on an open agenda. Otherwise no seat gets it. Time spent on acts
 * that were later undone therefore goes to whoever was on the clock before them. Time while the game was over counts
 * nowhere. Nothing else is left out or cut short, so a break, also one of days, counts in full; only a clock that was
 * set back counts as no time. The interval since the last act counts when [now] is given.
 */
fun gameSummary(catalog: Catalog, acts: List<Act>, now: Long? = null): GameSummary {
    var state = GameState.initial(catalog)
    var since: Long? = null
    val rounds = mutableListOf<RoundScores>()
    val seatTime = mutableMapOf<SeatId, Long>()
    val phaseTime = mutableMapOf<Phase, Long>()

    fun countUntil(at: Long) {
        val start = since ?: return
        val clock = state.clockRunning() ?: return
        val spent = (at - start).coerceAtLeast(0)
        phaseTime[clock.phase] = (phaseTime[clock.phase] ?: 0L) + spent
        clock.seat?.let { seatTime[it] = (seatTime[it] ?: 0L) + spent }
    }

    acts.forEach { act ->
        countUntil(act.at)
        // Event by event, because one act can give points and begin the next round.
        act.events.forEach { event ->
            val next = state + Act(act.at, listOf(event))
            if (next.round.number != state.round.number) rounds += state.scores()
            state = next
        }
        since = act.at
    }
    now?.let(::countUntil)
    rounds += state.scores()

    val seats = state.setup.seats.map { it.id }
    return GameSummary(
        rounds = rounds,
        sources = seats.associateWith { state.pointsBySource(it) },
        seatTime = seats.associateWith { seatTime[it] ?: 0L },
        phaseTime = Phase.entries.associateWith { phaseTime[it] ?: 0L },
    )
}

private data class OnTheClock(val phase: Phase, val seat: SeatId?)

/** Null while time does not count. A pause, once there is one, belongs here. */
private fun GameState.clockRunning(): OnTheClock? {
    if (isOver()) return null
    val seat = when (round.phase) {
        Phase.Strategy -> pickingSeat()
        Phase.Action -> activeSeat()
        Phase.Status -> null
        Phase.Agenda -> voter()
    }
    return OnTheClock(round.phase, seat)
}

private fun GameState.scores() = RoundScores(round.number, setup.seats.associate { it.id to points(it.id) })

private fun GameState.pointsBySource(seat: SeatId): List<SourcePoints> {
    val rows = ledger(seat)
        .groupBy { from(it.source) }
        .map { (from, grants) -> SourcePoints(from, grants.sumOf { it.points }) }
        .filter { it.points != 0 }
    val limit = points(seat) - rows.sumOf { it.points }
    return if (limit == 0) rows else rows + SourcePoints(PointsFrom.Limit, limit)
}

private fun GameState.from(source: VpSource): PointsFrom = when (source) {
    is VpSource.Objective -> if (setup.ruleset.objective(source.id)?.type == Objective.Type.Secret) {
        PointsFrom.SecretObjectives
    } else {
        PointsFrom.PublicObjectives
    }

    VpSource.Custodians -> PointsFrom.Custodians

    VpSource.Imperial -> PointsFrom.Imperial

    is VpSource.Named -> PointsFrom.Named(source.id)

    is VpSource.Manual -> PointsFrom.ByHand
}
