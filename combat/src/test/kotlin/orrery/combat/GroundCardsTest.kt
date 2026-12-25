package orrery.combat

import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import orrery.catalog.FactionId
import orrery.catalog.RollType
import orrery.catalog.UnitType
import orrery.catalog.UnitType.Dreadnought
import orrery.catalog.UnitType.Flagship
import orrery.catalog.UnitType.Infantry
import orrery.catalog.UnitType.Mech
import orrery.catalog.UnitType.Pds
import orrery.catalog.UnitType.WarSun

private val A = Side.Attacker
private val D = Side.Defender
private val COMBAT = RollType.Combat
private val BOMB = RollType.Bombardment
private val CANNON = RollType.SpaceCannon

/** One scripted battle per card, the expected outcome from the card's text, on each side that may use it. */
class GroundCardsTest {
    private val wrong = mutableListOf<String>()
    private fun <T> row(name: String, expected: T, actual: T) {
        if (expected != actual) wrong += "$name: expected $expected, was $actual"
    }

    private fun army(faction: String, vararg units: Pair<UnitType, Int>) = party(*units).of(faction)

    private fun battle(a: Party, d: Party, seed: Long = 1) =
        checkNotNull(Matchup(Battlefield.Ground, a, d).fight(catalog, seed)) { "no battle $a $d" }

    /** What the units of [type] of [side] need, and how many dice they roll, for [roll]. */
    private fun Fight.dice(side: Side, type: UnitType, roll: RollType = COMBAT) =
        toRoll(side, roll).filter { it.card.type == type }.map { it.needs }.sorted()

    /** A party pair with [own] on [side]. */
    private fun sided(side: Side, own: Party, other: Party) = if (side == A) own to other else other to own

    /** Goes on until the combat of round [round] is about to be rolled. */
    private fun Fight.toCombat(round: Int = 1): Fight = generateSequence(this) { f ->
        if (f.ending != null || (f.round == round && f.step == FightStep.Roll(A))) {
            null
        } else if (f.fits(Play.HoldFire(A))) {
            f.play(Play.HoldFire(A))
        } else if (f.fits(Play.HoldFire(D))) {
            f.play(Play.HoldFire(D))
        } else {
            f.next()
        }
    }.last()

    private val big = arrayOf(Infantry to 8, Mech to 2)

    /** How the combat needs of round 1 and 2 and those of the unit abilities change with [modifier] on [side]. */
    private fun modifierRow(
        name: String,
        side: Side,
        faction: String,
        modifier: String,
        round1: Int,
        round2: Int,
        enemy: String = "hacan",
        enemy1: Int = 0,
    ) {
        val own = if (side == A) {
            army(faction, Infantry to 8, Mech to 2, Dreadnought to 1)
        } else {
            army(faction, Infantry to 8, Mech to 2, Pds to 2)
        }
        val other = if (side == A) army(enemy, *big) else army(enemy, *big, Dreadnought to 1)
        fun at(party: Party): List<List<Int>> {
            val (a, d) = sided(side, party, other)
            val f = battle(a.copy(bonus = a.bonus), d)
            val abilities = if (side == A) f.dice(A, Dreadnought, BOMB) else f.dice(D, Pds, CANNON)
            return listOf(
                f.toCombat(1).dice(side, Infantry),
                f.toCombat(2).dice(side, Infantry),
                f.toCombat(1).dice(side.enemy, Infantry),
                abilities,
            )
        }
        val without = at(own)
        val with = at(own.using(modifier))
        row("$name $side round 1", without[0].take(1).map { it + round1 }, with[0].take(1))
        row("$name $side round 2", without[1].take(1).map { it + round2 }, with[1].take(1))
        row("$name $side enemy combat", without[2].take(1).map { it + enemy1 }, with[2].take(1))
        row("$name $side unit ability dice untouched", without[3], with[3])
    }

