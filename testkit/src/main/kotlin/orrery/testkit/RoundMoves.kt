package orrery.testkit

import orrery.game.event.Passed
import orrery.game.event.PhaseEntered
import orrery.game.event.TurnEnded
import orrery.game.round.Phase
import orrery.game.round.endTurn
import orrery.game.round.nextRound
import orrery.game.round.pass

internal val roundMoves = Moves(
    sensible = listOf(
        { endTurn() },
        { pass() },
        { nextRound() },
    ),
    senseless = listOf(
        { random -> listOf(TurnEnded(strangeSeat(random))) },
        { random -> listOf(Passed(strangeSeat(random))) },
        { random -> listOf(PhaseEntered(Phase.entries.random(random))) },
    ),
)
