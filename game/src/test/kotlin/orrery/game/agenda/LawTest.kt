package orrery.game.agenda

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import orrery.catalog.AgendaId
import orrery.catalog.AgendaOutcome
import orrery.catalog.AgendaType
import orrery.catalog.VpSourceId
import orrery.game.SeatId
import orrery.game.event.LawEnacted
import orrery.game.event.LawRemoved
import orrery.game.log.Act
import orrery.game.log.summary
import orrery.game.score.VpSource
import orrery.game.score.points
import orrery.testkit.ANNA
import orrery.testkit.BASE_GAME
import orrery.testkit.BEN
import orrery.testkit.CLEO
import orrery.testkit.Script
import orrery.testkit.game
import orrery.testkit.openAgenda
import orrery.testkit.openCard
import orrery.testkit.removeLaw
import orrery.testkit.resolve
import orrery.testkit.vote

class LawTest {
    @Test
    fun `a law that passes stays in play and one that fails does not`() {
        val play = game(seats = 3) {
            openAgenda("Fleet Limits", type = AgendaType.Law)
            resolve(Choice.For)
            openAgenda("Arms Ban", type = AgendaType.Law)
            resolve(Choice.Against)
        }
        assertEquals(listOf(Law(LawId(1), "Fleet Limits", null, Choice.For, 1)), play.state.laws())
    }

    @Test
    fun `a directive never becomes a law and a law without a name gets one`() {
        val play = game(seats = 3) {
            openAgenda("Handout")
            resolve(Choice.For)
        }
        assertEquals(emptyList(), play.state.laws())
        play.openAgenda(type = AgendaType.Law, outcome = AgendaOutcome.ElectPlayer)
        play.resolve(Choice.Player(BEN))
        assertEquals("Unnamed law", play.state.laws().single().name)
        assertEquals(Choice.Player(BEN), play.state.laws().single().elected)
    }

    @Test
    fun `electing a law repeals it`() {
        val play = game(seats = 3) {
            openAgenda("Fleet Limits", type = AgendaType.Law)
            resolve(Choice.For)
            openCard("abolishment")
        }
        assertEquals(listOf("Fleet Limits"), play.state.suggestions("fleet"))
        val events = play.state.resolveAgenda(Choice.Named("fleet limits"))
        assertEquals(
            "Judicial Abolishment: fleet limits elected, Law repealed: Fleet Limits",
            summary(play.state, Act(play.now, events)),
        )
        play.resolve(Choice.Named("fleet limits"))
        assertEquals(emptyList(), play.state.laws())
    }

    @Test
    fun `a removed law keeps its point and its number is not used again`() {
        val play = game(seats = 3) {
            openCard("shard_of_the_throne")
            resolve(Choice.Player(BEN))
        }
        play.removeLaw(LawId(9))
        play.removeLaw(LawId(1))
        assertEquals(emptyList(), play.state.laws())
        assertEquals(1, play.state.points(BEN))
        play.act { listOf(LawEnacted(LawId(1), "Again", Choice.For), LawRemoved(LawId(7))) }
        assertEquals(emptyList(), play.state.laws())
    }

    @Test
    fun `an elected player gains a point, in one step with the law`() {
        val play = game(seats = 3) { openCard("shard_of_the_throne") }
        assertFalse(play.state.needsPointFor())
        play.resolve(Choice.Player(CLEO))
        assertEquals(listOf(0, 0, 1), play.scores())
        val source = VpSource.Named(VpSourceId("shard_of_the_throne_law"))
        assertEquals(source, play.state.score.grants.single().source)
        assertEquals(AgendaId("shard_of_the_throne"), play.state.laws().single().card)
        play.undo()
        assertEquals(listOf(0, 0, 0), play.scores())
        assertEquals(emptyList(), play.state.laws())
    }

    @Test
    fun `Political Censure gives its point too`() {
        val play = game(seats = 3, ruleset = BASE_GAME.copy(pok = true)) {
            openCard("censure")
            resolve(Choice.Player(ANNA))
        }
        assertEquals(listOf(1, 0, 0), play.scores())
    }

    @Test
    fun `an elected planet gives its point to whoever is named`() {
        val play = game(seats = 3) { openCard("holy_planet_of_ixth") }
        assertTrue(play.state.needsPointFor())
        play.resolve(Choice.Named("Bereg"), pointTo = BEN)
        assertEquals(listOf(0, 1, 0), play.scores())
        play.openCard("holy_planet_of_ixth")
        play.resolve(Choice.Named("Bereg"))
        assertEquals(listOf(0, 1, 0), play.scores())
    }

    @Test
    fun `Mutiny rewards or punishes those who voted For, not below zero`() {
        val play = game(seats = 3) {
            openCard("mutiny")
            vote(Choice.For, 1)
            vote(Choice.Against, 1)
            vote(Choice.For, 1)
            resolve(Choice.For)
        }
        assertEquals(listOf(1, 1, 0), play.scores())
        play.points(ANNA, -1)
        play.openCard("mutiny")
        play.vote(Choice.For, 1)
        play.vote(Choice.Against, 1)
        play.vote(Choice.For, 1)
        play.resolve(Choice.Against)
        assertEquals(listOf(0, 0, 0), play.scores())
    }

    @Test
    fun `Seed of an Empire goes to all who lead or all who trail`() {
        val play = game(seats = 3) {
            points(ANNA, 2)
            points(BEN, 2)
            openCard("seed_empire")
            resolve(Choice.For)
        }
        assertEquals(listOf(3, 3, 0), play.scores())
        play.openCard("seed_empire")
        play.resolve(Choice.Against)
        assertEquals(listOf(3, 3, 1), play.scores())
    }

    @Test
    fun `nobody goes above the target`() {
        val play = game(seats = 3) {
            points(BEN, 10)
            openCard("seed_empire")
        }
        assertEquals(1, play.state.resolveAgenda(Choice.For).size)
    }

    private fun Script.scores() = (0 until 3).map { state.points(SeatId(it)) }
}
