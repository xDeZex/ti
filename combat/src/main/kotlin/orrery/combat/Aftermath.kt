package orrery.combat

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import orrery.catalog.CombatEffect
import orrery.catalog.EffectTarget
import orrery.catalog.UnitAbility
import orrery.catalog.UnitType

/** What the owner of [on] gave up at the end for want of room, [ships] of all that they could choose [from]. */
@Serializable
data class Settled(val on: Side, val from: Set<Ship>, val ships: Set<Int>)

/** What the cards in play do to ships without anyone playing them. Only which ship is ever asked for. */
@Serializable
enum class Aftermath {
    /** The hits of an anti-fighter barrage destroy fighters, all alike. The rest of them is lost. */
    @SerialName("barrage")
    Barrage,

    /** Barrage hits beyond the fighters damage ships that can sustain, as the side that rolled chooses. */
    @SerialName("raid")
    Raid,

    /** Damaged ships that repair themselves as a round starts. */
    @SerialName("selfRepair")
    SelfRepair,

    /** A damaged ship that did not sustain in the round is repaired after its hits. */
    @SerialName("repair")
    Repair,

    /** Assault Cannon destroys a ship at the start of combat, as its owner chooses. No fighter, and nothing sustains it. */
    @SerialName("assault")
    Assault,

    /** A ship was destroyed that takes all others with it. */
    @SerialName("explosion")
    Explosion,

    /** Fighters and ground forces that nothing can carry are removed: they are not destroyed. */
    @SerialName("capacity")
    Capacity,
}

internal val CombatEffect.takesEveryShip get() = this is CombatEffect.DestroyUnit && target == EffectTarget.Both

internal val CombatEffect.forbidsSustain get() =
    this is CombatEffect.PreventUse && UnitAbility.SustainDamage in ability

/** The ships that can be chosen at the [FightStep.Choose] that is due. */
fun Fight.choosable(): List<Ship> = (step as? FightStep.Choose)?.let { eligible(it.on, it.effect) }.orEmpty()

/** What the odds would choose: the best ships, or to give up the ones that are missed least. Only ever offered. */
fun Fight.suggestedChoice(): Set<Int> =
    (step as? FightStep.Choose)?.let { due -> choosable().take(due.ships).map { it.id }.toSet() }.orEmpty()

/** Whether [ships] is a full answer to the [FightStep.Choose] that is due. A space dock spares fighters only. */
fun Fight.acceptsChoice(ships: Set<Int>): Boolean {
    val due = step as? FightStep.Choose ?: return false
    val fits = due.effect != Aftermath.Capacity ||
        units(due.on).filter { it.card.type != UnitType.Fighter }.flatMap { it.ships }
            .count { it.id in ships } >= hold(due.on).groundForcesOver
    return ships.size == due.ships && fits && choosable().map { it.id }.containsAll(ships)
}

/** The ships of side [on] that [effect] can work on, those first that the odds would choose. */
private fun Fight.eligible(on: Side, effect: Aftermath): List<Ship> {
    val spent = sustainedInRound(on)
    val late = joinedSinceTheHits()
    return when (effect) {
        Aftermath.Repair -> squads(on).flatMap { it.ships }
            .filter { it.state == ShipState.Damaged && it.id !in spent }

        Aftermath.SelfRepair -> squads(on)
            .filter { squad -> powers(on).of(squad.card).any { it is CombatEffect.Repair } }
            .flatMap { it.ships }.filter { it.state == ShipState.Damaged }

        Aftermath.Explosion -> squads(on).flatMap { it.ships }.filter { it.stands }

        Aftermath.Barrage -> squads(on).filter { it.card.type == UnitType.Fighter }.flatMap { it.ships }
            .filter { it.stands && it.id !in late }

        Aftermath.Raid -> squads(on).filter { it.card.abilities.sustainDamage }.flatMap { it.ships }
            .filter { it.state == ShipState.Whole && it.id !in late }

        Aftermath.Capacity -> tooMany(on)

        Aftermath.Assault -> assaultable(on)
    }
}

/** The ships that came when the hits were already handed out. A barrage has not shot at them. */
internal fun Fight.joinedSinceTheHits(): Set<Int> = exchange.replies.drop(exchange.handedOut?.replies ?: 0)
    .filterIsInstance<Reply.Played>()
    .flatMap { reply -> List((reply.play as? Play.Add)?.count ?: 0) { reply.arrival + it } }.toSet()

