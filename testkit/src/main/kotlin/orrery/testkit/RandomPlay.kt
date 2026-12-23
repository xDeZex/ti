package orrery.testkit

import kotlin.random.Random
import kotlin.random.nextInt
import kotlin.random.nextLong
import orrery.game.round.Phase
import orrery.game.setup.SEAT_COUNTS

/** A package adds its moves in its family's file, so this one stays as it is. */
private val families =
    listOf(setupMoves, roundMoves, scoreMoves, agendaMoves, sheetMoves, frontierMoves, clockMoves)

private val sensible = families.flatMap { it.sensible }
private val senseless = families.flatMap { it.senseless }

/** A game of [steps] random taps, undos, redos and a clock set back among them; the same [seed] gives the same game. */
fun randomGame(seed: Int, steps: Int = 60): Script {
    val random = Random(seed)
    return game(seats = SEAT_COUNTS.random(random), startIn = Phase.entries.take(2).random(random)) {
        repeat(steps) {
            if (random.nextInt(20) == 0) now -= random.nextLong(1L..10_000L)
            when (random.nextInt(10)) {
                0 -> undo()
                1 -> undo(random.nextInt(2..5))
                2 -> redo()
                3, 4 -> act { senseless.random(random)(random) }
                else -> act { sensible.random(random)(random) }
            }
        }
    }
}
