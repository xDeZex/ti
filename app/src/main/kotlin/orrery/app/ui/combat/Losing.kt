package orrery.app.ui.combat

import orrery.combat.Losses
import orrery.combat.Ship
import orrery.combat.ShipState
import orrery.combat.Squad

/** The hits a side has to take: which ships its owner gave them to so far, and how many are [left] to give. */
internal data class Losing(val losses: Losses, val left: Int) {
    /**
     * What the next tap on [ship] of [squad] says about it: it stays, it sustains, it is lost, and from the start. A
     * ship that can sustain does so before it is lost, which takes two hits. What takes more hits than there are is
     * passed over, and where nothing else is left this changes nothing.
     */
    fun next(squad: Squad, ship: Ship): Losing {
        val id = setOf(ship.id)
        val others = Losses(losses.sustained - id, losses.destroyed - id)
        val sustains = squad.card.abilities.sustainDamage && ship.state == ShipState.Whole
        val choices = if (sustains) {
            listOf(others, others + Losses(sustained = id), others + Losses(id, id))
        } else {
            listOf(others, others + Losses(destroyed = id))
        }
        val free = left + losses.hits
        val now = choices.indexOf(losses)
        val next = (choices.drop(now + 1) + others).first { it.hits <= free }
        return Losing(next, free - next.hits)
    }
}

private operator fun Losses.plus(other: Losses) = Losses(sustained + other.sustained, destroyed + other.destroyed)
