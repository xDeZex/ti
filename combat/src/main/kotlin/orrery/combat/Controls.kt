package orrery.combat

import orrery.catalog.Catalog
import orrery.catalog.RollType
import orrery.catalog.UnitProfile
import orrery.catalog.UnitType

// What each Play can be used on at this moment.

/** The most dice, hits or ships that one play takes. */
const val MOST_AT_ONCE = 20

/** Whether any play fits. A battle that was called off stays so, but for a step back. */
val Fight.canPlay: Boolean get() = ending != Ending.Draw

/** [side]'s dice on the table that can still change: until somebody rolls again, also when the battle is over. */
fun Fight.changeable(side: Side): Salvo? = if (canPlay) exchanged.lastOrNull { it.side == side } else null

/** How many hits on [side] can still be cancelled, those it has taken included. */
fun Fight.cancellable(side: Side): Int = if (canPlay) tally(side).cancellable else 0

fun Fight.canAddHits(side: Side): Boolean = canPlay && standing(side).isNotEmpty()

/** The ships of [side], and its cannon beside them, that can have a die more for [roll]. */
fun Fight.extraDieFor(side: Side, roll: RollType = RollType.Combat): List<Ship> {
    if (!canPlay) return emptyList()
    // Once the dice lie, a ship that has been lost since has rolled with the rest.
    val lies = lying(side)?.roll == roll
    // A barrage comes once.
    if (roll != RollType.Combat && !lies && FightStep.Roll(side, roll) !in steps) return emptyList()
    val ships = if (lies) shipsWhenRolled(checkNotNull(lying(side))) else squads(side)
    return shooters(side, roll, ships).filter { it.card.rolls(roll) }.flatMap { it.ships }.filter { it.stands }
}

private fun UnitProfile.rolls(roll: RollType) = if (roll == RollType.Combat) combat != null else ability(roll) != null

/** A ship that Direct Hit can answer. Playing it on an [immune] one is against the rules. */
data class DirectHitTarget(val card: UnitProfile, val ship: Ship, val immune: Boolean)

/** The ships of [side] that sustained in its latest answer. */
fun Fight.directHitOn(side: Side): List<DirectHitTarget> {
    if (field != Battlefield.Space) return emptyList()
    val last = answers(side).lastOrNull()?.takeIf { canPlay && !it.directHit } ?: return emptyList()
    return squads(side).flatMap { squad ->
        squad.ships.filter {
            it.id in last.losses.sustained && (it.stands || it.id in last.losses.destroyed)
        }.map { DirectHitTarget(squad.card, it, squad.card.immuneToDirectHit) }
    }
}

/** The ships of [side] that can be destroyed or removed. */
fun Fight.standing(side: Side): List<Ship> =
    if (canPlay) squads(side).flatMap { it.ships }.filter { it.stands } else emptyList()

fun Fight.damageable(side: Side): List<Ship> = if (canPlay) {
    squads(side).filter { it.card.abilities.sustainDamage }.flatMap { it.ships }.filter { it.state == ShipState.Whole }
} else {
    emptyList()
}

fun Fight.repairable(side: Side): List<Ship> = standing(side).filter { it.state == ShipState.Damaged }

/** The cards of the units that can join [side]. */
fun Catalog.arrivals(fight: Fight, side: Side): List<UnitProfile> = if (fight.canPlay) {
    UnitType.entries.mapNotNull { card(fight.matchup.party(side), it, fight.field) }
        .filter { canFight(it, fight.field, side) }
} else {
    emptyList()
}

/** Nobody retreats from a planet. */
fun Fight.canForceRetreat(side: Side): Boolean =
    field == Battlefield.Space && ending == null && retreating != side && standing(side).isNotEmpty()

/** Whether [side] has announced a retreat that can be stopped; at the latest when it has just left. */
fun Fight.canBlockRetreat(side: Side): Boolean = canPlay && retreating == side

