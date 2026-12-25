package orrery.game.score

import orrery.catalog.ObjectiveId
import orrery.game.GrantId
import orrery.game.SeatId
import orrery.game.event.GameEnded
import orrery.game.event.GameReopened
import orrery.game.event.ObjectiveRemoved
import orrery.game.event.ObjectiveRevealed
import orrery.game.event.ScoreEvent
import orrery.game.event.SecretCountSet
import orrery.game.event.VpGranted
import orrery.game.event.VpRevoked
import orrery.game.log.GameState
import orrery.game.round.Phase
import orrery.game.round.TurnId
import orrery.game.round.turnId
import orrery.game.setup.seat

/**
 * [points] are as given, and [moved] is how far they took the score the table sees. [round], [phase] and [at] say when
 * the point was given; only [round] is an earlier one where the point was put right since. [capped] is that of the
 * `VpGranted`.
 */
data class Grant(
    val id: GrantId,
    val seat: SeatId,
    val source: VpSource,
    val points: Int,
    val round: Int,
    val phase: Phase,
    val at: Long,
    val moved: Int,
    val capped: Boolean,
)

/**
 * A step of a seat's score: the [sum] it came to in [round] and [phase], at the time [at]. The sum can lie past 0 and
 * the target, as a grant that is not capped takes it there and the target can be edited. [grant] is the one that made
 * the step or, where a card was lost, the last one before it. With [rider] it was a rider's point on an agenda, which comes
 * after what the card itself moves in the same act.
 */
data class Mark(val sum: Int, val grant: GrantId, val round: Int, val phase: Phase, val at: Long, val rider: Boolean)

/** The [grant] of an objective that was taken back in [phase] and [turn]. */
data class Unticked(val grant: Grant, val phase: Phase, val turn: TurnId)

/**
 * [grants] are the live ones, oldest first. [lastGrant] was the highest id given out, also when revoked since.
 * [revealed] are the public objectives face up, in the order they were turned. [secretCounts] holds the seats whose
 * count was set. [winner] is set while the game is over; [behind] where the table stopped before the rules ended it, and
 * is how many points the best of the others then had more than the winner. [tracks] holds the way each seat's score has
 * come, oldest first. [unticked] is the objective the last event took back, while nothing about points has come since.
 */
data class ScoreState(
    val grants: List<Grant> = emptyList(),
    val lastGrant: GrantId = GrantId(0),
    val revealed: List<ObjectiveId> = emptyList(),
    val secretCounts: Map<SeatId, Int> = emptyMap(),
    val winner: SeatId? = null,
    val behind: Int? = null,
    val tracks: Map<SeatId, List<Mark>> = emptyMap(),
    val unticked: Unticked? = null,
) {
    internal fun track(seat: SeatId): List<Mark> = tracks[seat].orEmpty()

    internal fun sum(seat: SeatId): Int = track(seat).lastOrNull()?.sum ?: 0
}

internal fun reduce(state: GameState, event: ScoreEvent, at: Long): ScoreState =
    scored(state, event, at).copy(unticked = (event as? VpRevoked)?.let(state::unticked))

private fun GameState.unticked(event: VpRevoked): Unticked? =
    score.grants.find { it.id == event.grant && it.source is VpSource.Objective }
        ?.let { Unticked(it, round.phase, turnId()) }

private fun scored(state: GameState, event: ScoreEvent, at: Long): ScoreState {
    val score = state.score
    return when (event) {
        is VpGranted -> if (state.seat(event.seat) != null && event.grant.number > score.lastGrant.number) {
            state.granted(event, at)
        } else {
            score
        }

        is VpRevoked -> score.grants.find { it.id == event.grant }
            ?.let { grant -> state.withdrawn(grant, at).let { if (event.emptied) it.emptied(grant.seat) else it } }
            ?: score

        is ObjectiveRevealed -> if (event.objective in score.revealed) {
            score
        } else {
            score.copy(revealed = score.revealed + event.objective)
        }

        is ObjectiveRemoved -> score.copy(revealed = score.revealed - event.objective)

        is SecretCountSet -> if (state.seat(event.seat) != null && event.count >= 0) {
            score.copy(secretCounts = score.secretCounts + (event.seat to event.count))
        } else {
            score
        }

        is GameEnded -> if (score.winner == null && state.seat(event.seat) != null) {
            val early = event.seat !in state.winnerChoices().seats
            score.copy(winner = event.seat, behind = if (early) state.behind(event.seat) else null)
        } else {
            score
        }

        GameReopened -> score.copy(winner = null, behind = null)
    }
}
