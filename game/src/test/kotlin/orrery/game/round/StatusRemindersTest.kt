package orrery.game.round

import kotlin.test.Test
import kotlin.test.assertEquals
import orrery.catalog.AgendaId
import orrery.catalog.FactionId
import orrery.catalog.TechId
import orrery.game.SeatId
import orrery.game.agenda.Choice
import orrery.game.agenda.LawId
import orrery.game.event.LawEnacted
import orrery.game.setup.setFaction
import orrery.game.sheet.loseTech
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.CLEO
import orrery.testkit.EDGE_GAME
import orrery.testkit.Script
import orrery.testkit.breakthrough
import orrery.testkit.eliminate
import orrery.testkit.game
import orrery.testkit.removeLaw
import orrery.testkit.tech

class StatusRemindersTest {
    private fun Script.faction(seat: SeatId, id: String) = act { setFaction(seat, FactionId(id)) }

    private fun Script.law(card: String, name: String, elected: Choice) =
        act { listOf(LawEnacted(LawId(agenda.lastLaw.number + 1), name, elected, AgendaId(card))) }

    private fun Script.told(step: StatusStep) = state.statusReminders(step)

    private val draw = StatusStep.DrawActionCards
    private val gain = StatusStep.GainCommandTokens
    private val end = StatusStep.ReturnStrategyCards

    @Test
    fun `a table with nothing special is told nothing at any step`() {
        val play = game(seats = 3)
        assertEquals(emptyList(), StatusStep.entries.flatMap { play.told(it) })
    }

    @Test
    fun `those with the same recorded technology are named together, without a word about the others`() {
        val play = game(seats = 3) {
            tech(ANNA, "nm")
            tech(CLEO, "nm")
            tech(BEN, "hm")
        }
        assertEquals(listOf("Anna, Cleo: 2 (Neural Motivator)"), play.told(draw))
        assertEquals(listOf("Ben: 3 (Hyper Metabolism)"), play.told(gain))
    }

    @Test
    fun `Versatile adds one, also to what Hyper Metabolism gives`() {
        val play = game(seats = 3) { faction(BEN, "sol") }
        assertEquals(listOf("Ben: +1 (Versatile)"), play.told(gain))
        play.tech(BEN, "hm")
        assertEquals(listOf("Ben: 4 (Hyper Metabolism, Versatile)"), play.told(gain))
    }

    @Test
    fun `Scheming draws one more and discards one, on top of Neural Motivator`() {
        // The Yssaril start with Neural Motivator.
        val play = game(seats = 3) { faction(ANNA, "yssaril") }
        assertEquals(listOf("Anna: 3, then discards 1 (Neural Motivator, Scheming)"), play.told(draw))
        play.act { loseTech(ANNA, TechId("nm")) }
        assertEquals(listOf("Anna: +1, then discards 1 (Scheming)"), play.told(draw))
    }

    @Test
    fun `the Arborec infantry is named as the phase starts`() {
        val play = game(seats = 3) { faction(CLEO, "arborec") }
        assertEquals(
            listOf("As the phase starts, Cleo places 1 infantry (Mitosis)"),
            play.told(StatusStep.ScoreObjectives),
        )
    }

    @Test
    fun `Minister of Policy draws as the phase ends, and only while in play`() {
        val play = game(seats = 3) { law("minister_policy", "Minister of Policy", Choice.Player(BEN)) }
        assertEquals(listOf("As the phase ends, Ben draws 1 (Minister of Policy)"), play.told(end))
        assertEquals(emptyList(), play.told(draw))
        play.removeLaw(LawId(1))
        assertEquals(emptyList(), play.told(end))
    }

    @Test
    fun `Scheming works on the Minister's card too`() {
        val play = game(seats = 3) {
            faction(BEN, "yssaril")
            law("minister_policy", "Minister of Policy", Choice.Player(BEN))
        }
        assertEquals(
            listOf("As the phase ends, Ben draws 2, then discards 1 (Minister of Policy, Scheming)"),
            play.told(end),
        )
    }

    @Test
    fun `laws that cap cards and fleet tokens are told only as voted For`() {
        val against = game(seats = 3) {
            law("sanctions", "Executive Sanctions", Choice.Against)
            law("regulations", "Fleet Regulations", Choice.Against)
        }
        assertEquals(emptyList(), against.told(draw) + against.told(gain))

        val play = game(seats = 3) {
            law("sanctions", "Executive Sanctions", Choice.For)
            law("regulations", "Fleet Regulations", Choice.For)
        }
        assertEquals(listOf("Hand limit 3 (Executive Sanctions)"), play.told(draw))
        assertEquals(listOf("At most 4 fleet tokens (Fleet Regulations)"), play.told(gain))
        play.faction(CLEO, "yssaril")
        assertEquals("Hand limit 3, not for Cleo (Executive Sanctions)", play.told(draw).last())
    }

    @Test
    fun `a Titans breakthrough tells of the cards for coexisting, once it is gained`() {
        val play = game(seats = 3, ruleset = EDGE_GAME) { faction(ANNA, "titans") }
        assertEquals(emptyList(), play.told(draw))
        play.breakthrough(ANNA)
        assertEquals(
            listOf("For each player coexisting with Anna, both draw +1 (Slumberstate Computing)"),
            play.told(draw),
        )
    }

    @Test
    fun `an eliminated player is never named`() {
        val play = game(seats = 3) {
            faction(ANNA, "arborec")
            faction(BEN, "yssaril")
            faction(CLEO, "sol")
            tech(ANNA, "hm")
            law("sanctions", "Executive Sanctions", Choice.For)
            eliminate(ANNA)
            eliminate(BEN)
        }
        val told = StatusStep.entries.flatMap { play.told(it) }
        assertEquals(emptyList(), told.filter { "Anna" in it || "Ben" in it })
    }
}
