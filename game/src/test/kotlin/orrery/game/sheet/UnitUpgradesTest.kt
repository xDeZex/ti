package orrery.game.sheet

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import orrery.catalog.UnitType
import orrery.testkit.ANNA
import orrery.testkit.game
import orrery.testkit.tech

class UnitUpgradesTest {
    @Test
    fun `only technologies that upgrade a unit count`() {
        val play = game(seats = 3) {}
        assertEquals(emptySet(), play.state.upgradedUnits(ANNA))
        assertFalse(play.state.tracksTech(ANNA))

        play.tech(ANNA, "dn2")
        play.tech(ANNA, "ws")
        play.tech(ANNA, "st")

        assertEquals(setOf(UnitType.Dreadnought), play.state.upgradedUnits(ANNA))
        assertTrue(play.state.tracksTech(ANNA))
    }
}
