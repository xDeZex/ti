package orrery.game.agenda

import orrery.game.SeatId
import orrery.game.log.GameState
import orrery.game.sheet.planetValues
import orrery.game.sheet.sheet

/**
 * The votes [seat] is likely to have from its planets, as a start for the number to be cast. Null when its planets
 * are not tracked: home planets come with the faction, so only a planet taken, lost or exhausted counts as tracking.
 *
 * It is the influence of the ready planets, but no more than that of all of them less what the seat has voted this
 * round. So votes count as spent whether or not the planets were marked exhausted, and never twice. Never below 0.
 */
fun GameState.votesFromPlanets(seat: SeatId): Int? {
    val sheet = sheet(seat)
    if (sheet.planets.isEmpty() && sheet.planetsLost.isEmpty()) return null
    val spent = agendasThisRound().sumOf { resolution ->
        resolution.votes.filter { it.seat == seat }.sumOf { it.votes }
    }
    val ready = planetValues(seat, readyOnly = true).influence
    return maxOf(0, minOf(ready, planetValues(seat).influence - spent))
}
