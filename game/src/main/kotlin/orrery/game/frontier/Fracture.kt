package orrery.game.frontier

import orrery.catalog.FactionBreakthrough
import orrery.catalog.FactionId
import orrery.game.SeatId
import orrery.game.event.BreakthroughSet
import orrery.game.event.FractureOpenSet
import orrery.game.event.FractureRolled
import orrery.game.event.GameEvent
import orrery.game.log.GameState
import orrery.game.setup.isPlaying
import orrery.game.sheet.faction

/** Its breakthrough puts the Fracture into play itself, with no die. */
private val Cabal = FactionId("cabal")

/** The breakthrough of the seat's faction, gained or not; null while no faction is chosen. */
fun GameState.breakthrough(seat: SeatId): FactionBreakthrough? = faction(seat)?.breakthrough

/** Whether the seat has its breakthrough, one that it started with included. A seat without a faction can have one. */
fun GameState.hasBreakthrough(seat: SeatId): Boolean {
    val rules = setup.ruleset
    if (!rules.hasBreakthroughs) return false
    return frontier.breakthroughs[seat] ?: startsWithBreakthrough(seat)
}

private fun GameState.startsWithBreakthrough(seat: SeatId): Boolean =
    setup.ruleset.startsMobilized || faction(seat)?.startsWithBreakthrough == true

/** Whether a slice claimed by the seat now would bring its breakthrough: its first, while it lacks the card. */
internal fun GameState.claimBringsBreakthrough(seat: SeatId): Boolean =
    setup.ruleset.hasBreakthroughs && !hasBreakthrough(seat) && frontier.claims.values.none { it.seat == seat }

/** Whether gaining its breakthrough now would put the Fracture into play. */
internal fun GameState.opensFracture(seat: SeatId): Boolean = faction(seat)?.id == Cabal && !isFractureOpen()

/**
 * Nothing when it is so already, or in a game without breakthroughs. The Cabal gaining theirs also opens the Fracture.
 */
fun GameState.setBreakthrough(seat: SeatId, owned: Boolean): List<GameEvent> {
    if (!setup.ruleset.hasBreakthroughs || hasBreakthrough(seat) == owned) return emptyList()
    if (owned && !isPlaying(seat)) return emptyList()
    return listOfNotNull(BreakthroughSet(seat, owned), FractureOpenSet(true).takeIf { owned && opensFracture(seat) })
}

/**
 * What undoes the breakthrough a claim brought to [seat], and the Fracture that card opened, when it is about to lose a
 * slice. Nothing while it holds another, or where it has its breakthrough from the start.
 */
internal fun GameState.takeBackBreakthrough(seat: SeatId): List<GameEvent> {
    val others = frontier.claims.values.count { it.seat == seat } > 1
    if (others || seat !in frontier.broughtByClaim || startsWithBreakthrough(seat)) return emptyList()
    val lost = setBreakthrough(seat, owned = false)
    val closes = lost.isNotEmpty() && frontier.openedByCard == seat && isFractureOpen()
    return lost + listOfNotNull(FractureOpenSet(false).takeIf { closes })
}

/** Never in a game without the box, also when the box was taken out after the Fracture had opened. */
fun GameState.isFractureOpen(): Boolean =
    setup.ruleset.hasExpedition && (frontier.fractureOpen ?: setup.ruleset.startsMobilized)

/** Who is to roll for the Fracture now; null when nobody still playing is. */
fun GameState.fractureRoller(): SeatId? = rollsOwed().firstOrNull(::isPlaying).takeIf { setup.ruleset.hasExpedition }

/**
 * A breakthrough a faction starts with is gained at setup and rolls like any other, before the rest. No event says so,
 * and none is needed: it is owed until the seat has rolled or the Fracture has been opened or closed, or the card
 * changed hands by hand.
 */
private fun GameState.rollsOwed(): List<SeatId> {
    val settled = frontier.fractureOpen != null || isFractureOpen()
    val starting = if (settled) {
        emptyList()
    } else {
        setup.seats.map { it.id }.filter {
            faction(it)?.startsWithBreakthrough == true && it !in frontier.breakthroughs && it !in frontier.rolled
        }
    }
    return starting + frontier.rollsOwed
}

/** What the seat's die showed, rolled before the command is made. Nothing unless it owes a roll, so a repeat is none. */
fun GameState.rollFracture(seat: SeatId, value: Int): List<GameEvent> =
    if (isPlaying(seat) && seat in rollsOwed() && value in setup.ruleset.fractureDie) {
        listOf(FractureRolled(seat, value))
    } else {
        emptyList()
    }

/**
 * By hand. Setting it closed when it is closed already lets go of the rolls still owed. Nothing once it is no longer as
 * the screen showed it, [wasOpen].
 */
fun GameState.setFractureOpen(open: Boolean, wasOpen: Boolean = isFractureOpen()): List<GameEvent> =
    if (wasOpen != isFractureOpen() || (open == wasOpen && rollsOwed().isEmpty())) {
        emptyList()
    } else {
        listOf(FractureOpenSet(open))
    }
