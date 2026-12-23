package orrery.game.setup

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import orrery.catalog.FactionId
import orrery.catalog.Ruleset
import orrery.game.PlayerColor
import orrery.game.Seat
import orrery.game.SeatId
import orrery.game.event.GameCreated
import orrery.game.log.Act
import orrery.game.log.fold
import orrery.game.round.speaker
import orrery.game.score.adjustPoints
import orrery.game.score.points
import orrery.testkit.ANNA
import orrery.testkit.BASE_GAME
import orrery.testkit.BEN
import orrery.testkit.CATALOG
import orrery.testkit.CLEO
import orrery.testkit.game

class SetupTest {
    @Test
    fun `default seats all differ`() = SEAT_COUNTS.forEach { count ->
        val seats = defaultSeats(count)
        assertEquals(count, seats.map { it.color }.toSet().size)
        assertEquals(count, seats.map { it.name }.toSet().size)
    }

    @Test
    fun `a taken colour is swapped`() {
        val seats = defaultSeats(3)
        val swapped = seats.recolored(ANNA, seats[2].color)
        assertEquals(listOf(seats[2].color, seats[1].color, seats[0].color), swapped.map { it.color })
        assertEquals(PlayerColor.Pink, seats.recolored(BEN, PlayerColor.Pink)[1].color)
    }

    @Test
    fun `a chosen faction is kept with the game and can be named`() {
        val sol = FactionId("sol")
        val seats = defaultSeats(3).withFaction(BEN, sol, Ruleset(BASE_GAME, CATALOG))
        val state = fold(CATALOG, listOf(Act(0, createGame(seats, BASE_GAME))))
        assertEquals(CATALOG.factions.first { it.id == sol }.name, state.factionName(BEN))
        assertNull(state.factionName(ANNA))
    }

    @Test
    fun `a faction chosen again leaves the seat that had it`() {
        val ruleset = Ruleset(BASE_GAME, CATALOG)
        val sol = FactionId("sol")
        val seats = defaultSeats(3).withFaction(ANNA, sol, ruleset).withFaction(BEN, sol, ruleset)
        assertEquals(listOf(null, sol, null), seats.map { it.faction })
        assertEquals(listOf(null, null, null), seats.withFaction(BEN, null, ruleset).map { it.faction })
    }

    @Test
    fun `seats are numbered by their place and a stranger is not speaker`() {
        val seats = listOf(Seat(SeatId(7), "Zoe", PlayerColor.Red), Seat(SeatId(7), "Yan", PlayerColor.Blue))
        val state = fold(CATALOG, listOf(Act(0, listOf(GameCreated(seats, BASE_GAME, SeatId(5))))))
        assertEquals("Yan", state.nameOf(BEN))
        assertEquals(ANNA, state.speaker())
    }

    @Test
    fun `a game is created once`() {
        val play = game(seats = 3, speaker = CLEO) { act { createGame(defaultSeats(8), BASE_GAME) } }
        assertEquals(3, play.state.setup.seats.size)
        assertEquals(CLEO, play.state.speaker())
    }

    @Test
    fun `a target below one from a damaged file is read as one`() = listOf(0, -4).forEach { target ->
        val created = Act(0, listOf(GameCreated(defaultSeats(3), BASE_GAME.copy(vpTarget = target), ANNA)))
        val state = fold(CATALOG, listOf(created))
        assertEquals(0, state.points(BEN))
        assertEquals(1, fold(CATALOG, listOf(created, Act(1, state.adjustPoints(BEN, 3)))).points(BEN))
    }
}
