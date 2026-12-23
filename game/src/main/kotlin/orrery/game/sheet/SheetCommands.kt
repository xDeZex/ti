package orrery.game.sheet

import orrery.catalog.TechId
import orrery.game.SeatId
import orrery.game.event.CounterSet
import orrery.game.event.GameEvent
import orrery.game.event.TechGained
import orrery.game.event.TechLost
import orrery.game.log.GameState

/** Moves a counter by [change], not below 0; nothing when it cannot move. */
fun GameState.adjustCounter(seat: SeatId, counter: Counter, change: Int): List<GameEvent> {
    val now = count(seat, counter)
    val then = maxOf(0, now + change)
    return if (then == now) emptyList() else listOf(CounterSet(seat, counter, then))
}

/** Nothing when the seat has it already. */
fun GameState.gainTech(seat: SeatId, tech: TechId): List<GameEvent> =
    if (tech in ownedTechs(seat)) emptyList() else listOf(TechGained(seat, tech))

fun GameState.loseTech(seat: SeatId, tech: TechId): List<GameEvent> =
    if (tech in ownedTechs(seat)) listOf(TechLost(seat, tech)) else emptyList()
