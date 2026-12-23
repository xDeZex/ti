package orrery.game.score

import orrery.game.GrantId
import orrery.game.Seat
import orrery.game.SeatId
import orrery.game.log.GameState

data class Standing(val seat: Seat, val points: Int)

/** The sum of the seat's live grants, not below 0 and not above the target. */
fun GameState.points(seat: SeatId): Int = granted(seat).coerceIn(0, setup.ruleset.config.vpTarget)

/** Whether a winner has been declared and the game not reopened since. */
fun GameState.isOver(): Boolean = score.winner != null

/** Best first; equal scores in table order. */
fun GameState.standings(): List<Standing> =
    setup.seats.map { Standing(it, points(it.id)) }.sortedByDescending { it.points }

/** The id for the next `VpGranted`. An act with several grants counts on from it. */
fun GameState.nextGrant(): GrantId = GrantId(score.lastGrant.number + 1)

/** The unclamped sum. */
internal fun GameState.granted(seat: SeatId): Int = score.grants.filter { it.seat == seat }.sumOf { it.points }
