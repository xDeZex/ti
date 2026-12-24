package orrery.combat

import orrery.catalog.UnitType

/** What a side has in space that something must carry, and what can. In combat it does not matter, but before and after. */
data class Hold(
    /** Fighters without a move of their own. The others stay, and count against the fleet pool. */
    val fighters: Int,
    val groundForces: Int,
    /** What its ships can carry, of either. */
    val room: Int,
    /** Fighters that a space dock makes room for. */
    val besideDock: Int,
    /** Whether its [Party.cargo] was entered. If not, there may be ground forces and a dock beside what is here. */
    val isKnown: Boolean,
) {
    /** How many units have to go. */
    val over: Int get() = maxOf(maxOf(fighters - besideDock, 0) + groundForces - room, 0)

    /** How many of these must be ground forces, since no dock helps them. */
    val groundForcesOver: Int get() = maxOf(groundForces - room, 0)

    /** Whether ground forces go before anything is to choose: all of them have to, or no fighter helps. */
    internal val groundForcesFirst: Boolean
        get() = groundForcesOver > 0 && (groundForcesOver == groundForces || groundForcesOver == over)
}

/** What [side] has to carry and can, as things stand; a side that has just retreated has left its dock behind. */
fun Fight.hold(side: Side): Hold {
    val ships = squads(side).sumOf { it.card.capacity * it.standing }
    val dock = docks[side]
    val floats = floats(side)
    val afloat = side in (afloat ?: docksAfloat(ending))
    val leaves = ending == Ending.Retreated(side)
    val capacity = dock?.capacity ?: 0
    val (fighters, others) = riders(side).partition { it.card.type == UnitType.Fighter }
    return Hold(
        fighters = fighters.sumOf { it.standing },
        groundForces = others.sumOf { it.standing },
        room = ships + if (afloat) capacity else 0,
        besideDock = if (floats || leaves) 0 else capacity,
        isKnown = matchup.party(side).cargo != null,
    )
}

private fun Fight.floats(side: Side): Boolean = (docks[side]?.move ?: 0) > 0

/**
 * The sides with a space dock that moves, and so is as good as a ship. But it does not outlive the last one while an
 * enemy is there, who is not there any more after a retreat.
 */
internal fun Fight.docksAfloat(ending: Ending?): Set<Side> = Side.entries.filter { side ->
    val isAlone = ending == Ending.Retreated(side.enemy) || squads(side.enemy).none { it.standing > 0 }
    floats(side) && (isAlone || squads(side).any { it.standing > 0 })
}.toSet()

/** The units of [side] that take up room. Some ground forces take none, as long as there is a ship with any. */
private fun Fight.riders(side: Side): List<Squad> {
    val anyRoom = squads(side).any { it.standing > 0 && it.card.capacity > 0 }
    return units(side).filter { squad ->
        val rides = squad.card.capacityUsed > 0 || (squad.card.isGroundForce && !anyRoom)
        rides && squad.card.move == 0
    }
}

/** Those of which some have to go, the ones to go first at the front: fighters before ground forces. */
internal fun Fight.tooMany(side: Side): List<Ship> {
    val hold = hold(side)
    val (fighters, others) = riders(side)
        .sortedWith(compareBy(lossOrder) { it.card }).partition { it.card.type == UnitType.Fighter }
    fun ships(squads: List<Squad>) = squads.flatMap { squad ->
        squad.ships.filter { it.stands }.sortedBy { it.state == ShipState.Whole }
    }
    val groundForces = ships(others)
    val sure = groundForces.take(hold.groundForcesOver)
    return if (hold.groundForcesFirst) groundForces else sure + ships(fighters) + groundForces.drop(sure.size)
}

/**
 * The sides that may have lost fighters or ground forces for want of room, though nobody said what they carry: the
 * players have to see to it. A side without ships has nothing left to see to. That is when the battle is over, and
 * after hits before the combat until somebody rolls again.
 */
fun Fight.holdsToCheck(): List<Side> = Side.entries.filter { side ->
    if (field != Battlefield.Space) return emptyList()
    val hold = hold(side)
    val lostRoom = squads(side).any { it.lost > 0 && it.card.capacity > 0 }
    !hold.isKnown && squads(side).any { it.standing > 0 } && when (ending) {
        null -> lostRoom && (side == shotAt || wasChecked(side))
        Ending.Stalemate -> false
        else -> lostRoom || hold.over > 0
    }
}

/** Whether hits on [side] before the combat were followed by a look at its room, since the last roll. */
private fun Fight.wasChecked(side: Side) =
    exchange.replies.any { it is Reply.Followed && it.side == side && it.effect == Aftermath.Capacity }
