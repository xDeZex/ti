package orrery.testkit

import kotlin.random.Random
import kotlin.random.nextInt
import orrery.game.SeatId
import orrery.game.event.GameEvent
import orrery.game.log.GameState

/** One kind of tap. */
internal typealias Move = GameState.(random: Random) -> List<GameEvent>

/**
 * The random moves of one event family, so that the invariants cover it. [sensible] is what players can do, through
 * the commands; [senseless] holds every event the family defines, mostly where it makes no sense.
 */
internal class Moves(val sensible: List<Move> = emptyList(), val senseless: List<Move> = emptyList())

internal fun GameState.anySeat(random: Random) = setup.seats.random(random).id

/** A seat that may well not be at the table. */
internal fun strangeSeat(random: Random) = SeatId(random.nextInt(-1..9))
