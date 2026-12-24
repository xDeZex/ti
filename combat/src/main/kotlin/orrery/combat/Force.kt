package orrery.combat

import kotlinx.serialization.Serializable
import orrery.catalog.CombatWindow
import orrery.catalog.RollType
import orrery.catalog.UnitProfile

@Serializable
enum class Battlefield(val label: String) { Space("Space"), Ground("Ground") }

// The moments of a round, by where it is fought.

internal val Battlefield.startOfCombat: CombatWindow
    get() = if (this == Battlefield.Space) CombatWindow.StartOfSpaceCombat else CombatWindow.StartOfGroundCombat

internal val Battlefield.startOfRound: CombatWindow
    get() = if (this == Battlefield.Space) CombatWindow.StartOfSpaceRound else CombatWindow.StartOfGroundRound

internal val Battlefield.afterRoll: CombatWindow
    get() = if (this == Battlefield.Space) CombatWindow.AfterSpaceRoll else CombatWindow.AfterRoll

internal val Battlefield.afterLoss: CombatWindow
    get() = if (this == Battlefield.Space) CombatWindow.AfterShipDestroyed else CombatWindow.AfterUnitDestroyed

internal fun Battlefield.beforeFire(roll: RollType): CombatWindow = when {
    roll == RollType.Bombardment -> CombatWindow.Bombardment
    this == Battlefield.Space -> CombatWindow.SpaceCannonOffense
    else -> CombatWindow.SpaceCannonDefense
}

@Serializable
enum class Side(val label: String) { Attacker("Attacker"), Defender("Defender") }

val Side.enemy: Side get() = if (this == Side.Attacker) Side.Defender else Side.Attacker

/**
 * One side as the odds take it. [bonus] is added to every combat roll. With [reroll], every combat die that misses is
 * rolled once more.
 */
data class Force(
    val units: Map<UnitProfile, Int>,
    val powers: Powers = Powers(),
    val bonus: Int = 0,
    val reroll: Boolean = false,
)
