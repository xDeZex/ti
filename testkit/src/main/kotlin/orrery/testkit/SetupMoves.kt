package orrery.testkit

import kotlin.random.nextInt
import orrery.game.event.GameCreated
import orrery.game.setup.SEAT_COUNTS
import orrery.game.setup.defaultSeats

internal val setupMoves = Moves(
    senseless = listOf(
        // A second creation, or the first of a log that has lost its own; the target may be a damaged one.
        { random ->
            val ruleset = BASE_GAME.copy(vpTarget = random.nextInt(-1..14))
            listOf(GameCreated(defaultSeats(SEAT_COUNTS.random(random)), ruleset, strangeSeat(random)))
        },
    ),
)
