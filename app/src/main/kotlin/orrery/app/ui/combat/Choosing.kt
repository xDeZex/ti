package orrery.app.ui.combat

import orrery.catalog.RollType
import orrery.combat.Aftermath
import orrery.combat.Fight
import orrery.combat.FightStep
import orrery.combat.Ship
import orrery.combat.ShipState
import orrery.combat.acceptsChoice
import orrery.combat.choosable
import orrery.combat.hold

/** What the owner of the choice does to the ships. */
internal fun Aftermath.verb(): String = when (this) {
    Aftermath.Repair, Aftermath.SelfRepair -> "repair"
    Aftermath.Raid -> "damage"
    Aftermath.Explosion, Aftermath.Barrage, Aftermath.Assault -> "destroy"
    Aftermath.Capacity -> "remove"
}

/** What a ship is then. */
private fun Aftermath.done(): String = when (this) {
    Aftermath.Repair, Aftermath.SelfRepair -> "repaired"
    Aftermath.Raid -> "damaged"
    Aftermath.Explosion, Aftermath.Barrage, Aftermath.Assault -> "lost"
    Aftermath.Capacity -> "removed"
}

private fun Aftermath.state(): ShipState = when (this) {
    Aftermath.Repair, Aftermath.SelfRepair -> ShipState.Whole
    Aftermath.Raid -> ShipState.Damaged
    Aftermath.Explosion, Aftermath.Barrage, Aftermath.Assault -> ShipState.Lost
    Aftermath.Capacity -> ShipState.Removed
}

/** The kind of roll that is due, or else the one whose dice lie there and what comes of them. */
internal val Fight.rollType: RollType
    get() = (step as? FightStep.Roll)?.roll ?: salvos.lastOrNull()?.roll ?: RollType.Combat

internal fun shipsText(ships: Int) = if (ships == 1) "1 ship" else "$ships ships"

/** So many of what the choice is about. */
private fun FightStep.Choose.counted(count: Int): String = when {
    effect != Aftermath.Capacity -> shipsText(count)
    count == 1 -> "1 unit without room"
    else -> "$count units without room"
}

/** What the owner of the choice does in the end. */
internal fun FightStep.Choose.said(): String = "${effect.verb()} ${counted(ships)}".capital()

/** What [due] waits for, when so many are [chosen] by now. */
internal fun Fight.asks(due: FightStep.Choose, chosen: Set<Int>): String {
    val left = due.ships - chosen.size
    val whose = if (due.side == due.on) "" else " of ${due.on.the}"
    return "${due.side.label}: " + when {
        left > 0 -> "${due.counted(left)}$whose to ${due.effect.verb()}"

        acceptsChoice(chosen) -> "all chosen"

        // A space dock makes room for fighters only.
        else -> "${hold(due.on).groundForcesOver} or more of them have to be ground forces"
    }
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
