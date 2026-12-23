package orrery.combat

import kotlin.test.Test
import kotlin.test.assertEquals

class HitChanceTest {
    @Test
    fun `a combat value of 9 hits on two faces of ten`() {
        assertEquals(0.2, hitChance(9))
    }

    @Test
    fun `modifiers cannot push the chance outside 0 to 1`() {
        assertEquals(1.0, hitChance(-1))
        assertEquals(0.0, hitChance(12))
    }
}
