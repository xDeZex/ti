package orrery.game.setup

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import orrery.catalog.FactionId
import orrery.catalog.Ruleset
import orrery.game.Seat
import orrery.testkit.ANNA
import orrery.testkit.BASE_GAME
import orrery.testkit.CATALOG

class DrawTest {
    private val full = Ruleset(BASE_GAME.copy(pok = true, thundersEdge = true), CATALOG)
    private val seeds = 1..200

    private fun assertAllowed(seats: List<Seat>) =
        assertEquals(emptyList(), tableAdvice(seats, full), seats.map { it.faction?.value }.toString())

    @Test
    fun `random factions make an allowed table and keep those chosen`() = seeds.forEach { seed ->
        val chosen = defaultSeats(8).map { if (it.id == ANNA) it.copy(faction = FactionId("mentak")) else it }
        val drawn = chosen.randomFactions(full, Random(seed))
        assertEquals(FactionId("mentak"), drawn[0].faction)
        assertTrue(drawn.all { it.faction != null })
        assertAllowed(drawn)
    }

    @Test
    fun `one seat is drawn again as something else`() = seeds.forEach { seed ->
        val random = Random(seed)
        val first = defaultSeats(6).randomFactions(full, random)
        val again = first.randomFaction(ANNA, full, random)
        assertNotEquals(first[0].faction, again[0].faction)
        assertEquals(first.drop(1), again.drop(1))
        assertAllowed(again)
    }

    @Test
    fun `any pick from the offers makes an allowed table`() = seeds.forEach { seed ->
        val random = Random(seed)
        val seats = defaultSeats(8)
        val offers = seats.factionOffers(3, full, random)
        assertTrue(offers.values.all { it.size == 3 })
        assertAllowed(seats.map { it.copy(faction = offers.getValue(it.id).random(random)) })
    }

    @Test
    fun `offers that run short are shared out`() {
        val offers = defaultSeats(6).factionOffers(4, Ruleset(BASE_GAME, CATALOG), Random(1))
        val all = offers.values.flatten()
        assertEquals(17, all.size)
        assertEquals(17, all.toSet().size)
        assertTrue(offers.values.all { it.size in 2..3 })
    }

    @Test
    fun `the three Keleres are one in the draw`() {
        val drawn = (1..3000).count { seed ->
            defaultSeats(3).randomFaction(ANNA, full, Random(seed))[0].faction?.value?.startsWith("keleres") == true
        }
        val groups = full.factions().map { it.variantOf ?: it.id }.toSet().size
        assertTrue(drawn < 2 * 3000 / groups, "$drawn of 3000")
    }

    @Test
    fun `the same seed draws the same`() {
        assertEquals(
            defaultSeats(6).randomFactions(full, Random(7)),
            defaultSeats(6).randomFactions(full, Random(7)),
        )
        assertEquals(randomSpeaker(6, Random(7)), randomSpeaker(6, Random(7)))
        assertTrue(seeds.map { randomSpeaker(3, Random(it)).index }.toSet() == setOf(0, 1, 2))
    }
}