    @Test
    fun `combat modifiers`() {
        for (side in Side.entries) {
            // Morale Boost, Supercharge: one combat round.
            modifierRow("mb", side, "sol", "mb", -1, 0)
            modifierRow("sc", side, "naaz", "sc", -1, 0)
            // Tekklar Legion: the whole invasion combat; against the N'orr also -1 for them.
            modifierRow("tekklar", side, "sol", "tekklar", -1, -1)
            modifierRow("tekklar vs sardakk", side, "sol", "tekklar", -1, -1, enemy = "sardakk", enemy1 = 1)
            modifierRow("winnucommander", side, "winnu", "winnucommander", -2, -2)
            // Faction abilities, always on: compared with the same stats without the faction text.
            for ((faction, by) in listOf("jolnar" to 1, "sardakk" to -1)) {
                val (a, d) = sided(
                    side,
                    army(faction, Infantry to 8, Dreadnought to 1),
                    army(
                        "hacan",
                        *big,
                        Dreadnought to 1,
                    ),
                )
                val f = battle(a, d).toCombat()
                val printed = catalog.card(army(faction), Infantry, Battlefield.Ground)!!.combat!!.hitsOn
                row("$faction passive $side", printed + by, f.dice(side, Infantry).first())
                if (side == A) {
                    val ship = catalog.card(army(faction), Dreadnought, Battlefield.Ground)!!
                    row(
                        "$faction passive leaves bombardment",
                        ship.abilities.bombardment!!.hitsOn,
                        battle(a, d).dice(A, Dreadnought, BOMB).first(),
                    )
                }
            }
        }
    }

    @Test
    fun `extra dice and rerolls`() {
        val inv = army("sol", Infantry to 4, Mech to 1, Dreadnought to 2)
        val def = army("hacan", Infantry to 4, Mech to 1, Pds to 2)
        val opened = army("hacan", Infantry to 4, Mech to 1)
        fun Fight.n(side: Side, roll: RollType = COMBAT) = toRoll(side, roll).size
        // Plasma Scoring and the Argent commander: one die more for each roll of a unit ability, none in combat.
        for ((card, faction) in listOf("ps" to "sol", "argentcommander" to "argent")) {
            val a = army(faction, Infantry to 4, Dreadnought to 2)
            val d = army(faction, Infantry to 4, Pds to 2)
            row("$card bombardment", battle(a, opened).n(A, BOMB) + 1, battle(a.using(card), opened).n(A, BOMB))
            row("$card cannon", battle(inv, d).n(D, CANNON) + 1, battle(inv, d.using(card)).n(D, CANNON))
            row(
                "$card attacker combat",
                battle(a, opened).toCombat().n(A),
                battle(a.using(card), opened).toCombat().n(A),
            )
            row("$card defender combat", battle(inv, d).toCombat().n(D), battle(inv, d.using(card)).toCombat().n(D))
        }
        val both = army("argent", Infantry to 4, Dreadnought to 2).using("ps", "argentcommander")
        row("ps and argentcommander stack", 4, battle(both, opened).n(A, BOMB))
        // Sol's agent: one ground force, one die, one round, for anyone.
        for (side in Side.entries) {
            for (faction in listOf("sol", "hacan")) {
                val (a, d) = sided(side, army(faction, Infantry to 8), army("hacan", Infantry to 8))
                val (a2, d2) = sided(side, army(faction, Infantry to 8).using("solagent"), army("hacan", Infantry to 8))
                row("solagent $faction $side round 1", 9, battle(a2, d2).toCombat().n(side))
                row("solagent $faction $side other side", 8, battle(a2, d2).toCombat().n(side.enemy))
                val later = battle(a2, d2).toCombat(2)
                row("solagent $faction $side round 2", later.squads(side).sumOf { it.standing }, later.n(side))
                row("solagent $faction $side plain", 8, battle(a, d).toCombat().n(side))
            }
        }
        // N.A.A.Z. flagship: each own mech one die more while it is in the system, on either side.
        for (side in Side.entries) {
            val (a, d) = sided(
                side,
                army("naaz", Infantry to 3, Mech to 2, Flagship to 1),
                army("hacan", Infantry to 8),
            )
            val f = battle(a, d).toCombat()
            val printed = catalog.card(army("naaz"), Mech, Battlefield.Ground)!!.combat!!.dice.let {
                (it as orrery.catalog.Dice.Fixed).count
            }
            row("naaz_flagship $side mech dice", 2 * (printed + 1), f.dice(side, Mech).size)
            row("naaz_flagship $side infantry dice", 3, f.dice(side, Infantry).size)
        }
        // Fire Team and the Jol-Nar commander: rerolls of combat dice resp. unit ability dice only.
        fun Fight.rerolled(side: Side, roll: RollType = COMBAT) =
            salvo(side, roll)?.dice.orEmpty().count { it.rerolled != null }
        for (side in Side.entries) {
            val me = army("sol", Infantry to 30, if (side == A) Dreadnought to 2 else Pds to 2)
            val other = if (side == A) army("hacan", Infantry to 30) else army("sol", Infantry to 30, Dreadnought to 2)
            val (a, d) = sided(side, me.using("fire_team"), other)
            var f = battle(a, d)
            val abilityRoll = if (side == A) BOMB else CANNON
            while (f.step != FightStep.Roll(side, abilityRoll)) f = f.next()
            row("fire_team $side ability roll", 0, f.roll().rerolled(side, abilityRoll))
            var c = battle(a, d).toCombat().roll().roll()
            row("fire_team $side round 1 rerolls misses", true, c.rerolled(side) > 0)
            c = c.toCombat(2).roll().roll()
            row("fire_team $side reaches round 2", 2, c.round)
            row("fire_team $side round 2", 0, c.rerolled(side))
            val (ja, jd) = sided(
                side,
                army(
                    "jolnar",
                    Infantry to 8,
                    if (side ==
                        A
                    ) {
                        Dreadnought to 3
                    } else {
                        Pds to 2
                    },
                ).using("jolnarcommander"),
                other,
            )
            val seeds = 1L..30
            row(
                "jolnarcommander $side rerolls ability dice",
                true,
                seeds.any { s ->
                    var g = battle(ja, jd, s)
                    while (g.step != FightStep.Roll(side, abilityRoll)) g = g.next()
                    g.roll().rerolled(side, abilityRoll) > 0
                },
            )
            row("jolnarcommander $side not combat", 0, battle(ja, jd).toCombat().roll().roll().rerolled(side))
        }
    }

