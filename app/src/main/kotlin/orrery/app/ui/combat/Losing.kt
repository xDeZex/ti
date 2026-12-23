package orrery.app.ui.combat

import orrery.combat.Losses
import orrery.combat.Ship
import orrery.combat.ShipState
import orrery.combat.Squad

/** What the hits do to one ship, by its owner's word, and how many of them it takes. */
internal enum class Fate(val hits: Int) {
    Spared(0),
    Sustains(1),
    SustainsAndLost(2),
    Lost(1),
}

/** The hits a side has to take: which ships its owner gave them to so far, and how many are [left] to give. */
internal data class Losing(val losses: Losses, val left: Int) {
    fun fate(ship: Ship): Fate {
        val sustains = ship.id in losses.sustained
        val lost = ship.id in losses.destroyed
        return when {
            sustains && lost -> Fate.SustainsAndLost
            sustains -> Fate.Sustains
            lost -> Fate.Lost
            else -> Fate.Spared
        }
    }

    /**
     * What the next tap on [ship] of [squad] says about it. Nobody has to sustain, so a ship that can may also be given
     * up for a single hit; that comes last, because it wastes what the ship could take. What takes more hits than there
     * are is passed over, and where nothing else is left this changes nothing.
     */
    fun next(squad: Squad, ship: Ship): Losing {
        val sustains = squad.card.abilities.sustainDamage && ship.state == ShipState.Whole
        val fates = if (sustains) Fate.entries else listOf(Fate.Spared, Fate.Lost)
        val now = fate(ship)
        val free = left + now.hits
        val next = (fates.drop(fates.indexOf(now) + 1) + Fate.Spared).first { it.hits <= free }
        return Losing(losses.with(ship.id, next), free - next.hits)
    }
}

private fun Losses.with(ship: Int, fate: Fate) = Losses(
    sustained = if (fate == Fate.Sustains || fate == Fate.SustainsAndLost) sustained + ship else sustained - ship,
    destroyed = if (fate == Fate.Lost || fate == Fate.SustainsAndLost) destroyed + ship else destroyed - ship,
)
