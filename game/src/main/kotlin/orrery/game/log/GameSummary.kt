package orrery.game.log

import orrery.catalog.Catalog
import orrery.catalog.VpSourceId
import orrery.game.SeatId
import orrery.game.clock.initial
import orrery.game.clock.phaseTime
import orrery.game.clock.runningFor
import orrery.game.clock.seatTime
import orrery.game.clock.tally
import orrery.game.clock.timerAt
import orrery.game.event.VpGranted
import orrery.game.round.Phase
import orrery.game.score.Grant
import orrery.game.score.VpSource
import orrery.game.score.isSecret
import orrery.game.score.ledger
import orrery.game.score.points
import orrery.game.score.shown

/**
 * What the table saw at the end of [round]; for the last round of an unfinished game, what it sees now. A point put right
 * in a later round is with whoever has it since, from the round it was scored in.
 */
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
 * What the turn timer saw of one seat.
 *
 * @property averageTurn over [turns]; 0 without one
 * @property fromBank what the seat's decisions took from its bank
 * @property over how long they took beyond allowance and bank
 */
data class TimerStats(val turns: Int, val averageTurn: Long, val longestTurn: Long, val fromBank: Long, val over: Long)

/**
 * The end of a game in numbers. Times are in milliseconds.
 *
 * @property rounds every round begun, oldest first
 * @property roundTime per round in [rounds], oldest first; together as long as all of [phaseTime]
 * @property sources per seat; each seat's rows add up to its `points()`
 * @property seatTime per seat, how long it had the move; every seat has an entry
 * @property phaseTime per phase, all time in it, whether or not a seat had the move
 * @property timer per seat; null when the game never had a turn timer. It counts only while the timer is on
 */
data class GameSummary(
    val rounds: List<RoundScores>,
    val roundTime: Map<Int, Long>,
    val sources: Map<SeatId, List<SourcePoints>>,
    val seatTime: Map<SeatId, Long>,
    val phaseTime: Map<Phase, Long>,
    val timer: Map<SeatId, TimerStats>?,
)

/** The summary of [log]. Times are the clock's; the time since the last act counts when [now] is given. */
fun gameSummary(catalog: Catalog, log: GameLog, now: Long? = null): GameSummary {
    var state = initial(catalog, log)
    val rounds = mutableListOf<RoundScores>()
    val roundTime = mutableMapOf<Int, Long>()
    fun took(millis: Long) = roundTime.merge(state.round.number, millis, Long::plus)
    log.liveActs.forEach { act ->
        // Event by event, because one act can give points and begin the next round.
        var within = state
        act.events.forEach { event ->
            val next = within + Act(act.at, listOf(event))
            if (next.round.number != within.round.number) rounds += within.scores()
            if (event is VpGranted) within.putRight(next)?.let { to -> rounds.replaceAll { within.moving(it, to) } }
            within = next
        }
        // What the clocks take in with an act is the time before it, so it is the round's that the act found.
        val after = state + act
        took(after.counted() - state.counted())
        state = after
    }
    rounds += state.scores()

    val seats = state.setup.seats.map { it.id }
    val until = now ?: state.clock.lastAt ?: 0L
    took(state.runningFor(until))
    return GameSummary(
        rounds = rounds,
        roundTime = roundTime,
        sources = seats.associateWith { state.pointsBySource(it) },
        seatTime = seats.associateWith { state.seatTime(it, until) },
        phaseTime = Phase.entries.associateWith { state.phaseTime(it, until) },
        // The turn timer needs the whole log, not only its live acts.
        timer = fold(catalog, log).timerStats(seats, until),
    )
}

private fun GameState.timerStats(seats: List<SeatId>, now: Long): Map<SeatId, TimerStats>? {
    val timer = timerAt(now)
    if (timer.banks.isEmpty()) return null
    return seats.associateWith { seat ->
        val tally = timer.tally(seat)
        TimerStats(
            turns = tally.turns,
            averageTurn = if (tally.turns == 0) 0 else tally.turnTime / tally.turns,
            longestTurn = tally.longestTurn,
            fromBank = tally.fromBank,
            over = tally.over,
        )
    }
}

/** The grant that led from this state to [next], where it counts for a round gone by. */
private fun GameState.putRight(next: GameState): Grant? =
    next.score.grants.lastOrNull()?.takeIf { it.id.number > score.lastGrant.number && it.round < round.number }

/** [scores] of a round gone by with the point of [to], from its round on, in place of the one just taken back. */
private fun GameState.moving(scores: RoundScores, to: Grant): RoundScores {
    if (scores.round < to.round) return scores
    val from = score.unticked?.grant?.takeIf { it.source == to.source && it.round == to.round }
    fun Map<SeatId, Int>.moved(seat: SeatId, by: Int) = this + (seat to shown(getValue(seat) + by))
    val less = from?.let { scores.points.moved(it.seat, -it.moved) } ?: scores.points
    return scores.copy(points = less.moved(to.seat, to.moved))
}

/** All the time on the clocks, up to the latest act. */
private fun GameState.counted() = clock.phases.values.sum()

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
    is VpSource.Objective -> if (setup.ruleset.objective(source.id)?.let { isSecret(it) } == true) {
        PointsFrom.SecretObjectives
    } else {
        PointsFrom.PublicObjectives
    }

    VpSource.Custodians -> PointsFrom.Custodians

    VpSource.Imperial -> PointsFrom.Imperial

    is VpSource.Named -> PointsFrom.Named(source.id)

    is VpSource.Manual -> PointsFrom.ByHand
}
