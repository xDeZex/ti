package orrery.game.score

import orrery.catalog.imperialRiderSource
import orrery.game.GrantId
import orrery.game.SeatId
import orrery.game.event.VpGranted
import orrery.game.log.GameState
import orrery.game.round.Phase

internal fun GameState.granted(event: VpGranted, at: Long): ScoreState {
    val before = points(event.seat)
    val sum = if (event.capped) shown(before + event.points) else score.sum(event.seat) + event.points
    val moved = shown(sum) - before
    val grant = Grant(
        event.grant,
        event.seat,
        event.source,
        event.points,
        event.round?.takeIf { it in 1..round.number } ?: round.number,
        round.phase,
        at,
        moved,
        event.capped,
    )
    val given = score.copy(grants = score.grants + grant, lastGrant = event.grant)
    // One that changes nothing leaves the track alone, also where a lowered target hides a part of the sum.
    return if (event.capped && moved == 0) given else given.marked(this, event.seat, sum, at, isRider(event.source))
}

private fun GameState.isRider(source: VpSource): Boolean =
    round.phase == Phase.Agenda && source == VpSource.Named(setup.ruleset.imperialRiderSource())

/**
 * The score without [grant]. A card that leaves the player costs its points there and then. Anything else is a mistake
 * taken back: the track becomes what it would have been, so that it does not change when the target was reached.
 */
internal fun GameState.withdrawn(grant: Grant, at: Long): ScoreState {
    val left = score.copy(grants = score.grants - grant)
    val track = score.track(grant.seat)
    val before = points(grant.seat)
    return when {
        !grant.capped -> left.withTrack(grant.seat, track.from(grant.id) { it - grant.points })

        isMovable(grant) && grant.points > 0 -> {
            val sum = shown(before - grant.points)
            if (sum == before) left else left.marked(this, grant.seat, sum, at)
        }

        grant.moved == 0 -> left

        else -> left.withTrack(grant.seat, track.from(grant.id) { shown(shown(it) - grant.moved) })
    }
}

/** [seat]'s score back at 0, if no grant is left to account for it. */
internal fun ScoreState.emptied(seat: SeatId): ScoreState {
    if (sum(seat) == 0 || grants.any { it.seat == seat }) return this
    val track = track(seat)
    return withTrack(seat, track.dropLast(1) + track.last().copy(sum = 0))
}

private fun ScoreState.marked(state: GameState, seat: SeatId, sum: Int, at: Long, rider: Boolean = false): ScoreState =
    withTrack(seat, track(seat) + Mark(sum, lastGrant, state.round.number, state.round.phase, at, rider))

private fun ScoreState.withTrack(seat: SeatId, track: List<Mark>) = copy(tracks = tracks + (seat to track))

/** The marks with the sums from that of [grant] on changed. */
private fun List<Mark>.from(grant: GrantId, change: (Int) -> Int): List<Mark> =
    map { if (it.grant.number >= grant.number) it.copy(sum = change(it.sum)) else it }
