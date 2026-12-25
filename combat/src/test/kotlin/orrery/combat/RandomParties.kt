package orrery.combat

import kotlin.random.Random
import orrery.catalog.FactionId
import orrery.catalog.UnitType

val allFactions: List<FactionId?> = listOf<FactionId?>(null) + catalog.combatFactions().keys.filterNotNull()

/** A side with a few of each unit that can fight there, some of them upgraded, and up to four of its cards. */
fun randomParty(field: Battlefield, side: Side, faction: FactionId?, r: Random): Party {
    val counts = mutableMapOf<UnitType, Int>()
    fun some(type: UnitType, most: Int) {
        val n = r.nextInt(most + 1)
        if (n > 0) counts[type] = n
    }
    if (field == Battlefield.Space) {
        some(UnitType.Fighter, 4)
        some(UnitType.Destroyer, 2)
        some(UnitType.Cruiser, 3)
        some(UnitType.Carrier, 2)
        some(UnitType.Dreadnought, 2)
        some(UnitType.WarSun, 1)
        some(UnitType.Pds, 2)
        if (faction != null) some(UnitType.Flagship, 1)
        if (faction?.value == "naaz") some(UnitType.Mech, 3)
    } else {
        some(UnitType.Infantry, 5)
        if (faction != null) some(UnitType.Mech, 3)
        if (side == Side.Attacker) {
            some(UnitType.Dreadnought, 2)
            some(UnitType.WarSun, 1)
            if (faction != null) some(UnitType.Flagship, 1)
        } else {
            some(UnitType.Pds, 2)
        }
    }
    val cards = catalog.choices(field, side, faction).shuffled(r).take(r.nextInt(5)).map { it.id }.toSet()
    val upgraded = counts.keys.filter { r.nextBoolean() }.toSet()
    val bonus = listOf(0, 0, 1, -1)[r.nextInt(4)]
    return Party(faction, counts, upgraded, cards, bonus = bonus, reroll = r.nextInt(6) == 0)
}
