package orrery.app.ui.combat

import orrery.catalog.RollType
import orrery.combat.Aftermath
import orrery.combat.Fight
import orrery.combat.FightStep
import orrery.combat.Ship
import orrery.combat.ShipState
import orrery.combat.choosable

/** What the owner of the choice does to the ships. */
internal fun Aftermath.verb(): String = when (this) {
    Aftermath.Repair, Aftermath.SelfRepair -> "repair"
    Aftermath.Raid -> "damage"
    Aftermath.Explosion, Aftermath.Barrage -> "destroy"
}

/** What a ship is then. */
private fun Aftermath.done(): String = when (this) {
    Aftermath.Repair, Aftermath.SelfRepair -> "repaired"
    Aftermath.Raid -> "damaged"
    Aftermath.Explosion, Aftermath.Barrage -> "lost"
}

private fun Aftermath.state(): ShipState = when (this) {
    Aftermath.Repair, Aftermath.SelfRepair -> ShipState.Whole
    Aftermath.Raid -> ShipState.Damaged
    Aftermath.Explosion, Aftermath.Barrage -> ShipState.Lost
}

/** The kind of roll that is due, or else the one whose dice lie there and what comes of them. */
internal val Fight.rollType: RollType
    get() = (step as? FightStep.Roll)?.roll ?: salvos.lastOrNull()?.roll ?: RollType.Combat

internal fun shipsText(ships: Int) = if (ships == 1) "1 ship" else "$ships ships"

/** What [due] waits for. */
internal fun FightStep.Choose.asks(chosen: Set<Int>): String {
    val left = ships - chosen.size
    val whose = if (side == on) "" else " of ${on.the}"
    return "${side.label}: " + if (left > 0) "${shipsText(left)}$whose to ${effect.verb()}" else "all chosen"
}

/**
 * The ships that [due] is about, for its side to choose from. Where one is asked for, a tap takes the other's place;
 * where there are more, none goes beyond them.
 */
internal fun Fight.choices(due: FightStep.Choose, chosen: Set<Int>, onChosen: (Set<Int>) -> Unit): ShipTiles {
    val able = choosable().map { it.id }.toSet()
    return tiles@{ ship: Ship ->
        if (ship.id !in able) return@tiles null
        val taken = ship.id in chosen
        val next = when {
            taken -> chosen - ship.id
            due.ships == 1 -> setOf(ship.id)
            chosen.size < due.ships -> chosen + ship.id
            else -> chosen
        }
        ShipTile(
            state = if (taken) due.effect.state() else ship.state,
            word = if (taken) due.effect.done() else ship.state.word,
            chosen = taken,
            said = if (taken) "to be ${due.effect.done()}" else ship.state.word,
            act = if (taken) "leave it as it is" else "${due.effect.verb()} it",
            onTap = { onChosen(next) }.takeIf { next != chosen },
        )
    }
}