    /** The first battle of these whose dice made hits for [roll] of [side], right after that roll. */
    private fun hitting(a: Party, d: Party, side: Side, roll: RollType, atLeast: Int = 1): Fight =
        (1L..3000).firstNotNullOf { s ->
            var f = battle(a, d, s)
            while (f.step != FightStep.Roll(side, roll) && f.ending == null) {
                f =
                    if (f.fits(Play.HoldFire(f.defenderIfRolling())) && f.step is FightStep.Roll &&
                        (f.step as FightStep.Roll).roll != roll
                    ) {
                        f.play(Play.HoldFire((f.step as FightStep.Roll).side))
                    } else {
                        f.next()
                    }
            }
            f.takeIf { it.ending == null }?.roll()?.takeIf { it.salvo(side, roll)!!.hits >= atLeast }
        }

    private fun Fight.defenderIfRolling() = (step as? FightStep.Roll)?.side ?: D

    private fun Fight.dueOn(side: Side) = due().filter { it.side == side }.sumOf { it.hits }

    @Test
    fun `multiplied, cancelled and lowered hits`() {
        val inv = army("sol", Infantry to 6, Mech to 2, Dreadnought to 2)
        val opened = army("hacan", Infantry to 9, Mech to 2)
        val def = army("hacan", Infantry to 9, Pds to 2)
        // X-89: hits of bombardment and ground combat doubled, not those of space cannon.
        hitting(inv.using("x89c4"), opened, A, BOMB).let {
            row(
                "x89c4 bombardment",
                it.salvo(A, BOMB)!!.dice.sumOf { x -> x.worth } * 2,
                it.dueOn(D),
            )
        }
        hitting(inv, def.using("x89c4"), D, CANNON).let {
            row("x89c4 cannon", it.salvo(D, CANNON)!!.dice.sumOf { x -> x.worth }, it.dueOn(A))
        }
        for (side in Side.entries) {
            val (a, d) = sided(side, army("sol", Infantry to 9).using("x89c4"), army("hacan", Infantry to 20))
            val f = battle(a, d).toCombat().roll().roll()
            row("x89c4 combat $side", f.salvo(side)!!.dice.sumOf { it.worth } * 2, f.dueOn(side.enemy))
        }
        // Maneuvering Jets: one cannon hit less.
        hitting(inv.using("mjets"), def, D, CANNON).let { row("mjets", it.salvo(D, CANNON)!!.hits - 1, it.dueOn(A)) }
        // Bunker -4 on bombardment, AMD -1 on cannon against the owner.
        val plain = battle(inv, opened).dice(A, Dreadnought, BOMB)
        row("bunker", plain.map { it + 4 }, battle(inv, opened.using("bunker")).dice(A, Dreadnought, BOMB))
        row(
            "bunker leaves combat",
            battle(inv, opened).toCombat().dice(A, Infantry),
            battle(inv, opened.using("bunker")).toCombat().dice(A, Infantry),
        )
        row(
            "amd",
            battle(inv, def).dice(D, Pds, CANNON).map {
                it + 1
            },
            battle(inv.using("amd"), def).dice(D, Pds, CANNON),
        )
        row(
            "bunker leaves cannon",
            battle(inv, def).dice(D, Pds, CANNON),
            battle(inv, def.using("bunker")).dice(D, Pds, CANNON),
        )
    }

