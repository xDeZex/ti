package orrery.combat

import orrery.catalog.CombatEffect
import orrery.catalog.RollType
import orrery.catalog.UnitAbility

/** What stands on both sides, as state numbers of their [Corps]. */
internal data class Standing(val attacker: Int, val defender: Int)

/** One moment of a battle: both sides may roll, then the hits take effect at once. */
internal class Step(
    val attackerRolls: (Standing) -> Volley = { Volley.none },
    val defenderRolls: (Standing) -> Volley = { Volley.none },
    /** The standing after hits on the attacker and on the defender. */
    val settle: (Standing, onAttacker: Hits, onDefender: Hits) -> Standing,
)

/** The steps before the first round, then of the first and of every later round. */
internal class Battle(
    val attacker: Corps,
    val defender: Corps,
    val opening: List<Step>,
    val firstRound: List<Step>,
    val laterRounds: List<Step>,
) {
    val start = Standing(attacker.full, defender.full)

    fun isOver(standing: Standing) = attacker.isEmpty(standing.attacker) || defender.isEmpty(standing.defender)
}

internal fun battle(field: Battlefield, attacker: Force, defender: Force): Battle {
    val a = Corps(field, attacker, defender)
    val d = Corps(field, defender, attacker)
    return when (field) {
        Battlefield.Space -> spaceBattle(a, d)
        Battlefield.Ground -> invasion(a, d)
    }
}

private fun spaceBattle(a: Corps, d: Corps) = Battle(
    a,
    d,
    opening = listOf(
        Step(
            attackerRolls = { cannonOffence(a, it.attacker, d, it.defender) },
            settle = explosive(a, d) { now, _, hits ->
                now.copy(defender = d.hit(now.defender, hits, assignment(a, now.attacker)))
            },
        ),
        Step(
            defenderRolls = { cannonOffence(d, it.defender, a, it.attacker) },
            settle = explosive(a, d) { now, hits, _ ->
                now.copy(attacker = a.hit(now.attacker, hits, assignment(d, now.defender)))
            },
        ),
    ) + startOfCombat(a, d) + listOf(
        // Not in the first round itself: what a barrage does then stays.
        Step(settle = { now, _, _ -> Standing(a.startRound(now.attacker), d.startRound(now.defender)) }),
        Step(
            attackerRolls = { a.abilityVolley(it.attacker, RollType.AntiFighterBarrage) },
            defenderRolls = { d.abilityVolley(it.defender, RollType.AntiFighterBarrage) },
            settle = { now, onAttacker, onDefender ->
                Standing(a.hit(now.attacker, onAttacker, barrage(d)), d.hit(now.defender, onDefender, barrage(a)))
            },
        ),
    ),
    firstRound = listOf(round(a, d, firstRound = true)),
    laterRounds = listOf(round(a, d, firstRound = false)),
)

/** Assault Cannon and ambushes, in the order of a battle that is played out. */
private fun startOfCombat(a: Corps, d: Corps): List<Step> = startTurns {
    val corps = if (it == Side.Attacker) a else d
    startAbilities(corps.effect(), corps.effect())
}.map { (side, ability) ->
    when (ability) {
        StartAbility.AssaultCannon -> Step(
            settle = explosive(a, d) { now, _, _ ->
                when (side) {
                    Side.Attacker ->
                        if (a.canAssault(now.attacker)) now.copy(defender = d.loseBigShip(now.defender)) else now

                    Side.Defender ->
                        if (d.canAssault(now.defender)) now.copy(attacker = a.loseBigShip(now.attacker)) else now
                }
            },
        )

        StartAbility.Ambush -> Step(
            attackerRolls = { if (side == Side.Attacker) a.ambushVolley(it.attacker) else Volley.none },
            defenderRolls = { if (side == Side.Defender) d.ambushVolley(it.defender) else Volley.none },
            settle = explosive(a, d) { now, onAttacker, onDefender ->
                val attacker = a.hit(now.attacker, onAttacker, assignment(d, now.defender))
                val defender = d.hit(now.defender, onDefender, assignment(a, now.attacker))
                // The start of combat lies in the first round.
                Standing(a.sustainedEarly(now.attacker, attacker), d.sustainedEarly(now.defender, defender))
            },
        )
    }
}

private fun invasion(a: Corps, d: Corps): Battle {
    val bombs = { now: Standing ->
        if (d.isShielded(now.defender, a, now.attacker)) {
            Volley.none
        } else {
            a.abilityVolley(now.attacker, RollType.Bombardment) { it.isShip }
        }
    }
    val bombardment = Step(
        attackerRolls = bombs,
        settle = { now, _, hits -> now.copy(defender = d.hit(now.defender, hits, Assignment.Sustain)) },
    )
    val landing = Step(
        defenderRolls = { now ->
            if (a.effect<CombatEffect.PreventUse>() != null) {
                Volley.none
            } else {
                d.abilityVolley(now.defender, RollType.SpaceCannon, a::cancelCannon) {
                    !a.disables(it, UnitAbility.SpaceCannon)
                }
            }
        },
        settle = { now, hits, _ -> now.copy(attacker = a.hit(now.attacker, hits, assignment(d, now.defender))) },
    )
    // L1Z1X bombard again after every round.
    val again = if (a.effect<CombatEffect.Bombard>() == null) {
        emptyList()
    } else {
        listOf(
            Step(
                attackerRolls = bombs,
                settle = { now, _, hits ->
                    val hurt = now.copy(defender = d.hit(now.defender, hits, Assignment.Sustain))
                    thrownBack(a, d, now, hurt, assignment(d, now.defender), Assignment.Sustain)
                },
            ),
        )
    }
    return Battle(
        a,
        d,
        opening = listOf(bombardment, landing),
        firstRound = listOf(round(a, d, firstRound = true)) + again,
        laterRounds = listOf(round(a, d, firstRound = false)) + again,
    )
}

