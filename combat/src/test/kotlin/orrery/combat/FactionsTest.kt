package orrery.combat

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import orrery.catalog.FactionId
import orrery.catalog.ModifierKind
import orrery.catalog.ModifierOwner
import orrery.catalog.UnitType
import orrery.catalog.UnitType.Cruiser
import orrery.catalog.UnitType.Destroyer
import orrery.catalog.UnitType.Dreadnought
import orrery.catalog.UnitType.Fighter
import orrery.catalog.UnitType.Flagship
import orrery.catalog.UnitType.Infantry
import orrery.catalog.UnitType.Mech
import orrery.catalog.UnitType.Pds

class FactionsTest {
    private fun card(
        faction: String,
        type: UnitType,
        upgraded: Boolean = false,
        field: Battlefield = Battlefield.Space,
    ) = catalog.card(
        party().of(faction).copy(upgraded = if (upgraded) setOf(type) else emptySet()),
        type,
        field,
    )?.id?.value

    @Test
    fun `a faction fields its own version, upgraded or not`() {
        assertEquals("argent_destroyer", card("argent", Destroyer))
        assertEquals("argent_destroyer2", card("argent", Destroyer, upgraded = true))
        assertEquals("cruiser2", card("mentak", Cruiser, upgraded = true))
        assertEquals("naalu_mech_te", card("naalu", Mech, field = Battlefield.Ground))
        assertEquals("naaz_mech_space", card("naaz", Mech))
        assertEquals("naaz_mech", card("naaz", Mech, field = Battlefield.Ground))
    }

    @Test
    fun `the breakthrough turns Cruiser II into the Corsair, for Mentak only`() {
        fun cruiser(faction: String, vararg upgraded: UnitType) = catalog.card(
            party().of(faction).upgraded(*upgraded).using("mentakbt"),
            Cruiser,
            Battlefield.Space,
        )?.id?.value
        assertEquals("mentak_cruiser3", cruiser("mentak", Cruiser))
        assertEquals("cruiser", cruiser("mentak"))
        assertEquals("cruiser2", cruiser("sol", Cruiser))
        assertTrue(
            catalog.choices(Battlefield.Space, Side.Attacker, FactionId("mentak")).any {
                it.id.value ==
                    "mentakbt"
            },
        )
    }

    @Test
    fun `the Corsair fights like Cruiser II`() {
        val cruisers = party(Cruiser to 2).of("mentak").upgraded(Cruiser)
        val enemy = party(Dreadnought to 1, Fighter to 2)
        val plain = space(cruisers, enemy)
        val corsairs = space(cruisers.using("mentakbt"), enemy)
        corsairs.assertOdds(plain.win, plain.draw, plain.lose)
        assertEquals("mentak_cruiser3", corsairs.attackersLeft.keys.single().id.value)
    }

    @Test
    fun `Keleres is one faction, whichever hero it plays`() {
        val names = catalog.combatFactions().values
        assertEquals(names.distinct(), names.toList())
        assertEquals("Council Keleres", catalog.combatFactions()[FactionId("keleres")])
    }

    @Test
    fun `there is no flagship without a faction`() {
        assertEquals(null, catalog.card(Party(), Flagship, Battlefield.Space))
    }

    @Test
    fun `every faction fights with everything switched on`() {
        for (faction in catalog.combatFactions().keys.filterNotNull()) {
            for (field in Battlefield.entries) {
                val all = Side.entries.map { side ->
                    Party(
                        faction = faction,
                        counts = UnitType.entries.associateWith { 1 },
                        upgraded = UnitType.entries.toSet(),
                        modifiers = catalog.choices(field, side, faction).map { it.id }.toSet(),
                    )
                }
                val odds = checkNotNull(Matchup(field, all[0], all[1]).odds(catalog))
                assertEquals(1.0, odds.win + odds.draw + odds.lose + odds.undecided, 1e-9, "$faction $field")
            }
        }
    }

    @Test
    fun `Fragile and Unrelenting always count`() {
        val odds = space(party(Fighter to 1).of("jolnar"), party(Fighter to 1).of("sardakk"))
        odds.assertOdds(0.1 * 0.7 / 0.37, 0.1 * 0.3 / 0.37, 0.3 * 0.9 / 0.37)
    }

    @Test
    fun `the Mentak flagship keeps the enemy from sustaining`() {
        // Both flagships roll two dice that hit on 7.
        fun left(faction: String) =
            space(party(Flagship to 1).of(faction), party(Dreadnought to 1), rounds = 1).defendersLeft.values.single()
        assertEquals(1 - 0.4 * 0.4, left("arborec"), 1e-9)
        assertEquals(0.6 * 0.6, left("mentak"), 1e-9)
    }