    @Test
    fun `shields and cannon switched off`() {
        val inv = army("sol", Infantry to 4, Dreadnought to 2)
        val def = army("hacan", Infantry to 4, Pds to 2)
        fun bombs(a: Party, d: Party) = battle(a, d).toRoll(A, BOMB).size
        fun guns(a: Party, d: Party) = battle(a, d).toRoll(D, CANNON).size
        row("shield", 0, bombs(inv, def))
        row("war sun", true, bombs(army("sol", Infantry to 4, Dreadnought to 2, WarSun to 1), def) == 5)
        row("letnev flagship", true, bombs(army("letnev", Infantry to 4, Dreadnought to 2, Flagship to 1), def) > 2)
        row("l1z1xcommander", 2, bombs(army("l1z1x", Infantry to 4, Dreadnought to 2).using("l1z1xcommander"), def))
        row("disable shield", 2, bombs(inv.using("disable"), def))
        row("disable cannon", 0, guns(inv.using("disable"), def))
        row("l4 cannon", 0, guns(army("letnev", Infantry to 4).using("l4"), def))
        row("l4 shield stays", 0, bombs(army("letnev", Infantry to 4, Dreadnought to 2).using("l4"), def))
        val titans = army("titans", Infantry to 2, Pds to 2)
        val disabled = battle(inv.using("disable"), titans).toCombat()
        row(
            "disable: Hel-Titans still fight and sustain",
            2 to 2,
            disabled.dice(D, Pds).size to disabled.sustainable(D).size,
        )
    }

    private fun Fight.damaged(side: Side, type: UnitType) =
        squads(side).filter { it.card.type == type }.flatMap { it.ships }.count { it.state == ShipState.Damaged }

    /** Answers every hit that is due, [side] with infantry only, until the next roll. */
    private fun Fight.infantryTakes(side: Side): Fight = generateSequence(this) { f ->
        val due = f.step as? FightStep.TakeHits
        when {
            f.step is FightStep.Choose -> f.next()

            due == null -> null

            due.side == side -> f.take(
                Losses(
                    destroyed = f.ids(side, Infantry).filter { id ->
                        f.standing(side).any {
                            it.id ==
                                id
                        }
                    }.take(due.hits).toSet(),
                ),
            )

            else -> f.next()
        }
    }.last()

