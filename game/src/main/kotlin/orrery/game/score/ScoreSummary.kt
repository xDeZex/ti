package orrery.game.score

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
import orrery.game.log.after
import orrery.game.setup.nameOf

internal fun summarize(state: GameState, event: ScoreEvent): String = when (event) {
    is VpGranted -> when (val source = event.source) {
        is VpSource.Objective -> {
            val plot = if (event.points == 0) " for a plot card" else ""
            "${state.nameOf(event.seat)} scored ${state.objectiveName(source.id)}$plot"
        }

        else -> state.moved(event.seat, event, source)
    }

    is VpRevoked -> state.score.grants.find { it.id == event.grant }?.let { state.revoked(it, event) }.orEmpty()

    is ObjectiveRevealed -> "Revealed ${state.objectiveName(event.objective)}"

    is ObjectiveRemoved -> "Removed ${state.objectiveName(event.objective)}"

    is SecretCountSet ->
        "${state.nameOf(event.seat)} has ${event.count} ${if (event.count == 1) "secret" else "secrets"}"

    is GameEnded -> "${state.nameOf(event.seat)} won"

    GameReopened -> "Game reopened"
}

private fun GameState.revoked(grant: Grant, event: ScoreEvent): String = when (val source = grant.source) {
    is VpSource.Objective -> "${nameOf(grant.seat)} unscored ${objectiveName(source.id)}"
    else -> moved(grant.seat, event, source)
}

/**
 * What the table sees [event] do to the seat's score, which clamping can make less than the points recorded. A point
 * given by hand is just "VP", the others are named after their source.
 */
private fun GameState.moved(seat: SeatId, event: ScoreEvent, source: VpSource): String {
    val what = if (source is VpSource.Manual) "VP" else sourceName(source)
    return "${nameOf(seat)} ${signed(after(listOf(event)).points(seat) - points(seat))} $what"
}

private fun signed(points: Int) = if (points < 0) "−${-points}" else "+$points"
