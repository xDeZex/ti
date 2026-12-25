package orrery.game.agenda

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import orrery.catalog.FactionId
import orrery.catalog.PlanetId
import orrery.game.agenda.votesFromPlanets
import orrery.game.event.PlanetGained
import orrery.game.setup.createGame
import orrery.game.setup.defaultSeats
import orrery.game.sheet.gainPlanet
import orrery.game.sheet.setPlanetExhausted
import orrery.testkit.ANNA
import orrery.testkit.BASE_GAME
import orrery.testkit.BEN
import orrery.testkit.CLEO
import orrery.testkit.EDGE_GAME
import orrery.testkit.Script
import orrery.testkit.abstain
import orrery.testkit.agendaPhase
import orrery.testkit.game
import orrery.testkit.openAgenda
import orrery.testkit.openCard
import orrery.testkit.resolve
import orrery.testkit.vote

private val BEREG = PlanetId("bereg")
private val WELLON = PlanetId("wellon")

class PlanetVotesTest {
    /** Ben has two ready planets, worth 1 and 2 influence, and votes first. */
    private fun play() = game(seats = 3) {
        act { gainPlanet(BEN, BEREG) }
        act { setPlanetExhausted(BEN, BEREG, false) }
        act { gainPlanet(BEN, WELLON) }
        act { setPlanetExhausted(BEN, WELLON, false) }
        agendaPhase()
    }

    private fun Script.agenda(votes: Int) {
        openAgenda()
        vote(Choice.For, votes)
        abstain()
        abstain()
        resolve(Choice.For)
    }

    @Test
    fun `the ready planets give the votes, and a seat without tracked ones gets no number`() {
        val play = play()
        assertEquals(3, play.state.votesFromPlanets(BEN))
        assertNull(play.state.votesFromPlanets(CLEO))

        play.act { setPlanetExhausted(BEN, WELLON, true) }
        assertEquals(1, play.state.votesFromPlanets(BEN))
    }

    @Test
    fun `Custodia Vigilia gives two votes with Thunder's Edge and three without`() {
        val card = PlanetId("custodiavigilia")
        val votes = listOf(false, true).map { edge ->
            val boxes = BASE_GAME.copy(pok = true, thundersEdge = edge)
            val play = Script(createGame(defaultSeats(3), boxes))
            play.act { gainPlanet(BEN, card) }
            play.act { setPlanetExhausted(BEN, card, false) }
            play.state.votesFromPlanets(BEN)
        }
        assertEquals(listOf<Int?>(3, 2), votes)
    }

    @Test
    fun `home planets alone are not tracking until one of them is touched`() {
        val seats = defaultSeats(3).map { it.copy(faction = FactionId("sol").takeIf { _ -> it.id == ANNA }) }
        val play = Script(createGame(seats, BASE_GAME))
        assertNull(play.state.votesFromPlanets(ANNA))
        play.act { setPlanetExhausted(ANNA, PlanetId("jord"), true) }
        assertEquals(0, play.state.votesFromPlanets(ANNA))
        play.act { setPlanetExhausted(ANNA, PlanetId("jord"), false) }
        assertEquals(2, play.state.votesFromPlanets(ANNA))
    }

    @Test
    fun `votes of an earlier agenda are spent until the next round, and never below nothing`() {
        val play = play()
        play.agenda(votes = 2)
        assertEquals(1, play.state.votesFromPlanets(BEN))
        play.agenda(votes = 5)
        assertEquals(0, play.state.votesFromPlanets(BEN))

        play.nextRound()
        assertEquals(3, play.state.votesFromPlanets(BEN))
    }

    @Test
    fun `a planet marked exhausted for its votes is not taken off twice`() {
        val play = play()
        play.agenda(votes = 2)
        play.act { setPlanetExhausted(BEN, WELLON, true) }
        assertEquals(1, play.state.votesFromPlanets(BEN))
    }

    /** Argent's home has 3 influence, and Bereg 1. */
    @Test
    fun `Argent's number has a vote per player, which spends no influence`() {
        val seats = defaultSeats(3).map { it.copy(faction = FactionId("argent").takeIf { _ -> it.id == BEN }) }
        val play = Script(createGame(seats, BASE_GAME))
        play.act { gainPlanet(BEN, BEREG) }
        play.act { setPlanetExhausted(BEN, BEREG, false) }
        assertEquals(4 + 3, play.state.votesFromPlanets(BEN))

        play.agendaPhase()
        play.agenda(votes = 4)
        play.act { setPlanetExhausted(BEN, BEREG, true) }
        assertEquals(3 + 3, play.state.votesFromPlanets(BEN))
    }

    @Test
    fun `under Representative Government every seat has one vote`() {
        val play = play()
        play.openCard("rep_govt")
        play.resolve(Choice.For)
        assertEquals(1, play.state.votesFromPlanets(BEN))
        assertEquals(1, play.state.votesFromPlanets(CLEO))
    }

    @Test
    fun `Mallice and Custodia give their influence once ready, also a saved locked face`() {
        val play = game(seats = 3, ruleset = EDGE_GAME.copy(pok = true)) {
            act { gainPlanet(ANNA, PlanetId("mallice")) }
            act { gainPlanet(BEN, PlanetId("custodiavigilia")) }
            act { listOf(PlanetGained(CLEO, PlanetId("lockedmallice"))) }
        }
        assertEquals(0, play.state.votesFromPlanets(ANNA))
        play.act { setPlanetExhausted(ANNA, PlanetId("mallice"), false) }
        play.act { setPlanetExhausted(BEN, PlanetId("custodiavigilia"), false) }
        assertEquals(3, play.state.votesFromPlanets(ANNA))
        assertEquals(2, play.state.votesFromPlanets(BEN))
        assertEquals(3, play.state.votesFromPlanets(CLEO))
    }
}
