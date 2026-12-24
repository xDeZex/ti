package orrery.game.agenda

import orrery.catalog.givesOneVoteEach
import orrery.catalog.votesPerPlayer
import orrery.game.SeatId
import orrery.game.log.GameState
import orrery.game.setup.seatsPlaying
import orrery.game.sheet.faction
import orrery.game.sheet.planetValues
import orrery.game.sheet.sheet

/**
 * The votes [seat] is likely to have, as a start for the number to be cast. Null when its planets are not tracked: home
 * planets come with the faction, so only a planet taken, lost or exhausted counts as tracking.
 *
 * It is the influence of the ready planets, but no more than that of all of them less what the seat has voted this
 * round. So votes count as spent whether or not the planets were marked exhausted, and never twice. Never below 0. A
 * faction's [factionVotes] come on top of any vote and are no influence, also in what was cast earlier.
 *
 * Under [oneVoteEach] it is 1 for every seat, tracked or not.
 */
fun GameState.votesFromPlanets(seat: SeatId): Int? {
    if (oneVoteEach()) return 1
    val sheet = sheet(seat)
    if (sheet.planets.isEmpty() && sheet.planetsLost.isEmpty()) return null
    val extra = factionVotes(seat)
    val spent = agendasThisRound().sumOf { resolution ->
        resolution.votes.filter { it.seat == seat }.sumOf { maxOf(0, it.votes - extra) }
    }
    val ready = planetValues(seat, readyOnly = true).influence
    val influence = maxOf(0, minOf(ready, planetValues(seat).influence - spent))
    return if (influence == 0) 0 else influence + extra
}

/** Whether a law in play gives everyone exactly one vote. */
fun GameState.oneVoteEach(): Boolean =
    agenda.laws.any { setup.ruleset.givesOneVoteEach(it.card) && it.elected == Choice.For }

/** What the seat's faction adds to any vote it casts. */
fun GameState.factionVotes(seat: SeatId): Int = setup.ruleset.votesPerPlayer(faction(seat)?.id) * seatsPlaying().size