    @Test
    fun `losing the Yin flagship takes every ship`() {
        val odds = space(party(Flagship to 1, Dreadnought to 3).of("yin"), party(Dreadnought to 5))
        assertTrue(odds.draw > 0.1)
        assertEquals(0.0, odds.lose, 1e-9)
    }

    @Test
    fun `Morale Boost lasts one round`() {
        val once = space(party(Fighter to 1).using("mb"), party(Fighter to 1))
        assertEquals(0.3 * 0.8 + 0.7 * 0.8 * 0.16 / 0.36, once.win, 1e-9)
    }

    @Test
    fun `Disable silences the PDS and its shield`() {
        val odds = ground(party(Infantry to 1, Dreadnought to 1).using("disable"), party(Infantry to 1, Pds to 1))
        assertEquals(0.6 + 0.4 * 0.21 / 0.51, odds.win, 1e-9)
    }

    @Test
    fun `Assault Cannon needs three ships`() {
        val cannon = { cruisers: Int -> space(party(Cruiser to cruisers).using("asc"), party(Dreadnought to 1)).win }
        assertTrue(cannon(2) < 1)
        assertEquals(1.0, cannon(3), 1e-9)
    }

    @Test
    fun `an agent that works for anybody is offered or named whoever fights`() {
        fun offered(field: Battlefield) = catalog.choices(field, Side.Attacker, FactionId("hacan")).map { it.id.value }
        assertTrue("letnevagent" in offered(Battlefield.Space))
        assertTrue("solagent" in offered(Battlefield.Ground))
        assertTrue("l4" !in offered(Battlefield.Ground), "a technology is its owner's")
        val left = catalog.notModelled(Matchup(attacker = party().of("hacan"), defender = party().of("sol")))
        assertTrue(left.any { it.id.value == "titansagent" })
    }

    @Test
    fun `nobody is offered their own promissory note`() {
        val factions = catalog.combatFactions().keys.filterNotNull()
        factions.forEach { faction ->
            Battlefield.entries.forEach { field ->
                Side.entries.forEach { side ->
                    val own = catalog.choices(field, side, faction).filter {
                        it.kind == ModifierKind.PromissoryNote &&
                            (it.owner as? ModifierOwner.OfFaction)?.faction == faction
                    }
                    assertEquals(emptyList(), own.map { it.id.value }, "${faction.value}")
                }
            }
        }
        assertTrue(
            catalog.choices(Battlefield.Ground, Side.Attacker, FactionId("sol")).any {
                it.id.value == "tekklar"
            },
        )
    }

    @Test
    fun `borrowed commanders and copied technologies are not offered, by decision`() {
        assertFalse(
            catalog.choices(Battlefield.Space, Side.Attacker, FactionId("mahact")).any {
                it.id.value == "winnucommander"
            },
        )
        assertFalse(catalog.choices(Battlefield.Ground, Side.Attacker, FactionId("nekro")).any { it.id.value == "vpw" })
    }

    @Test
    fun `what is left out depends on who fights`() {
        fun left(faction: String) = catalog.notModelled(Matchup(attacker = party().of(faction))).map { it.id.value }
        assertTrue("dh" in left("sol"))
        assertTrue("devotion" in left("yin"))
        assertTrue("devotion" !in left("sol"))
        assertTrue("mb" !in left("sol"))
    }

    @Test
    fun `what works at the start of ground combat and is not played is listed`() {
        fun left(a: String?, d: String?) = catalog.notModelled(
            Matchup(Battlefield.Ground, Party(faction = a?.let(::FactionId)), Party(faction = d?.let(::FactionId))),
        ).map { it.id.value }.toSet()
        val factions = listOf(null) + catalog.combatFactions().keys.filterNotNull().map { it.value }
        factions.forEach { a ->
            factions.forEach { d ->
                val ids = left(a, d)
                assertTrue("md" in ids, "md $a $d")
                if (a != "yin" || d != "yin") assertTrue("greyfire" in ids, "greyfire $a $d")
                if (a == "yin" || d == "yin") assertTrue("indoctrination" in ids, "indoctrination $a $d")
                if (a == "sol" || d == "sol") assertTrue("solcommander" in ids, "solcommander $a $d")
                if (a == "bastion" || d == "bastion") assertTrue("proxima" in ids && "galvanize" in ids, "$a $d")
                if (a == "letnev" || d == "letnev") assertTrue("letnev_mech" in ids, "$a $d")
                if (a == "l1z1x" || d == "l1z1x") assertTrue("l1z1x_mech" in ids, "$a $d")
            }
        }
    }
}
