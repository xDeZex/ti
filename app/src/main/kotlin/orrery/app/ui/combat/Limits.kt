package orrery.app.ui.combat

import orrery.catalog.Catalog
import orrery.catalog.Dice
import orrery.catalog.UnitProfile
import orrery.catalog.UnitType
import orrery.combat.FightCommand
import orrery.combat.MOST_AT_ONCE
import orrery.combat.Matchup
import orrery.combat.Party
import orrery.combat.Play
import orrery.combat.Side
import orrery.combat.card
import orrery.combat.enemy

// How large a battle may be that is shared. Every device plays all of it from the start whenever it hears of it, so what
// one device sends must not keep the others busy. This is looked at before anything is played.

/** So many tokens stand in for fighters and infantry at no table. */
private const val MOST_TOKENS = 30

/** More than a player has of any other unit. */
private const val MOST_PIECES = 10

/** Ships that join in all of the battle, of both sides. */
private const val MOST_JOINING = 60

/** Everything done, by either side and in every battle since it was begun: some fifty for a long one. */
private const val MOST_COMMANDS = 200

/** Dice of all rolls together: four hundred rolls of a large fleet. */
private const val MOST_DICE = 16_000

/** How many of this unit a side can have. */
internal val UnitType.most: Int get() =
    if (this == UnitType.Fighter || this == UnitType.Infantry) MOST_TOKENS else MOST_PIECES

/** Whether these fleets can be shared. All that the odds let somebody enter can. */
internal fun Matchup.isWithinLimits(): Boolean = Side.entries.all { party(it).isWithinLimits() }

private fun Party.isWithinLimits(): Boolean =
    (counts.asSequence() + damaged.asSequence()).all { (type, count) -> count in 0..type.most } &&
        listOfNotNull(cargo?.infantry, cargo?.mechs).all { it in 0..MOST_AT_ONCE }

/** Whether a battle of [matchup] that went through [acts] can be shared. */
internal fun isWithinLimits(catalog: Catalog, matchup: Matchup, acts: List<CourseAct>): Boolean {
    val commands = acts.flatMap { (it as? CourseAct.Commands)?.commands.orEmpty() }
    if (acts.size > MOST_COMMANDS || commands.size > MOST_COMMANDS || !matchup.isWithinLimits()) return false
    val plays = commands.mapNotNull { (it as? FightCommand.Play)?.play }
    val joining = plays.filterIsInstance<Play.Add>()
    if (joining.any { it.count !in 1..MOST_AT_ONCE } || joining.sumOf { it.count } > MOST_JOINING) return false
    val most = Side.entries.associateWith { side ->
        val more = plays.count { it is Play.ExtraDie && it.on == side }
        mostDice(catalog.units(matchup, side, joining), catalog.units(matchup, side.enemy, joining)) + more
    }
    return commands.filterIsInstance<FightCommand.Roll>().sumOf { most.getValue(it.side) } <= MOST_DICE
}

/** The units that [side] ever has: those it begins with, and the ones [joining]. */
private fun Catalog.units(matchup: Matchup, side: Side, joining: List<Play.Add>): List<Pair<UnitProfile, Int>> {
    val party = matchup.party(side)
    return party.counts.mapNotNull { (type, count) -> card(party, type, matchup.field)?.let { it to count } } +
        joining.filter { it.on == side }.map { it.card to it.count }
}

/** The dice of a roll by all [own] units against [enemy] ones. */
private fun mostDice(own: List<Pair<UnitProfile, Int>>, enemy: List<Pair<UnitProfile, Int>>): Int {
    val targets = enemy.filter { (card, _) -> card.isShip && card.type != UnitType.Fighter }.sumOf { it.second }
    return own.sumOf { (card, count) -> count * card.mostDice(targets) }
}

private fun UnitProfile.mostDice(targets: Int): Int {
    val inCombat = when (val dice = combat?.dice) {
        null -> 0
        is Dice.Fixed -> dice.count
        Dice.PerOpponentNonFighterShip -> targets
    }
    return maxOf(
        inCombat,
        abilities.antiFighterBarrage?.dice ?: 0,
        abilities.spaceCannon?.dice ?: 0,
        abilities.bombardment?.dice ?: 0,
    )
}
