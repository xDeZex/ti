package orrery.game.round

import orrery.game.SeatId
import orrery.game.log.GameState
import orrery.game.score.isOver

/** The seat that holds the speaker token. */
fun GameState.speaker(): SeatId = setup.firstSpeaker

/** Every seat in the order turns are taken: clockwise from the speaker, as long as no strategy cards are held. */
fun GameState.initiativeOrder(): List<SeatId> =
    generateSequence(speaker()) { it.clockwise(setup.seats.size) }.take(setup.seats.size).toList()

/** Whose turn it is. Null outside the action phase, once everyone has passed and once the game is over. */
fun GameState.activeSeat(): SeatId? =
    if (round.phase == Phase.Action && !isOver()) following(round.lastTurn).firstOrNull() else null

/** Who comes after the active seat. Null when that is nobody else. */
fun GameState.nextSeat(): SeatId? = activeSeat()?.let { active -> following(active).firstOrNull { it != active } }

/** The seats still in the round, starting after [seat] and ending with it. */
private fun GameState.following(seat: SeatId?): List<SeatId> {
    val order = initiativeOrder()
    val start = if (seat == null) 0 else order.indexOf(seat) + 1
    return (order.drop(start) + order.take(start)).filter { it !in round.passed }
}
