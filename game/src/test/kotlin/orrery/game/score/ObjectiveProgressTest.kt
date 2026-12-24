package orrery.game.score

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import orrery.catalog.FactionId
import orrery.catalog.ObjectiveId
import orrery.catalog.PlanetId
import orrery.catalog.RulesetConfig
import orrery.catalog.TechId
import orrery.game.SeatId
import orrery.game.score.ObjectiveProgress.Confirm
import orrery.game.score.ObjectiveProgress.Counted
import orrery.game.setup.createGame
import orrery.game.setup.defaultSeats
import orrery.game.sheet.gainPlanet
import orrery.game.sheet.gainTech
import orrery.testkit.ANNA
import orrery.testkit.BASE_GAME
import orrery.testkit.BEN
import orrery.testkit.CATALOG
import orrery.testkit.CLEO
import orrery.testkit.EDGE_GAME
import orrery.testkit.Script
import orrery.testkit.breakthrough
import orrery.testkit.eliminate

class ObjectiveProgressTest {
    /** Anna plays Sol, Ben plays Hacan, the third seat has no faction. */
    private fun play(
        vararg factions: String = arrayOf("sol", "hacan"),
        config: RulesetConfig = BASE_GAME.copy(pok = true),
    ): Script {
        val seats = defaultSeats(3).mapIndexed { index, seat ->
            seat.copy(faction = factions.getOrNull(index)?.let(::FactionId))
        }
        return Script(createGame(seats, config))
    }

    private fun Script.progress(seat: SeatId, objective: String) =
        state.objectiveProgress(seat, CATALOG.objectives.first { it.id == ObjectiveId(objective) }.check)

    private fun Script.take(seat: SeatId, vararg planets: String) =
        planets.forEach { planet -> act { gainPlanet(seat, PlanetId(planet)) } }

    private fun Script.learn(seat: SeatId, vararg techs: String) =
        techs.forEach { tech -> act { gainTech(seat, TechId(tech)) } }

    @Test
    fun `starting planets and technologies alone say nothing`() {
        val play = play()
        listOf("corner", "expand_borders", "conquer", "diversify", "develop").forEach {
            assertNull(play.progress(ANNA, it), it)
        }
    }

    @Test
    fun `colours count up to what each needs, starting technologies included`() {
        val play = play()
        play.learn(ANNA, "gd")
        assertEquals(Counted(3, 4), play.progress(ANNA, "diversify"))
        assertEquals(Counted(3, 8), play.progress(ANNA, "master_science"))
        play.learn(ANNA, "sr", "dxa")
        assertEquals(Counted(4, 4), play.progress(ANNA, "diversify"))
        assertNull(play.progress(ANNA, "expand_borders"))
    }

    @Test
    fun `a technology with a synergy counts as one of its two colours, in the split that counts most`() {
        // Hacan starts with one blue and one yellow technology, and its breakthrough links yellow and red.
        val play = play("hacan", config = EDGE_GAME)
        play.learn(ANNA, "td", "gls", "ps")
        assertEquals(Counted(3, 4), play.progress(ANNA, "diversify"))
        play.breakthrough(ANNA)
        assertEquals(Counted(4, 4), play.progress(ANNA, "diversify"))
    }

    @Test
    fun `a technology with a synergy never counts as both of its colours`() {
        val play = play("hacan", config = EDGE_GAME)
        play.learn(ANNA, "gd")
        play.breakthrough(ANNA)
        // Two blue, and one yellow that is yellow or red.
        assertEquals(Counted(3, 8), play.progress(ANNA, "master_science"))
    }

    @Test
    fun `a unit upgrade is counted and gives no colour`() {
        val play = play()
        play.learn(ANNA, "inf2")
        assertEquals(Counted(1, 2), play.progress(ANNA, "develop"))
        assertEquals(Counted(2, 4), play.progress(ANNA, "diversify"))
    }

    @Test
    fun `home planets do not count outside the home system`() {
        val play = play()
        play.take(ANNA, "quann", "lodor")
        assertEquals(Counted(2, 6), play.progress(ANNA, "expand_borders"))
        assertEquals(Counted(2, 4), play.progress(ANNA, "corner"))
        assertEquals(Confirm, play.progress(ANNA, "conquer"))
        play.take(ANNA, "arretze")
        assertEquals(Counted(1, 1), play.progress(ANNA, "conquer"))
    }

    @Test
    fun `a planet of anybody's home system does not count either, also of a seat that is out`() {
        val play = play("sol", "hacan", "titans")
        play.take(ANNA, "quann", "arretze")
        assertEquals(Counted(1, 6), play.progress(ANNA, "expand_borders"))
        assertEquals(Counted(1, 11), play.progress(ANNA, "subdue"))
        play.eliminate(BEN)
        assertEquals(Counted(1, 6), play.progress(ANNA, "expand_borders"))
    }

    @Test
    fun `a home planet of a faction nobody plays counts, once every faction is known`() {
        val play = play("sol", "hacan", "titans")
        play.take(ANNA, "nar")
        assertEquals(Counted(1, 6), play.progress(ANNA, "expand_borders"))
        val unsure = play()
        unsure.take(ANNA, "nar")
        assertEquals(Confirm, unsure.progress(ANNA, "expand_borders"))
    }

    @Test
    fun `a seat without a faction still counts what lies in no home system`() {
        val play = play()
        play.take(CLEO, "quann")
        assertEquals(Counted(1, 6), play.progress(CLEO, "expand_borders"))
        assertEquals(Counted(1, 4), play.progress(CLEO, "corner"))
    }

    @Test
    fun `specialties short of the card may be more, for attachments are not kept`() {
        val play = play("sol", "hacan", "titans")
        play.take(BEN, "wellon", "newalbion")
        assertEquals(Counted(2, 3, atLeast = true), play.progress(BEN, "research_outposts"))
        assertEquals(Counted(2, 4, atLeast = true), play.progress(BEN, "corner"))
        assertEquals(Counted(0, 1), play.progress(BEN, "conquer"))
    }

    @Test
    fun `cards that ask for more than the sheets hold say nothing`() {
        val play = play()
        play.take(ANNA, "quann")
        listOf("monument", "infrastructure", "lost_outposts", "push_boundaries", "distant_lands").forEach {
            assertNull(play.progress(ANNA, it), it)
        }
    }
}