/** How many ships of side [on] it works on. */
private fun Fight.reach(on: Side, effect: Aftermath): Int = when (effect) {
    Aftermath.Repair -> powers(on).effect<CombatEffect.Repair>()?.value?.fixed ?: 0

    Aftermath.SelfRepair, Aftermath.Explosion -> Int.MAX_VALUE

    Aftermath.Barrage -> barrageOn(on)

    Aftermath.Assault -> if (isAssaulted(on)) 1 else 0

    Aftermath.Raid -> if (powers(on.enemy).effect<CombatEffect.DamageShips>() == null) {
        0
    } else {
        val fighters = exchange.replies.filterIsInstance<Reply.Followed>()
            .filter { it.side == on && it.effect == Aftermath.Barrage }.sumOf { it.ships.size }
        barrageOn(on) - fighters
    }

    // Nothing is removed that may have had its place for all the battle knows.
    Aftermath.Capacity -> hold(on).run {
        when {
            !isKnown -> 0
            groundForcesFirst -> groundForcesOver
            else -> over
        }
    }
}

/** The [due] effect works, or waits for its owner where there are more ships than it reaches. */
internal fun Fight.settle(due: FightStep.Settle): Fight = settle(due, then = steps.drop(1))

private fun Fight.settle(due: FightStep.Settle, then: List<FightStep>): Fight {
    val passed = copy(steps = then)
    val ships = eligible(due.on, due.effect)
    val count = minOf(ships.size, reach(due.on, due.effect))
    val oneWay = count == 0 || count == ships.size || due.effect == Aftermath.Barrage ||
        (due.effect in givenUp && areAlike(due.on, ships))
    return if (oneWay) {
        val after = passed.followed(due.on, due.effect, ships.take(count))
        // With the ground forces that have to go in any case, fighters may.
        val more = due.effect == Aftermath.Capacity && count > 0
        if (more) after.settle(due, after.steps) else after
    } else {
        val chooser = if (due.effect == Aftermath.Raid) due.on.enemy else due.on
        val asked = passed.copy(steps = listOf(FightStep.Choose(chooser, due.effect, due.on, count)) + passed.steps)
        val before = settled.firstOrNull { it.on == due.on && it.from == ships.toSet() }
        if (due.effect == Aftermath.Capacity && before != null) asked.choose(before.ships) else asked
    }
}

/** The effects whose choice is only what to lose: of ships that are all alike it makes no difference. */
private val givenUp = setOf(Aftermath.Capacity, Aftermath.Assault)

private fun Fight.areAlike(side: Side, ships: List<Ship>): Boolean {
    val ids = ships.map { it.id }.toSet()
    return units(side).count { squad -> squad.ships.any { it.id in ids } } == 1 &&
        ships.distinctBy { it.state }.size == 1
}

/** Changes nothing unless it [acceptsChoice]. */
internal fun Fight.choose(ships: Set<Int>): Fight {
    if (!acceptsChoice(ships)) return this
    val due = step as FightStep.Choose
    val answer = Settled(due.on, choosable().toSet(), ships)
    val isLast = due.effect == Aftermath.Capacity && ending != null
    return copy(
        steps = steps.drop(1),
        settled = if (isLast) settled.filter { it.on != due.on } + answer else settled,
    ).followed(due.on, due.effect, choosable().filter { it.id in ships })
}

private fun Fight.followed(on: Side, effect: Aftermath, ships: List<Ship>): Fight =
    Reply.Followed(on, effect, ships.map { it.id }.toSet()).let { reply ->
        if (ships.isEmpty()) with(reply) else replying(exchange.replies + reply)
    }

/** Whether a ship was destroyed since the last roll that has yet to take the others with it. */
internal val Fight.explodes: Boolean get() = this.field == Battlefield.Space && Side.entries.any { side ->
    val gone = began(side).flatMap { it.ships }.filter { it.state == ShipState.Lost }.map { it.id }.toSet()
    squads(side).any { squad ->
        powers(side).of(squad.card).any { it.takesEveryShip } &&
            squad.ships.any { it.state == ShipState.Lost && it.id !in gone }
    }
} && exchange.replies.none { it is Reply.Followed && it.effect == Aftermath.Explosion } &&
    Side.entries.any { standsOn(it) }

private fun Fight.standsOn(side: Side) = squads(side).any { it.standing > 0 }

internal fun Fight.exploded(): Fight = Side.entries.fold(this) { fight, side ->
    fight.followed(side, Aftermath.Explosion, fight.eligible(side, Aftermath.Explosion))
}

/** The squads after [effect] on [ships]. */
internal fun List<Squad>.after(effect: Aftermath, ships: Set<Int>): List<Squad> = when (effect) {
    Aftermath.SelfRepair, Aftermath.Repair -> repaired(ships)
    Aftermath.Explosion, Aftermath.Barrage, Aftermath.Assault -> map { it.after(Losses(destroyed = ships)) }
    Aftermath.Raid -> map { it.after(Losses(sustained = ships)) }
    Aftermath.Capacity -> map { it.without(ships) }
}
