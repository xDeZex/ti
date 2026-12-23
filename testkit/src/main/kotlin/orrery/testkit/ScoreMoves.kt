package orrery.testkit

import kotlin.random.Random
import kotlin.random.nextInt
import orrery.game.GrantId
import orrery.game.event.GameEnded
import orrery.game.event.GameReopened
import orrery.game.event.VpGranted
import orrery.game.event.VpRevoked
import orrery.game.score.VpSource
import orrery.game.score.adjustPoints
import orrery.game.score.endGame
import orrery.game.score.reopenGame

internal val scoreMoves = Moves(
    sensible = listOf(
        { random -> adjustPoints(anySeat(random), random.nextInt(-2..3)) },
        // Now and then only, or half of every game would be spent over.
        { random -> if (random.nextInt(4) == 0) endGame(anySeat(random)) else emptyList() },
        { reopenGame() },
    ),
    senseless = listOf(
        { random ->
            listOf(VpGranted(strangeGrant(random), strangeSeat(random), VpSource.Custodians, random.nextInt(-5..20)))
        },
        { random -> listOf(VpRevoked(strangeGrant(random))) },
        { random -> listOf(GameEnded(strangeSeat(random))) },
        { listOf(GameReopened) },
    ),
)

private fun strangeGrant(random: Random) = GrantId(random.nextInt(-1..20))
