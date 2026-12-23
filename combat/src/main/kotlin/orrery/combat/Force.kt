package orrery.combat

import kotlinx.serialization.Serializable
import orrery.catalog.UnitProfile

@Serializable
enum class Battlefield(val label: String) { Space("Space"), Ground("Ground") }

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