    @Test
    fun `sustain replies`() {
        // The N'orr mech: one hit back after sustaining in ground combat, on either side.
        for (side in Side.entries) {
            val (a, d) = sided(side, army("sardakk", Mech to 8, Infantry to 1), army("hacan", Infantry to 8))
            val combat = battle(a, d).toCombat()
            val f = combat.play(Play.AddHits(side, 1)).let { it }
            val mech = f.ids(side, Mech).first()
            row(
                "sardakk_mech $side, hit added at start of combat",
                1,
                f.take(Losses(sustained = setOf(mech))).dueOn(side.enemy),
            )
            val later = combat.toCombat(2)
            row("sardakk_mech $side reaches round 2", null to 2, later.ending to later.round)
            if (later.ending == null) {
                val m = later.sustainable(side).firstOrNull()?.id
                if (m != null) {
                    val g = later.play(Play.AddHits(side, 1))
                    row(
                        "sardakk_mech $side, hit added at start of round 2",
                        1,
                        g.take(Losses(sustained = setOf(m))).dueOn(side.enemy),
                    )
                }
            }
            // Sustaining a combat hit. The attacker answers first.
            var rolled = (1L..500).firstNotNullOf { s ->
                battle(a, d, s).toCombat().roll().roll().takeIf { it.dueOn(side) >= 1 }
            }
            while ((rolled.step as FightStep.TakeHits).side != side) rolled = rolled.next()
            val mechs = rolled.ids(side, Mech)
            val before = rolled.dueOn(side.enemy)
            val answer = Losses(
                sustained = setOf(mechs.first()),
                destroyed = (
                    rolled.ids(side, Infantry) +
                        mechs.drop(1)
                    ).take(rolled.dueOn(side) - 1).toSet(),
            )
            row("sardakk_mech $side answer accepted", true, rolled.accepts(answer))
            row("sardakk_mech $side, combat hit", before + 1, rolled.take(answer).dueOn(side.enemy))
        }
        // Not for hits of bombardment or space cannon.
        val bombed = hitting(army("sol", Infantry to 2, Dreadnought to 2), army("sardakk", Mech to 3), A, BOMB)
        row(
            "sardakk_mech bombarded",
            0,
            bombed.take(Losses(sustained = bombed.ids(D, Mech).take(bombed.dueOn(D)).toSet())).dueOn(A),
        )
        val shot = hitting(army("sardakk", Mech to 3), army("hacan", Infantry to 2, Pds to 2), D, CANNON)
        row(
            "sardakk_mech shot landing",
            0,
            shot.take(Losses(sustained = shot.ids(A, Mech).take(shot.dueOn(A)).toSet())).dueOn(D),
        )
        // The Mentak mech: no sustain for the others on its planet, once it is there.
        for (side in Side.entries) {
            val (a, d) = sided(side, army("mentak", Mech to 2, Infantry to 2), army("hacan", Mech to 2, Infantry to 2))
            val f = battle(a, d).toCombat()
            row("mentak_mech $side enemy", 0, f.sustainable(side.enemy).size)
            row("mentak_mech $side own", 2, f.sustainable(side).size)
        }
        val before = hitting(army("mentak", Mech to 1, Dreadnought to 2), army("hacan", Mech to 3), A, BOMB)
        row("mentak_mech not landed yet", true, before.sustainable(D).isNotEmpty())
        val landing = hitting(army("hacan", Mech to 2), army("mentak", Mech to 1, Pds to 2), D, CANNON)
        row("mentak_mech against landing forces", 0, landing.sustainable(A).size)
        // Non-Euclidean Shielding: two hits a sustain, whatever made them.
        val nes = army("letnev", Mech to 3).using("nes")
        row("nes bombardment", 9, hitting(army("sol", Infantry to 2, Dreadnought to 2), nes, A, BOMB).room(D))
        row("nes cannon", 9, hitting(nes, army("hacan", Infantry to 2, Pds to 2), D, CANNON).room(A))
        for (side in Side.entries) {
            val (a, d) = sided(side, nes, army("hacan", Infantry to 9))
            row("nes combat $side", 9, battle(a, d).toCombat().room(side))
            // Duranium Armor: one damaged unit that did not sustain in this round, after each round.
            val (x, y) = sided(
                side,
                army("hacan", Mech to 3, Infantry to 9).using("da"),
                army("sol", Infantry to 9).hopeless(),
            )
            var f = battle(x, y).toCombat()
            val mechs = f.ids(side, Mech)
            f = f.play(Play.Damage(side, mechs.take(2).toSet()))
            f = f.roll().roll().infantryTakes(side)
            row("da $side repairs one a round", 1, f.damaged(side, Mech))
            val g = battle(x.copy(bonus = 0), y.copy(bonus = 0)).toCombat().play(Play.AddHits(side, 1))
            val sustained = g.take(Losses(sustained = setOf(g.ids(side, Mech).first()))).roll()
            val both = if (sustained.step == FightStep.Roll(D)) sustained.roll() else sustained
            row("da $side not the one that sustained", 1, both.infantryTakes(side).damaged(side, Mech))
        }
        // Damaged by the bombardment, before the first round: that round's repair works on it.
        val hurt =
            hitting(
                army("sol", Infantry to 6, Dreadnought to 2).hopeless(),
                army("hacan", Mech to 3).using("da"),
                A,
                BOMB,
            )
        var h = hurt.take(
            Losses(
                sustained = hurt.ids(D, Mech).take(1).toSet(),
                destroyed = hurt.ids(D, Mech).drop(1).take(hurt.dueOn(D) - 1).toSet(),
            ),
        )
        h = h.toCombat()
        row("da after bombardment", null to 0, h.ending to h.roll().roll().infantryTakes(A).damaged(D, Mech))
    }

