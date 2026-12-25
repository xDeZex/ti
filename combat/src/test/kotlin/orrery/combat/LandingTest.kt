package orrery.combat

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import orrery.catalog.UnitType

class LandingTest {
    private val ship = party(UnitType.Dreadnought to 1)

    @Test
    fun `nothing follows a battle that is not over, or one on the ground`() {
        assertNull(fight(ship, ship).invasion(catalog))
        val troops = party(UnitType.Infantry to 1)
        val planet = Matchup(Battlefield.Ground, troops.sure(), troops.hopeless())
        assertNull(checkNotNull(planet.fight(catalog, 1)).playOut().invasion(catalog))
    }

    @Test
    fun `a defender who retreats leaves the planet open to a landing`() {
        val begun = fight(ship.sure(), ship.sure())
        val gone = begun.perform(FightCommand.Announce(begun.moment, Side.Defender, leaves = true)).playOneRound()
        assertEquals(Ending.Retreated(Side.Defender), gone.ending)
        assertEquals(mapOf(UnitType.Dreadnought to 1), gone.invasion(catalog)?.sides?.attacker?.counts)
    }

    private fun Party.invading() = checkNotNull(
        fight(this, party(UnitType.Cruiser to 1).hopeless()).playOut().invasion(catalog),
    ).sides.attacker

    @Test
    fun `the ground forces that were carried arrive, and a damaged ship is still damaged`() {
        val fleet = party(UnitType.Dreadnought to 2, UnitType.Carrier to 1, UnitType.Fighter to 2).of("sol").sure()
        val sides = fleet.copy(
            damaged = mapOf(UnitType.Dreadnought to 1),
            cargo = Cargo(infantry = 3, mechs = 1),
        ).invading()
        assertEquals(mapOf(UnitType.Dreadnought to 2, UnitType.Infantry to 3, UnitType.Mech to 1), sides.counts)
        assertEquals(mapOf(UnitType.Dreadnought to 1), sides.damaged)
    }

    @Test
    fun `ground forces that nothing could carry do not arrive`() {
        val sides = party(UnitType.Dreadnought to 1).sure().copy(cargo = Cargo(infantry = 3)).invading()
        assertEquals(mapOf(UnitType.Dreadnought to 1, UnitType.Infantry to 1), sides.counts)
    }

    @Test
    fun `a ship that adds dice on the ground goes along, though it cannot bombard`() {
        val sides = party(UnitType.Flagship to 1, UnitType.Cruiser to 1).of("naaz").sure().invading()
        assertEquals(mapOf(UnitType.Flagship to 1), sides.counts)
    }

    private fun Party.arriving() = checkNotNull(
        fight(this, party(UnitType.Cruiser to 1).hopeless()).playOut().invasion(catalog),
    )

    /** The battle for a planet on which [landed] infantry of [invasion] come down, and nobody else of its troops. */
    private fun planet(invasion: Invasion, landed: Int): Fight {
        val attacker = invasion.sides.attacker.sure().with(UnitType.Infantry, landed)
        val defender = party(UnitType.Infantry to 1).hopeless()
        return checkNotNull(invasion.sides.copy(attacker = attacker, defender = defender).fight(catalog, 1)).playOut()
    }

    @Test
    fun `the next planet has the troops that did not land, and no ship that has bombarded`() {
        val first = party(UnitType.Dreadnought to 2).of("l1z1x").sure().copy(cargo = Cargo(infantry = 2)).arriving()
        val next = checkNotNull(planet(first, landed = 1).invasion(catalog, first))
        assertEquals(mapOf(UnitType.Infantry to 1), next.sides.attacker.counts.filterValues { it > 0 })
        assertEquals(Battlefield.Ground, next.sides.field)
        assertEquals(emptyMap(), next.sides.defender.counts)
        assertNull(planet(next, landed = 1).invasion(catalog, next), "nobody is left to land")
    }

    @Test
    fun `troops that nobody counted are to be entered on the next planet too`() {
        val first = party(UnitType.Flagship to 1).of("naaz").sure().arriving()
        val next = checkNotNull(planet(first, landed = 2).invasion(catalog, first))
        assertEquals(mapOf(UnitType.Flagship to 1), next.sides.attacker.counts.filterValues { it > 0 })
    }
}
