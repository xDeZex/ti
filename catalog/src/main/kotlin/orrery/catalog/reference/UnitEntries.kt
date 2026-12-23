package orrery.catalog.reference

import orrery.catalog.AbilityRoll
import orrery.catalog.Catalog
import orrery.catalog.Dice
import orrery.catalog.FactionId
import orrery.catalog.Production
import orrery.catalog.UnitAbilities
import orrery.catalog.UnitForm
import orrery.catalog.UnitProfile
import orrery.catalog.UnitType

internal fun Catalog.unitEntries(): List<Entry> = units.map(::unitEntry)

private fun Catalog.unitEntry(unit: UnitProfile) = Entry(
    kind = EntryKind.Unit,
    id = unit.id.value,
    title = unit.name,
    subtitle =
        listOfNotNull(
            unit.factionId?.let(::unitOwner) ?: "Generic",
            typeLabel(unit.type).let { if (unit.factionId == null) it.replaceFirstWord() else it },
            unit.form?.let(::formLabel),
            if (unit.current) null else "earlier printing (${unit.box.label})",
        ).joinToString(", "),
    box = unit.box,
    details =
        listOf(
            Section("Stats", statLines(unit)),
            Section("Abilities", abilityLines(unit.abilities)),
            Section("Special", listOf(unit.special).filter { it.isNotBlank() }),
            Section("Upgrades", upgradeLines(unit)),
            Section("Faction", listOf(ownerLine(unit.factionId))),
            Section("Kind", kindLines(unit)),
        ).filter { it.lines.isNotEmpty() },
    older = !unit.current,
)

/** Lower case for use inside a subtitle, except for an abbreviation. */
private fun String.replaceFirstWord() = if (this == "PDS") this else lowercase()

private fun Catalog.unitOwner(id: FactionId): String = when (id.value) {
    "keleres" -> "The Council Keleres"
    "neutral" -> "Neutral"
    else -> factions.first { it.id == id }.name
}

private fun Catalog.ownerLine(id: FactionId?) = when (id?.value) {
    null -> "Generic unit, used unless a faction has its own"
    "neutral" -> "Neutral unit, owned by no player"
    else -> unitOwner(id)
}

private fun typeLabel(type: UnitType) = when (type) {
    UnitType.Carrier -> "Carrier"
    UnitType.Cruiser -> "Cruiser"
    UnitType.Destroyer -> "Destroyer"
    UnitType.Dreadnought -> "Dreadnought"
    UnitType.Fighter -> "Fighter"
    UnitType.Flagship -> "Flagship"
    UnitType.WarSun -> "War sun"
    UnitType.Infantry -> "Infantry"
    UnitType.Mech -> "Mech"
    UnitType.Pds -> "PDS"
    UnitType.SpaceDock -> "Space dock"
}

private fun formLabel(form: UnitForm) = when (form) {
    UnitForm.Ground -> "ground side"
    UnitForm.Space -> "space side"
    UnitForm.Breakthrough -> "from a breakthrough"
}

private fun diceWords(count: Int) = if (count == 1) "1 die" else "$count dice"

private fun statLines(unit: UnitProfile) = buildList {
    val cost = unit.cost
    add(
        when {
            cost == null -> "Cost: cannot be produced"
            unit.unitsPerCost > 1 -> "Cost: $cost for ${unit.unitsPerCost} units"
            else -> "Cost: $cost"
        },
    )
    unit.combat?.let {
        val dice =
            when (val rolled = it.dice) {
                is Dice.Fixed -> diceWords(rolled.count)
                Dice.PerOpponentNonFighterShip -> "1 die per opposing ship that is not a fighter"
            }
        add("Combat: ${it.hitsOn}, $dice")
    }
    add("Move: ${unit.move}")
    add("Capacity: ${unit.capacity}")
    unit.production?.let {
        val value =
            when (it) {
                is Production.Fixed -> "${it.units}"
                is Production.ResourcesPlus -> "planet resources + ${it.bonus}"
            }
        add("Production: $value")
    }
    if (unit.capacityUsed > 0) add("Takes up ${unit.capacityUsed} capacity")
    unit.reinforcementLimit?.let {
        val note = unit.reinforcementLimitNote?.let { text -> " ($text)" }.orEmpty()
        add("Limit: $it per player$note")
    }
}

private fun abilityLines(abilities: UnitAbilities) = listOfNotNull(
    "Sustain Damage".takeIf { abilities.sustainDamage },
    abilities.spaceCannon?.let { rollLine("Space Cannon", it) },
    abilities.antiFighterBarrage?.let { rollLine("Anti-Fighter Barrage", it) },
    abilities.bombardment?.let { rollLine("Bombardment", it) },
    "Planetary Shield".takeIf { abilities.planetaryShield },
    "Deploy".takeIf { abilities.deploy },
)

private fun rollLine(name: String, roll: AbilityRoll): String {
    val range = if (roll.deepRange) ", also reaches adjacent systems" else ""
    return "$name: ${roll.hitsOn}, ${diceWords(roll.dice)}$range"
}

private fun Catalog.upgradeLines(unit: UnitProfile): List<String> {
    val names = units.associate { it.id to it.name }
    return listOfNotNull(
        unit.upgradesFrom?.let { "Upgrade of ${names.getValue(it)}" },
        unit.upgradedBy?.let { "Upgrades to ${names.getValue(it)}" },
        unit.techId?.let { id -> "Technology: ${technologies.first { it.id == id }.name}" },
        unit.supersededBy?.let { "Replaced by ${names.getValue(it)}" },
    )
}

private fun kindLines(unit: UnitProfile) = listOfNotNull(
    typeLabel(unit.type),
    "Ship".takeIf { unit.isShip },
    "Ground force".takeIf { unit.isGroundForce },
    "Structure".takeIf { unit.isStructure },
)