    @Test
    fun `Valkyrie Particle Weave`() {
        for (side in Side.entries) {
            val (a, d) = sided(
                side,
                army("sardakk", Infantry to 30).using("vpw").hopeless(),
                army("sol", Infantry to 8).sure(),
            )
            var f = battle(a, d).toCombat().roll().roll()
            row("vpw $side round 1", 1, f.dueOn(side.enemy))
            f = f.toCombat(2).roll().roll()
            row("vpw $side round 2", 1, f.dueOn(side.enemy))
            val (x, y) = sided(
                side,
                army("sardakk", Infantry to 9).using("vpw").sure(),
                army("sol", Infantry to 20).hopeless(),
            )
            val g = battle(x, y).toCombat().roll().roll()
            row("vpw $side unanswered", 9, g.dueOn(side.enemy))
        }
        // A bombardment is no combat roll.
        val f =
            hitting(army("sol", Infantry to 2, Dreadnought to 2), army("sardakk", Infantry to 9).using("vpw"), A, BOMB)
        row("vpw not on bombardment", 0, f.dueOn(A))
    }

    /** The plays by hand, on the ground. */
    @Test
    fun `late plays`() {
        val inv = army("sol", Infantry to 6, Mech to 1, Dreadnought to 2)
        val def = army("hacan", Infantry to 6, Mech to 1, Pds to 2)
        val start = battle(inv, army("hacan", Infantry to 6, Mech to 1))
        val c = start.toCombat()
        for (side in Side.entries) {
            val one = c.play(Play.Bonus(side, 2))
            row("Bonus $side this round", c.dice(side, Infantry).map { it - 2 }, one.dice(side, Infantry))
            row(
                "Bonus $side not next round",
                c.toCombat(2).dice(side, Infantry).take(1),
                one.toCombat(2).dice(side, Infantry).take(1),
            )
            val all = c.play(Play.Bonus(side, 2, wholeBattle = true))
            row(
                "Bonus $side whole battle",
                c.dice(side, Infantry).take(1).map {
                    it - 2
                },
                all.toCombat(2).dice(side, Infantry).take(1),
            )
        }
        row(
            "Bonus on combat leaves bombardment",
            start.dice(A, Dreadnought, BOMB),
            start.play(Play.Bonus(A, 2)).dice(A, Dreadnought, BOMB),
        )
        row(
            "Bonus on bombardment",
            start.dice(A, Dreadnought, BOMB).map {
                it - 2
            },
            start.play(Play.Bonus(A, 2, setOf(BOMB))).dice(A, Dreadnought, BOMB),
        )
        val rolled = c.roll()
        row("Reroll", true, rolled.play(Play.Reroll(A, setOf(0))).salvo(A)!!.dice[0].rerolled != null)
        row("ChangeDie", 1, rolled.play(Play.ChangeDie(A, 0, 1)).salvo(A)!!.dice[0].plus)
        row(
            "ExtraDie",
            rolled.salvo(A)!!.dice.size + 1,
            rolled.play(Play.ExtraDie(A, c.ids(A, Infantry).first())).salvo(A)!!.dice.size,
        )
        val guns = battle(inv, def)
        val gun = guns.extraDieFor(D, CANNON).first().id
        row(
            "ExtraDie cannon",
            guns.toRoll(D, CANNON).size + 1,
            guns.play(Play.ExtraDie(D, gun, CANNON)).toRoll(D, CANNON).size,
        )
        val ship = start.extraDieFor(A, BOMB).first().id
        row(
            "ExtraDie bombardment",
            start.toRoll(A, BOMB).size + 1,
            start.play(Play.ExtraDie(A, ship, BOMB)).toRoll(A, BOMB).size,
        )
        val both = (1L..200).firstNotNullOf { s ->
            battle(inv, def, s).toCombat().roll().roll().takeIf {
                it.dueOn(D) >=
                    2
            }
        }
        row("CancelHits", both.dueOn(D) - 1, both.play(Play.CancelHits(D, 1)).dueOn(D))
        row("AddHits", both.dueOn(D) + 2, both.play(Play.AddHits(D, 2)).dueOn(D))
        val mech = c.ids(D, Mech).single()
        row("Destroy", 6, c.play(Play.Destroy(D, setOf(mech))).squads(D).sumOf { it.standing })
        row("Remove", 6, c.play(Play.Remove(D, setOf(mech))).squads(D).sumOf { it.standing })
        val damaged = c.play(Play.Damage(D, setOf(mech)))
        row("Damage", 1, damaged.damaged(D, Mech))
        row("Repair", 0, damaged.play(Play.Repair(D, setOf(mech))).damaged(D, Mech))
        row("Add", 8, c.play(Play.Add(D, c.arrival(D, Infantry), 2)).ids(D, Infantry).size)
        row("HoldFire bombardment", FightStep.Roll(A), start.play(Play.HoldFire(A)).step)
        row("Draw", Ending.Draw, c.play(Play.Draw(A)).ending)
        row("no Direct Hit on the ground", emptyList<DirectHitTarget>(), damaged.directHitOn(D))
        row(
            "no retreat on the ground",
            false,
            c.fits(Play.Retreat(A, leaves = true)) || c.fits(Play.Retreat(D, leaves = false)),
        )
    }

