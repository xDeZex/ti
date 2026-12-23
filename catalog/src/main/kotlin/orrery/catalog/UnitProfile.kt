package orrery.catalog

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class UnitType {
    @SerialName("carrier")
    Carrier,

    @SerialName("cruiser")
    Cruiser,

    @SerialName("destroyer")
    Destroyer,

    @SerialName("dreadnought")
    Dreadnought,

    @SerialName("fighter")
    Fighter,

    @SerialName("flagship")
    Flagship,

    @SerialName("war_sun")
    WarSun,

    @SerialName("infantry")
    Infantry,

    @SerialName("mech")
    Mech,

    @SerialName("pds")
    Pds,

    @SerialName("space_dock")
    SpaceDock,
}

val UnitType.label: String get() = when (this) {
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

/** Which side of a unit with more than one this profile is. */
@Serializable
enum class UnitForm {
    @SerialName("ground")
    Ground,

    @SerialName("space")
    Space,

    /** A unit that a breakthrough brings into play. */
    @SerialName("breakthrough")
    Breakthrough,
}

/** A combat value: each die hits on [hitsOn] or higher. */
@Serializable
data class CombatRoll(val hitsOn: Int, val dice: Dice)

/** The roll of a unit ability. [deepRange] is true for Space Cannon that also reaches adjacent systems. */
@Serializable
data class AbilityRoll(val hitsOn: Int, val dice: Int, val deepRange: Boolean = false)

/** The unit abilities. A roll is null when the unit lacks that ability. */
@Serializable
data class UnitAbilities(
    val sustainDamage: Boolean,
    val spaceCannon: AbilityRoll? = null,
    val antiFighterBarrage: AbilityRoll? = null,
    val bombardment: AbilityRoll? = null,
    val planetaryShield: Boolean,
    val deploy: Boolean,
)

/**
 * One side of a unit card or sheet entry.
 *
 * [factionId] is null for the generic units; a faction's own unit replaces the generic one of the same [type].
 * The three Keleres variants share `keleres`, and `neutral` marks the units no player owns.
 * [current] is false for a printing that a later one replaced.
 */
@Serializable
data class UnitProfile(
    val id: UnitId,
    val name: String,
    val type: UnitType,
    val factionId: FactionId? = null,
    /** The profile that replaces this one once upgraded. */
    val upgradedBy: UnitId? = null,
    /** The profile this one replaces. */
    val upgradesFrom: UnitId? = null,
    /** The technology that gives this profile. */
    val techId: TechId? = null,
    @SerialName("expansion") val box: Box,
    /** Resources for [unitsPerCost] units; null when the unit cannot be produced. */
    val cost: Int? = null,
    val unitsPerCost: Int,
    /** Null when the unit does not fight. */
    val combat: CombatRoll? = null,
    val move: Int,
    /** How much the unit carries. */
    val capacity: Int,
    /** How much capacity the unit takes up. */
    val capacityUsed: Int,
    val production: Production? = null,
    val isShip: Boolean,
    val isGroundForce: Boolean,
    val isStructure: Boolean,
    val abilities: UnitAbilities,
    /** Pieces one player has; null when there is no per-player limit. */
    val reinforcementLimit: Int? = null,
    val reinforcementLimitNote: String? = null,
    /** What the numbers do not say, in our words; empty for none. */
    val special: String,
    /** Direct Hit cannot destroy it. */
    val immuneToDirectHit: Boolean = false,
    val supersededBy: UnitId? = null,
    val form: UnitForm? = null,
    val current: Boolean,
)