/** Whether [play] would do anything now. */
fun Fight.fits(play: Play): Boolean {
    val on = play.on
    return canPlay && when (play) {
        is Play.Bonus -> play.amount != 0 && play.rolls.any { matters(on, it) && fits(on, it, play.ships) }

        is Play.Reroll -> play.dice.isNotEmpty() &&
            changeable(on)?.dice?.indices?.toSet().orEmpty().containsAll(play.dice)

        is Play.ChangeDie -> play.amount != 0 && play.die in changeable(on)?.dice?.indices ?: IntRange.EMPTY

        is Play.ExtraDie -> extraDieFor(on, play.roll).any { it.id == play.ship }

        is Play.CancelHits -> play.hits > 0 && cancellable(on) > 0

        is Play.AddHits -> play.hits in 1..MOST_AT_ONCE && canAddHits(on)

        is Play.DirectHit -> directHitOn(on).any { it.ship.id == play.ship }

        is Play.Destroy -> standing(on).has(play.ships)

        is Play.Remove -> standing(on).has(play.ships)

        is Play.Damage -> damageable(on).has(play.ships)

        is Play.Repair -> repairable(on).has(play.ships)

        is Play.Add -> play.count in 1..MOST_AT_ONCE && field.fights(play.card)

        is Play.Retreat -> if (play.leaves) canForceRetreat(on) else canBlockRetreat(on)

        is Play.HoldFire -> (step as? FightStep.Roll)?.let { it.side == on && it.roll in optionalRolls } == true

        is Play.FreeRoll -> play.dice in 1..MOST_AT_ONCE && play.hitsOn in 1..FACES

        is Play.Draw -> ending == null
    }
}

/** Whether dice of this kind lie, or can still come. Combat rolls always can. Nothing modifies an ambush. */
private fun Fight.matters(side: Side, roll: RollType): Boolean = if (roll == RollType.Ambush) {
    false
} else {
    roll == RollType.Combat ||
        lying(side)?.roll == roll || FightStep.Roll(side, roll) in steps ||
        (roll == RollType.AntiFighterBarrage && barrageCanCome)
}

private fun Fight.fits(side: Side, roll: RollType, ships: Rollers): Boolean = when (ships) {
    Rollers.All -> true
    is Rollers.OfType -> shooters(side, roll).any { it.card.type == ships.unit }
    is Rollers.One -> shooters(side, roll).any { squad -> squad.ships.any { it.id == ships.ship } }
}

private fun List<Ship>.has(ids: Set<Int>) = ids.isNotEmpty() && map { it.id }.containsAll(ids)

/** What speaks against a command that fits. It is said, and never stops anyone. */
enum class FightAdvice {
    /** A hit that is for other ships first goes to a fighter. */
    FighterTakesShipHit,

    /** A ship sustains twice in one exchange, repaired in between. */
    SustainsAgain,

    /** A ship sustains though an enemy ship keeps it from that. */
    SustainForbidden,

    /** Direct Hit on a ship that it cannot destroy. */
    ImmuneToDirectHit,

    /** The retreat was stopped for this round. */
    RetreatBlocked,
}

fun Fight.advice(command: FightCommand): List<FightAdvice> = when (command) {
    is FightCommand.Take -> advice(command.losses)

    is FightCommand.Announce ->
        listOfNotNull(FightAdvice.RetreatBlocked.takeIf { command.leaves && isBlocked(command.side) })

    is FightCommand.Play -> {
        val hit = command.play as? Play.DirectHit
        val immune = hit != null && directHitOn(hit.on).any { it.ship.id == hit.ship && it.immune }
        listOfNotNull(FightAdvice.ImmuneToDirectHit.takeIf { immune })
    }

    is FightCommand.Roll, is FightCommand.Choose, is FightCommand.Name -> emptyList()
}

/** What speaks against [losses] as the answer that is due. */
fun Fight.advice(losses: Losses): List<FightAdvice> {
    val due = step as? FightStep.TakeHits ?: return emptyList()
    val (fighters, others) = squads(due.side).partition { it.card.type == UnitType.Fighter }
    val byFighters = fighters.flatMap { it.ships }.count { it.id in losses.destroyed }
    val spared = others.any { it.after(losses).standing > 0 }
    return listOfNotNull(
        FightAdvice.FighterTakesShipHit.takeIf { spared && byFighters > due.hits - due.nonFighter },
        FightAdvice.SustainsAgain.takeIf { losses.sustained.any(sustained(due.side)::contains) },
        FightAdvice.SustainForbidden.takeIf { losses.sustained.isNotEmpty() && cannotSustain(due.side) },
    )
}

private fun Fight.isBlocked(side: Side): Boolean {
    val last = plays.filter { it.round == round }.mapNotNull { it.play as? Play.Retreat }.lastOrNull { it.on == side }
    return last?.leaves == false
}
