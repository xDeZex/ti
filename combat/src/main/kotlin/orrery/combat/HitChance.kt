package orrery.combat

/** Chance that one ten-sided die hits: it must show [combatValue] or more. */
fun hitChance(combatValue: Int): Double = (11 - combatValue).coerceIn(0, 10) / 10.0