/** One round of combat rolls. */
private fun round(a: Corps, d: Corps, firstRound: Boolean) = Step(
    attackerRolls = { a.combatVolley(it.attacker, firstRound, targets = d.bigShips(it.defender)) },
    defenderRolls = { d.combatVolley(it.defender, firstRound, targets = a.bigShips(it.attacker)) },
    settle = explosive(a, d) { before, onAttacker, onDefender ->
        // In space the first round's repairs come before the barrage, and on the ground nothing repairs itself.
        val now = if (firstRound) before else Standing(a.startRound(before.attacker), d.startRound(before.defender))
        val attackerSustains = assignment(d, now.defender)
        val defenderSustains = assignment(a, now.attacker)
        // The attacker answers first, as when it is played out: the defender's sustain finds what that throws back.
        val attacker = a.hit(now.attacker, onAttacker.answered(d, onDefender), attackerSustains)
        val back = if (attackerSustains == Assignment.Sustain) a.hitsBack(now.attacker, attacker) else 0
        val onBoth = onDefender.answered(a, onAttacker).run { copy(free = free + back) }
        val answered = now.copy(attacker = attacker)
        val hurt = answered.copy(defender = d.hit(now.defender, onBoth, defenderSustains))
        val after = thrownBack(a, d, answered, hurt, attackerSustains, defenderSustains)
        Standing(a.repairAfter(now.attacker, after.attacker), d.repairAfter(now.defender, after.defender))
    },
)

/** Valkyrie Particle Weave: [roller] adds a hit to these when the enemy made any. */
private fun Hits.answered(roller: Corps, enemyHits: Hits): Hits {
    val extra = roller.effect<CombatEffect.ExtraHits>() ?: return this
    return if (enemyHits.total > 0) copy(free = free + extra.value.fixed) else this
}

/** Hits that sustaining units throw back, until nobody does. */
private fun thrownBack(
    a: Corps,
    d: Corps,
    before: Standing,
    after: Standing,
    attackerSustains: Assignment,
    defenderSustains: Assignment,
): Standing {
    val onDefender = if (attackerSustains == Assignment.Sustain) a.hitsBack(before.attacker, after.attacker) else 0
    val onAttacker = if (defenderSustains == Assignment.Sustain) d.hitsBack(before.defender, after.defender) else 0
    if (onAttacker + onDefender == 0) return after
    val next = Standing(
        a.hit(after.attacker, Hits(onAttacker), attackerSustains),
        d.hit(after.defender, Hits(onDefender), defenderSustains),
    )
    return thrownBack(a, d, after, next, attackerSustains, defenderSustains)
}

/** Losing the Yin flagship takes every ship on both sides. */
private fun explosive(
    a: Corps,
    d: Corps,
    settle: (Standing, onAttacker: Hits, onDefender: Hits) -> Standing,
): (Standing, Hits, Hits) -> Standing = { before, onAttacker, onDefender ->
    val after = settle(before, onAttacker, onDefender)
    val everything = a.explodes(before.attacker, after.attacker) || d.explodes(before.defender, after.defender)
    if (everything) Standing(a.nothing, d.nothing) else after
}

private fun cannonOffence(shooter: Corps, shooterState: Int, target: Corps, targetState: Int): Volley {
    val screened = target.text<CombatEffect.PreventUse>(targetState) { UnitAbility.SpaceCannon in it.ability }
    return if (screened) {
        Volley.none
    } else {
        shooter.abilityVolley(
            shooterState,
            RollType.SpaceCannon,
            target::cancelCannon,
        )
    }
}

/** Maneuvering Jets. */
private fun Corps.cancelCannon(hits: DoubleArray): DoubleArray =
    effect<CombatEffect.CancelHits>()?.let { hits.cancelled(it.value.fixed) } ?: hits

private fun assignment(enemy: Corps, enemyState: Int) =
    if (enemy.forbidsSustain(enemyState)) Assignment.NoSustain else Assignment.Sustain

private fun barrage(roller: Corps) =
    if (roller.effect<CombatEffect.DamageShips>() != null) Assignment.RaidingBarrage else Assignment.Barrage

/** The data gives Assault Cannon's condition in words only. */
internal const val ASSAULT_SHIPS = 3

private fun Corps.canAssault(state: Int) =
    effect<CombatEffect.DestroyUnit>() != null && bigShips(state) >= ASSAULT_SHIPS
