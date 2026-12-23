package orrery.game.frontier

import orrery.catalog.FactionBreakthrough
import orrery.catalog.FactionId
import orrery.game.SeatId
import orrery.game.event.BreakthroughSet
import orrery.game.event.FractureOpenSet
import orrery.game.event.FractureRolled
import orrery.game.event.GameEvent
import orrery.game.log.GameState
import orrery.game.sheet.faction

/** Its breakthrough puts the Fracture into play itself, with no die. */
private val Cabal = FactionId("cabal")

/** The breakthrough of the seat's faction, gained or not; null while no faction is chosen. */
fun GameState.breakthrough(seat: SeatId): FactionBreakthrough? = faction(seat)?.breakthrough

/** Whether the seat has its breakthrough, one that it started with included. A seat without a faction can have one. */
fun GameState.hasBreakthrough(seat: SeatId): Boolean {
    val rules = setup.ruleset
    if (!rules.hasBreakthroughs) return false
    return frontier.breakthroughs[seat]
        ?: (rules.startsMobilized || faction(seat)?.startsWithBreakthrough == true)
}

/**
 * Nothing when it is so already, or in a game without breakthroughs. The Cabal gaining theirs also opens the Fracture.
 */
fun GameState.setBreakthrough(seat: SeatId, owned: Boolean): List<GameEvent> {
    if (!setup.ruleset.hasBreakthroughs || hasBreakthrough(seat) == owned) return emptyList()
    val opens = owned && faction(seat)?.id == Cabal && !isFractureOpen()
    return listOfNotNull(BreakthroughSet(seat, owned), FractureOpenSet(true).takeIf { opens })
}

/** Never in a game without the box, also when the box was taken out after the Fracture had opened. */
fun GameState.isFractureOpen(): Boolean =
    setup.ruleset.hasExpedition && (frontier.fractureOpen ?: setup.ruleset.startsMobilized)

/** Who is to roll for the Fracture now; null when nobody is. */
fun GameState.fractureRoller(): SeatId? = frontier.rollsOwed.firstOrNull().takeIf { setup.ruleset.hasExpedition }

/** What the seat's die showed, rolled before the command is made. Nothing unless it owes a roll, so a repeat is none. */
fun GameState.rollFracture(seat: SeatId, value: Int): List<GameEvent> =
    if (seat in frontier.rollsOwed && value in setup.ruleset.fractureDie) {
        listOf(FractureRolled(seat, value))
    } else {
        emptyList()
    }

/** By hand. Setting it closed when it is closed already lets go of the rolls still owed. */
fun GameState.setFractureOpen(open: Boolean): List<GameEvent> =
    if (open == isFractureOpen() && frontier.rollsOwed.isEmpty()) emptyList() else listOf(FractureOpenSet(open))
