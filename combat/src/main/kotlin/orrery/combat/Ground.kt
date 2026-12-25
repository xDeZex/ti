package orrery.combat

import orrery.catalog.CombatEffect
import orrery.catalog.CombatWindow
import orrery.catalog.RollType
import orrery.catalog.UnitAbility
import orrery.catalog.UnitProfile

// The invasion of one planet: bombardment, space cannon defence, and then combat between the ground forces.

/** The steps of a round on the ground. What comes before the first one is done before anybody lands or fights. */
internal fun Fight.groundSteps(): List<FightStep> = if (round == 1) {
    listOf(
        FightStep.Roll(Side.Attacker, RollType.Bombardment),
        FightStep.Window(CombatWindow.AfterUnitAbilityRoll),
        FightStep.Roll(Side.Defender, RollType.SpaceCannon),
        FightStep.Window(CombatWindow.AfterUnitAbilityRoll),
        FightStep.Window(CombatWindow.StartOfGroundCombat),
    ) + groundRound()
} else {
    groundRound()
}

private fun Fight.groundRound(): List<FightStep> = listOfNotNull(
    FightStep.Window(CombatWindow.StartOfGroundRound),
    FightStep.Roll(Side.Attacker),
    FightStep.Roll(Side.Defender),
    FightStep.Window(CombatWindow.AfterRoll),
    repairOf(Side.Attacker),
    repairOf(Side.Defender),
    FightStep.Window(CombatWindow.EndOfGroundRound),
) + if (powers(Side.Attacker).effect<CombatEffect.Bombard>() == null) {
    emptyList()
} else {
    // L1Z1X bombard again after every round.
    listOf(
        FightStep.Roll(Side.Attacker, RollType.Bombardment),
        FightStep.Window(CombatWindow.AfterUnitAbilityRoll),
    )
}

/** Whether a [roll] here is one of those before the first round. */
fun Fight.isOpening(roll: RollType): Boolean = when (roll) {
    RollType.SpaceCannon -> true

    // Harrow comes at the end of a round.
    RollType.Bombardment -> if (step is FightStep.Roll) !hasBegun else isBeforeLanding

    RollType.Combat, RollType.AntiFighterBarrage, RollType.Ambush -> false
}

/** Whether the attacker puts structures of its own in the place of those on a planet that it takes: L1Z1X. */
val Fight.takesOverStructures: Boolean
    get() = field == Battlefield.Ground && matchup.attacker.faction?.value == "l1z1x"

/** Whether something keeps [side] from a [roll] altogether. */
internal fun Fight.isPrevented(side: Side, roll: RollType): Boolean = when (roll) {
    RollType.SpaceCannon -> isScreened(side.enemy) ||
        (field == Battlefield.Ground && powers(side.enemy).effect<CombatEffect.PreventUse>() != null)

    RollType.Bombardment -> isShielded(side.enemy)

    RollType.Combat, RollType.AntiFighterBarrage, RollType.Ambush -> false
}

/** Whether a unit of [side] has a Planetary Shield that its enemy cannot get past. */
fun Fight.isShielded(side: Side): Boolean {
    fun standing(of: Side) = (squads(of) + guns[of].orEmpty()).filter { it.standing > 0 }.map { it.card }
    return powers(side.enemy).isShieldedOff(standing(side.enemy), standing(side))
}

/** Whether one of the enemy's [targets] has a Planetary Shield that this side, with its [own] units, cannot get past. */
internal fun Powers.isShieldedOff(own: Collection<UnitProfile>, targets: Collection<UnitProfile>): Boolean {
    val lifted = effect<CombatEffect.IgnoreAbility>() != null || own.any { card ->
        of(card).any { it is CombatEffect.RemoveAbility && UnitAbility.PlanetaryShield in it.ability }
    }
    return !lifted && targets.any {
        it.abilities.planetaryShield && !disables(it, UnitAbility.PlanetaryShield)
    }
}

/** Whether the hits that are dealt with are those of the bombardment before anybody has landed. */
val Fight.isBeforeLanding: Boolean
    get() = !hasBegun && exchange.round == 0 && exchanged.lastOrNull()?.roll == RollType.Bombardment

private fun Fight.combatSalvo(side: Side) = exchanged.lastOrNull { it.side == side && it.roll == RollType.Combat }

/** Where among the replies both sides have rolled for combat, or null before that. */
internal val Fight.placeOfAnswer: Int?
    get() = Side.entries.map { combatSalvo(it)?.after ?: return null }.max()

/** Valkyrie Particle Weave: the hits on [side] that its enemy adds since [side] has made any itself in this round. */
fun Fight.answeringHits(side: Side): Int {
    if (placeOfAnswer == null) return 0
    return powers(side.enemy).answeringHits(checkNotNull(combatSalvo(side)).hits)
}

/** Valkyrie Particle Weave: the hits that this side adds when its enemy has made [enemyHits] in a round. */
internal fun Powers.answeringHits(enemyHits: Int): Int =
    if (enemyHits > 0) effect<CombatEffect.ExtraHits>()?.value?.fixed ?: 0 else 0

/** The hits that units of [side] have thrown back since the last roll, for those that they sustained. */
fun Fight.hitsThrownBack(side: Side): Int = exchange.replies.filter { it.side == side }.sumOf(::thrownBack)

/** The hits that the units which have sustained in [reply] make at once on the other side. */
internal fun Fight.thrownBack(reply: Reply): Int {
    if (reply !is Reply.Took || field != Battlefield.Ground) return 0
    // Only during ground combat, which begins before its first roll.
    if (reply.round == 0) return 0
    return squads(reply.side).sumOf { squad ->
        powers(reply.side).thrownBack(squad.card, squad.ships.count { it.id in reply.losses.sustained })
    }
}

/** The hits that so many units of [card] throw back when they have [sustained]. */
internal fun Powers.thrownBack(card: UnitProfile, sustained: Int): Int {
    val text = of(card).firstNotNullOfOrNull { it as? CombatEffect.ProduceHits } ?: return 0
    return sustained * text.value.fixed
}
