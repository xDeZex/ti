package orrery.testkit

import kotlin.random.Random
import kotlin.random.nextInt
import orrery.game.GrantId
import orrery.game.SeatId
import orrery.game.event.GameEvent
import orrery.game.event.Passed
import orrery.game.event.PhaseEntered
import orrery.game.event.TurnEnded
import orrery.game.event.VpGranted
import orrery.game.event.VpRevoked
import orrery.game.log.GameState
import orrery.game.round.Phase
import orrery.game.round.endTurn
import orrery.game.round.nextRound
import orrery.game.round.pass
import orrery.game.score.VpSource
import orrery.game.score.adjustPoints
import orrery.game.setup.SEAT_COUNTS

/** One kind of tap. */
private typealias Move = GameState.(random: Random) -> List<GameEvent>

/** What players can do. A package adds its commands here, and the invariants cover them. */
private val sensible: List<Move> = listOf(
    { endTurn() },
    { pass() },
    { nextRound() },
    { random -> adjustPoints(anySeat(random), random.nextInt(-2..3)) },
)

/** Events that mostly make no sense where they stand; a package adds every event it defines. */
private val senseless: List<Move> = listOf(
    { random -> listOf(TurnEnded(strangeSeat(random))) },
    { random -> listOf(Passed(strangeSeat(random))) },
    { random -> listOf(PhaseEntered(Phase.entries.random(random))) },
    { random ->
        listOf(VpGranted(strangeGrant(random), strangeSeat(random), VpSource.Custodians, random.nextInt(-5..20)))
    },
    { random -> listOf(VpRevoked(strangeGrant(random))) },
)

private fun GameState.anySeat(random: Random) = setup.seats.random(random).id
private fun strangeSeat(random: Random) = SeatId(random.nextInt(-1..9))
private fun strangeGrant(random: Random) = GrantId(random.nextInt(-1..20))

/** A game of [steps] random taps, undos and redos among them; the same [seed] gives the same game. */
fun randomGame(seed: Int, steps: Int = 60): Script {
    val random = Random(seed)
    return game(seats = SEAT_COUNTS.random(random)) {
        repeat(steps) {
            when (random.nextInt(10)) {
                0, 1 -> undo()
                2 -> redo()
                3, 4 -> act { senseless.random(random)(random) }
                else -> act { sensible.random(random)(random) }
            }
        }
    }
}
