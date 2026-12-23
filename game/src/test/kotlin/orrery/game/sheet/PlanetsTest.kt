package orrery.game.sheet

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import orrery.catalog.FactionId
import orrery.catalog.PlanetId
import orrery.game.SeatId
import orrery.game.event.PlanetExhaustedSet
import orrery.game.setup.createGame
import orrery.game.setup.defaultSeats
import orrery.testkit.ANNA
import orrery.testkit.BASE_GAME
import orrery.testkit.BEN
import orrery.testkit.Script

private val JORD = PlanetId("jord")
private val BEREG = PlanetId("bereg")

class PlanetsTest {
    /** Anna plays Sol, Ben plays Hacan, the third seat has no faction. */
    private fun play(): Script {
        val factions = listOf("sol", "hacan")
        val seats = defaultSeats(3).mapIndexed { index, seat ->
            seat.copy(faction = factions.getOrNull(index)?.let(::FactionId))
        }
        return Script(createGame(seats, BASE_GAME))
    }

    private fun Script.names(seat: SeatId) = state.planetsOf(seat).map { it.planet.name }

    @Test
    fun `a seat starts with its home planets, ready`() {
        val play = play()
        assertEquals(listOf("Arretze", "Hercant", "Kamdorn"), play.names(BEN))
        assertTrue(play.state.planetsOf(BEN).none { it.exhausted })
        assertEquals(PlanetValues(3, 2), play.state.planetValues(BEN))
    }

    @Test
    fun `an exhausted planet counts only in all`() {
        val play = play()
        play.act { setPlanetExhausted(ANNA, JORD, true) }
        assertTrue(play.state.planetsOf(ANNA).single().exhausted)
        assertEquals(PlanetValues(4, 2), play.state.planetValues(ANNA))
        assertEquals(PlanetValues(0, 0), play.state.planetValues(ANNA, readyOnly = true))

        play.act { setPlanetExhausted(ANNA, JORD, false) }
        assertEquals(PlanetValues(4, 2), play.state.planetValues(ANNA, readyOnly = true))
    }

    @Test
    fun `a taken planet follows those of home and leaves its old holder`() {
        val play = play()
        play.act { gainPlanet(ANNA, BEREG) }
        assertEquals(listOf("Jord", "Bereg"), play.names(ANNA))
        play.act { gainPlanet(BEN, BEREG) }
        assertEquals(listOf("Jord"), play.names(ANNA))
        assertEquals(BEN, play.state.holderOf(BEREG))
    }

    @Test
    fun `a home planet taken and lost again does not go back by itself`() {
        val play = play()
        play.act { gainPlanet(BEN, JORD) }
        assertEquals(emptyList(), play.names(ANNA))
        play.act { losePlanet(BEN, JORD) }
        assertNull(play.state.holderOf(JORD))
        assertEquals(emptyList(), play.names(ANNA))

        play.act { gainPlanet(ANNA, JORD) }
        assertEquals(listOf("Jord"), play.names(ANNA))
    }

    @Test
    fun `a planet gained arrives exhausted, also one that was ready elsewhere`() {
        val play = play()
        play.act { gainPlanet(ANNA, BEREG) }
        assertEquals(listOf(false, true), play.state.planetsOf(ANNA).map { it.exhausted })
        play.act { setPlanetExhausted(ANNA, BEREG, false) }
        play.act { gainPlanet(BEN, BEREG) }
        assertTrue(play.state.planetsOf(BEN).last().exhausted)
    }

    @Test
    fun `what changes nothing is no act`() {
        val state = play().state
        assertEquals(emptyList(), state.gainPlanet(ANNA, JORD))
        assertEquals(emptyList(), state.losePlanet(BEN, JORD))
        assertEquals(emptyList(), state.setPlanetExhausted(ANNA, JORD, false))
        assertEquals(emptyList(), state.setPlanetExhausted(BEN, JORD, true))
        assertEquals(listOf(PlanetExhaustedSet(ANNA, JORD, true)), state.setPlanetExhausted(ANNA, JORD, true))
    }

    @Test
    fun `planets are found by any part of the name, the beginning first`() {
        val state = play().state
        assertEquals("Jord", state.searchPlanets(" jOr").first().name)
        assertEquals(listOf("Moll Primus"), state.searchPlanets("mollpri").map { it.name })
        assertEquals(1, state.searchPlanets("mecatol").size)
        assertEquals(emptyList(), state.searchPlanets("  "))
        val found = state.searchPlanets("re").map { it.name.lowercase().startsWith("re") }
        assertEquals(found.sortedDescending(), found)
    }
}
