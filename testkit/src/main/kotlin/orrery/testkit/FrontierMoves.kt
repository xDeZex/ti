package orrery.testkit

import kotlin.random.Random
import kotlin.random.nextInt
import orrery.catalog.ExpeditionSliceId
import orrery.game.SeatId
import orrery.game.event.BreakthroughSet
import orrery.game.event.FractureOpenSet
import orrery.game.event.FractureRolled
import orrery.game.event.SliceClaimed
import orrery.game.frontier.claimSlice
import orrery.game.frontier.fractureRoller
import orrery.game.frontier.giveStyx
import orrery.game.frontier.loseStyx
import orrery.game.frontier.rollFracture
import orrery.game.frontier.setBreakthrough
import orrery.game.frontier.setFractureOpen

internal val frontierMoves = Moves(
    sensible = listOf(
        // From the catalog, as the random games are played without the box.
        { random -> claimSlice(anySeat(random), anySlice(random)) },
        { random -> setBreakthrough(anySeat(random), random.nextBoolean()) },
        { random -> fractureRoller()?.let { rollFracture(it, setup.ruleset.fractureDie.random(random)) }.orEmpty() },
        { random -> setFractureOpen(random.nextBoolean()) },
        { random -> giveStyx(anySeat(random)) },
        { loseStyx() },
    ),
    senseless = listOf(
        { random -> listOf(SliceClaimed(strangeSeat(random), anySlice(random))) },
        { random -> listOf(SliceClaimed(anySeat(random), ExpeditionSliceId("nowhere"))) },
        { random -> listOf(BreakthroughSet(strangeSeat(random), random.nextBoolean())) },
        { random -> listOf(FractureRolled(strangeSeat(random), random.nextInt(-1..12))) },
        { random -> listOf(FractureOpenSet(random.nextBoolean())) },
    ),
)

private fun anySlice(random: Random) = CATALOG.expeditionSlices.random(random).id

/** The base game with Thunder's Edge. */
val EDGE_GAME = BASE_GAME.copy(thundersEdge = true)

/** [slice] is an id of the catalog's `expedition.json`. */
fun Script.claim(seat: SeatId, slice: String) = act { claimSlice(seat, ExpeditionSliceId(slice)) }

fun Script.breakthrough(seat: SeatId, owned: Boolean = true) = act { setBreakthrough(seat, owned) }

/** The seat whose turn it is to roll for the Fracture throws [value]. */
fun Script.rollFracture(value: Int) = act { fractureRoller()?.let { rollFracture(it, value) }.orEmpty() }

fun Script.fractureOpen(open: Boolean) = act { setFractureOpen(open) }

fun Script.styx(seat: SeatId) = act { giveStyx(seat) }

fun Script.loseStyx() = act { loseStyx() }
