package orrery.combat

import kotlin.test.Test
import kotlin.test.assertEquals
import orrery.catalog.UnitType
import orrery.catalog.UnitType.Carrier
import orrery.catalog.UnitType.Cruiser
import orrery.catalog.UnitType.Destroyer
import orrery.catalog.UnitType.Dreadnought
import orrery.catalog.UnitType.Fighter
import orrery.catalog.UnitType.Flagship
import orrery.catalog.UnitType.WarSun

class NeutralTest {
    private fun lossOrder(faction: String?): List<UnitType> {
        val ships = party(
            Flagship to 1,
            WarSun to 1,
            Dreadnought to 1,
            Carrier to 1,
            Cruiser to 1,
            Destroyer to 1,
            Fighter to 1,
        ).let { if (faction == null) it else it.of(faction) }
        val force = catalog.force(Matchup(Battlefield.Space, ships, ships), Side.Defender)
        return Corps(Battlefield.Space, force, force).groups.map { it.card.type }
    }

    @Test
    fun `neutral ships are lost in the order of their card`() {
        assertEquals(
            listOf(Fighter, Destroyer, Cruiser, Carrier, Dreadnought, WarSun, Flagship),
            lossOrder("neutral"),
        )
    }

    @Test
    fun `a player's ships are lost weakest dice first, then cheapest`() {
        assertEquals(listOf(Fighter, Destroyer, Carrier, Cruiser, Dreadnought, WarSun), lossOrder(null))
    }
}
