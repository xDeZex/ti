package orrery.testkit

import kotlin.random.Random
import kotlin.random.nextInt
import orrery.catalog.ObjectiveId
import orrery.catalog.VpSourceId
import orrery.game.GrantId
import orrery.game.event.GameEnded
import orrery.game.event.GameReopened
import orrery.game.event.ObjectiveRemoved
import orrery.game.event.ObjectiveRevealed
import orrery.game.event.SecretCountSet
import orrery.game.event.VpGranted
import orrery.game.event.VpRevoked
import orrery.game.log.GameState
import orrery.game.score.VpSource
import orrery.game.score.addPoints
import orrery.game.score.addableSources
import orrery.game.score.adjustPoints
import orrery.game.score.endGame
import orrery.game.score.losePoint
import orrery.game.score.points
import orrery.game.score.reopenGame
import orrery.game.score.reveal
import orrery.game.score.setSecretCount
import orrery.game.score.toggleScore
import orrery.game.score.transferPoint
import orrery.game.score.unreveal

/** The points of the first three seats. */
fun Script.scores() = listOf(ANNA, BEN, CLEO).map { state.points(it) }

internal val scoreMoves = Moves(
    sensible = listOf(
        { random -> adjustPoints(anySeat(random), random.nextInt(-2..3)) },
        // Now and then only, or half of every game would be spent over.
        { random -> if (random.nextInt(4) == 0) endGame(anySeat(random)) else emptyList() },
        { reopenGame() },
        { random -> reveal(anyObjective(random)) },
        { random -> toggleScore(anySeat(random), anyObjective(random)) },
        { random -> unreveal(score.revealed.randomOrNull(random) ?: anyObjective(random)) },
        { random -> setSecretCount(anySeat(random), random.nextInt(0..4)) },
        { random ->
            addPoints(anySeat(random), addableSources().random(random).id, if (random.nextBoolean()) 1 else -1)
        },
        { random -> transferPoint(anyGrant(random), anySeat(random)) },
        { random -> losePoint(anyGrant(random)) },
    ),
    senseless = listOf(
        { random ->
            listOf(VpGranted(strangeGrant(random), strangeSeat(random), VpSource.Custodians, random.nextInt(-5..20)))
        },
        { random -> listOf(VpRevoked(strangeGrant(random))) },
        { random -> listOf(GameEnded(strangeSeat(random))) },
        { listOf(GameReopened) },
        { random -> listOf(ObjectiveRevealed(strangeObjective(random))) },
        { random -> listOf(ObjectiveRemoved(strangeObjective(random))) },
        { random ->
            val source = VpSource.Named(VpSourceId("none"))
            listOf(VpGranted(strangeGrant(random), strangeSeat(random), source, random.nextInt(-5..20)))
        },
        { random -> listOf(SecretCountSet(strangeSeat(random), random.nextInt(-2..9))) },
    ),
)

private fun GameState.anyObjective(random: Random) = setup.ruleset.objectives().random(random).id

private fun GameState.anyGrant(random: Random) = score.grants.randomOrNull(random)?.id ?: strangeGrant(random)

private fun GameState.strangeObjective(random: Random) =
    if (random.nextBoolean()) anyObjective(random) else ObjectiveId("none")

private fun strangeGrant(random: Random) = GrantId(random.nextInt(-1..20))
