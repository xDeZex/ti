package orrery.app.ui.combat

import orrery.combat.Fight
import orrery.combat.FightStep
import orrery.combat.Losses
import orrery.combat.Ship
import orrery.combat.ShipState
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
     * is left this changes nothing. A single hit goes with the finger: to change one's mind takes one tap.
     */
    fun next(fight: Fight, ship: Ship): Losing {
        val due = fight.step as? FightStep.TakeHits ?: return this
        if (due.hits == 1 && left == 0 && fate(ship) == Fate.Spared) return Losing(Losses(), left = 1).next(fight, ship)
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

private const val DESTROYED = "destroyed"

/** What becomes of each ship by the word of its owner, and how many hits it takes. [sought] comes into sight. */
internal fun Fight.losses(losing: Losing, sought: Int?, onLosing: (Losing) -> Unit): ShipTiles = tiles@{ ship ->
    val due = step as? FightStep.TakeHits
    if (due == null || !ship.stands) return@tiles null
    val fate = losing.fate(ship)
    val next = losing.next(this, ship)
    val able = canSustain(ship)
    val hits = hitsText(absorbed(due.side, fate.losses(ship)))
    ShipTile(
        state = when (fate) {
            Fate.Spared -> ship.state
            Fate.Sustains -> ShipState.Damaged
            Fate.SustainsAndLost, Fate.Lost -> ShipState.Lost
        },
        word = when (fate) {
            Fate.Spared -> ship.state.word
            Fate.Sustains -> "sustains"
            Fate.SustainsAndLost, Fate.Lost -> DESTROYED
        },
        chosen = fate != Fate.Spared,
        said = fate.said(able)?.let { "$it, takes $hits" } ?: ship.state.word,
        act = next.fate(ship).act(able),
        note = hits.takeIf { fate != Fate.Spared },
        widest = DESTROYED,
        keep = ship.id == sought,
        onTap = { onLosing(next) }.takeIf { next != losing },
    )
}

/** The first ship from above that something happens to. */
internal fun Fight.firstHit(losing: Losing): Int? = (step as? FightStep.TakeHits)?.let { due ->
    squads(due.side).flatMap { it.ships }.firstOrNull { losing.fate(it) != Fate.Spared }?.id
}

/** In full, for who hears it. [able] is whether the ship could sustain. */
private fun Fate.said(able: Boolean): String? = when (this) {
    Fate.Spared -> null
    Fate.Sustains -> "sustains"
    Fate.SustainsAndLost -> "sustains and is destroyed"
    Fate.Lost -> if (able) "destroyed without sustaining" else "destroyed"
}

/** What a tap that leads here does. */
private fun Fate.act(able: Boolean): String = when (this) {
    Fate.Spared -> "spare it"
    Fate.Sustains -> "sustain a hit"
    Fate.SustainsAndLost -> "sustain a hit and lose it to another"
    Fate.Lost -> if (able) "destroy it without sustaining" else "destroy it"
}

/** Whether the owner of [ship] can say that it sustains, though a rule may speak against it. */
internal fun Fight.canSustain(ship: Ship): Boolean =
    (step as? FightStep.TakeHits)?.let { due -> damageable(due.side).any { it.id == ship.id } } == true

private operator fun Losses.plus(more: Losses) = Losses(sustained + more.sustained, destroyed + more.destroyed)
