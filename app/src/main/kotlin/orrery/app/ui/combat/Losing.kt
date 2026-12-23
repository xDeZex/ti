package orrery.app.ui.combat

import orrery.combat.Fight
import orrery.combat.FightStep
import orrery.combat.Losses
import orrery.combat.Ship
import orrery.combat.absorbed
import orrery.combat.damageable
import orrery.combat.isTooMuch
import orrery.combat.sustainable

/** What the hits do to one ship, by its owner's word. */
internal enum class Fate {
    Spared,
    Sustains,
    SustainsAndLost,
    Lost,
    ;

    fun losses(ship: Ship): Losses {
        val it = setOf(ship.id)
        return when (this) {
            Spared -> Losses()
            Sustains -> Losses(sustained = it)
            SustainsAndLost -> Losses(it, it)
            Lost -> Losses(destroyed = it)
        }
    }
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
     * What the next tap on [ship] says about it in [fight]. Nobody has to sustain, so a ship that can may also be given
     * up for a single hit; that comes last, because it wastes what the ship could take. Where a rule speaks against
     * sustaining, that comes last instead. What takes more hits than there are is passed over, and where nothing else
     * is left this changes nothing.
     */
    fun next(fight: Fight, ship: Ship): Losing {
        val due = fight.step as? FightStep.TakeHits ?: return this
        val fates = when {
            fight.sustainable(due.side).any { it.id == ship.id } -> Fate.entries
            fight.canSustain(ship) -> listOf(Fate.Spared, Fate.Lost, Fate.Sustains, Fate.SustainsAndLost)
            else -> listOf(Fate.Spared, Fate.Lost)
        }
        val id = setOf(ship.id)
        val others = Losses(losses.sustained - id, losses.destroyed - id)
        val choices = (fates.drop(fates.indexOf(fate(ship)) + 1) + Fate.Spared).map { others + it.losses(ship) }
        val next = choices.first { it == others || !fight.isTooMuch(it) }
        return Losing(next, maxOf(due.hits - fight.absorbed(due.side, next), 0))
    }
}

/** Whether the owner of [ship] can say that it sustains, though a rule may speak against it. */
internal fun Fight.canSustain(ship: Ship): Boolean =
    (step as? FightStep.TakeHits)?.let { due -> damageable(due.side).any { it.id == ship.id } } == true

private operator fun Losses.plus(more: Losses) = Losses(sustained + more.sustained, destroyed + more.destroyed)
