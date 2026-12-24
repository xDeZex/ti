package orrery.combat

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import orrery.catalog.UnitType

class LandingTest {
    private val ship = party(UnitType.Dreadnought to 1)

    @Test
    fun `nothing follows a battle that is not over, or one on the ground`() {
        assertNull(fight(ship, ship).landing(catalog))
        val troops = party(UnitType.Infantry to 1)
        val planet = Matchup(Battlefield.Ground, troops.sure(), troops.hopeless())
        assertNull(checkNotNull(planet.fight(catalog, 1)).playOut().landing(catalog))
    }

    @Test
    fun `a defender who retreats leaves the planet open to a landing`() {
        val begun = fight(ship.sure(), ship.sure())
        val gone = begun.perform(FightCommand.Announce(begun.moment, Side.Defender, leaves = true)).playOneRound()
        assertEquals(Ending.Retreated(Side.Defender), gone.ending)
        assertEquals(mapOf(UnitType.Dreadnought to 1), gone.landing(catalog)?.attacker?.counts)
    }
}
