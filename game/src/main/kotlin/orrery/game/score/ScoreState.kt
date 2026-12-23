package orrery.game.score

import orrery.catalog.Ruleset
import orrery.game.GrantId
import orrery.game.SeatId
import orrery.game.event.GameEnded
import orrery.game.event.GameReopened
import orrery.game.event.ScoreEvent
import orrery.game.event.VpGranted
import orrery.game.event.VpRevoked
import orrery.game.log.Act
import orrery.game.log.Advice
import orrery.game.log.GameState
import orrery.game.log.plus
import orrery.game.setup.nameOf
import orrery.game.setup.seat

data class Grant(val id: GrantId, val seat: SeatId, val source: VpSource, val points: Int)

/**
 * [grants] are the live ones, oldest first. [lastGrant] was the highest id given out, also when revoked since.
 * [winner] is set while the game is over.
 */
data class ScoreState(
    val grants: List<Grant> = emptyList(),
    val lastGrant: GrantId = GrantId(0),
    val winner: SeatId? = null,
)

internal fun reduce(state: GameState, event: ScoreEvent, at: Long): ScoreState {
    val score = state.score
    return when (event) {
        is VpGranted -> if (state.seat(event.seat) != null && event.grant.number > score.lastGrant.number) {
            score.copy(
                grants = score.grants + Grant(event.grant, event.seat, event.source, event.points),
                lastGrant = event.grant,
            )
        } else {
            score
        }

        is VpRevoked -> score.copy(grants = score.grants.filter { it.id != event.grant })

        is GameEnded -> if (score.winner == null && state.seat(event.seat) != null) {
            score.copy(winner = event.seat)
        } else {
            score
        }

        GameReopened -> score.copy(winner = null)
    }
}

internal fun advise(state: GameState, ruleset: Ruleset, event: ScoreEvent): List<Advice> = emptyList()

internal fun summarize(state: GameState, event: ScoreEvent): String = when (event) {
    is VpGranted -> state.moved(event.seat, event)
    is VpRevoked -> state.score.grants.find { it.id == event.grant }?.let { state.moved(it.seat, event) }.orEmpty()
    is GameEnded -> "${state.nameOf(event.seat)} won"
    GameReopened -> "Game reopened"
}

/** What the table sees [event] do to the seat's score, which clamping can make less than the points recorded. */
private fun GameState.moved(seat: SeatId, event: ScoreEvent): String =
    "${nameOf(seat)} ${signed((this + Act(0, listOf(event))).points(seat) - points(seat))} VP"

private fun signed(points: Int) = if (points < 0) "−${-points}" else "+$points"