    @Test
    fun `agents and breakthroughs that change ships`() {
        fun space(a: Party, d: Party) = checkNotNull(Matchup(Battlefield.Space, a, d).fight(catalog, 1))
        // Letnev's agent: one ship of anyone one combat die more, one round, not in a barrage.
        for (side in Side.entries) {
            for (faction in listOf("letnev", "sol")) {
                val (a, d) = sided(
                    side,
                    army(faction, UnitType.Destroyer to 3).using("letnevagent"),
                    army(
                        "hacan",
                        UnitType.Cruiser to 6,
                    ),
                )
                var f = space(a, d)
                row(
                    "letnevagent $faction $side barrage",
                    f.toRoll(side, RollType.AntiFighterBarrage).size,
                    run {
                        val (x, y) = sided(
                            side,
                            army(faction, UnitType.Destroyer to 3),
                            army("hacan", UnitType.Cruiser to 6),
                        )
                        space(x, y).toRoll(side, RollType.AntiFighterBarrage).size
                    },
                )
                while (f.step != FightStep.Roll(A)) f = f.next()
                row("letnevagent $faction $side round 1", 4, f.toRoll(side).size)
            }
        }
        // Corsair: Cruiser II with the breakthrough carries 2 and hits as printed.
        for (side in Side.entries) {
            val (a, d) = sided(
                side,
                army("mentak", UnitType.Cruiser to 2).upgraded(UnitType.Cruiser).using("mentakbt"),
                army(
                    "hacan",
                    UnitType.Cruiser to 6,
                ),
            )
            val card = space(a, d).squads(side).single().card
            row(
                "mentakbt $side",
                Triple("mentak_cruiser3", 6, 2),
                Triple(card.id.value, card.combat!!.hitsOn, card.capacity),
            )
            val (x, y) = sided(
                side,
                army("mentak", UnitType.Cruiser to 2).using("mentakbt"),
                army(
                    "hacan",
                    UnitType.Cruiser to 6,
                ),
            )
            row("mentakbt $side without Cruiser II", "cruiser", space(x, y).squads(side).single().card.id.value)
        }
    }

    @AfterTest
    fun report() {
        assertEquals(emptyList(), wrong, wrong.joinToString("\n"))
    }
}
