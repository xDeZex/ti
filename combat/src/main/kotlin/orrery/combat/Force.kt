package orrery.combat

import kotlinx.serialization.Serializable
import orrery.catalog.CombatEffect
import orrery.catalog.UnitProfile

@Serializable
enum class Battlefield(val label: String) { Space("Space"), Ground("Ground") }

@Serializable
enum class Side(val label: String) { Attacker("Attacker"), Defender("Defender") }

val Side.enemy: Side get() = if (this == Side.Attacker) Side.Defender else Side.Attacker

/** An effect in play. [firstRound]: a card or leader spent when the fighting starts. */
data class Active(val effect: CombatEffect, val firstRound: Boolean = false)

/**
 * One side as the engine takes it. [effects] work for the whole side, [texts] while the unit that carries them stands.
 * [bonus] is added to every combat roll. With [reroll], every combat die that misses is rolled once more.
 */
data class Force(
    val units: Map<UnitProfile, Int>,
    val effects: List<Active> = emptyList(),
    val texts: Map<UnitProfile, List<CombatEffect>> = emptyMap(),
    val bonus: Int = 0,
    val reroll: Boolean = false,
)
