package orrery.game.agenda

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import orrery.catalog.AgendaId
import orrery.game.event.AgendaResolved
import orrery.game.log.Act
import orrery.game.log.summary
import orrery.testkit.ANNA
import orrery.testkit.BASE_GAME
import orrery.testkit.BEN
import orrery.testkit.CLEO
import orrery.testkit.Script
import orrery.testkit.agendaPhase
import orrery.testkit.game
import orrery.testkit.openCard
import orrery.testkit.rider
import orrery.testkit.scores
import orrery.testkit.vote

class HiddenCardTest {
    private fun covert(vote: Script.() -> Unit) = game(seats = 3, ruleset = BASE_GAME.copy(pok = true)) {
        agendaPhase()
        openCard("covert")
        vote()
    }

    private fun Script.resolveAs(card: String, outcome: Choice) = act { resolveAgenda(outcome, was = AgendaId(card)) }

    @Test
    fun `a law passed while hidden comes into play with its point`() {
        val play = covert {
            vote(Choice.Named("ben"), 3, BEN)
            vote(Choice.Named("Anna"), 1, CLEO)
        }
        val shown = play.state.revealedAs(AgendaId("censure"))!!
        assertEquals(mapOf<Choice, Int>(Choice.Player(BEN) to 3, Choice.Player(ANNA) to 1), shown.tally())
        play.resolveAs("censure", Choice.Player(BEN))
        assertEquals(listOf(0, 1, 0), play.scores())
        val law = play.state.laws().single()
        assertEquals("Political Censure" to Choice.Player(BEN), law.name to law.elected)
        assertEquals(1, play.state.agendasDone())
        assertEquals("Political Censure", play.state.agendasThisRound().single().name)
    }

    @Test
    fun `the votes for a hidden card count for its points`() {
        val play = covert {
            vote(Choice.Named("For"), 3, BEN)
            vote(Choice.Named("against"), 1, CLEO)
        }
        play.resolveAs("mutiny", Choice.For)
        assertEquals(listOf(0, 1, 0), play.scores())
    }

    @Test
    fun `whoever a hidden card executed has no votes for the rest of the phase`() {
        val play = covert { }
        play.resolveAs("execution", Choice.Player(BEN))
        play.openCard("censure")
        assertEquals("agenda.executed", play.state.voteBar(BEN)?.code)
    }

    @Test
    fun `without the card a hidden vote is only its outcome`() {
        val play = covert { }
        play.act { resolveAgenda(Choice.Named("Ben")) }
        assertEquals(emptyList(), play.state.laws())
        assertEquals("Covert Legislation", play.state.agendasThisRound().single().name)
    }

    @Test
    fun `only a hidden card is turned over, and not into another one`() {
        assertNull(covert { }.state.revealedAs(AgendaId("covert")))
        val open = game(seats = 3) { openCard("mutiny") }
        assertNull(open.state.revealedAs(AgendaId("execution")))
        assertEquals(emptyList(), open.state.resolveAgenda(Choice.For, was = AgendaId("execution")))
    }

    @Test
    fun `the timeline names the card that was hidden`() {
        val said = summary(covert { }.state, Act(0, listOf(AgendaResolved(Choice.Player(BEN), AgendaId("censure")))))
        assertEquals("Covert Legislation (Political Censure): Ben elected", said)
    }

    @Test
    fun `a law that was hidden is put right afterwards, its point with it`() {
        val play = covert { }
        play.resolveAs("censure", Choice.Player(BEN))
        play.nextRound()
        play.act { correctVote(voteOn(laws().single())!!, Choice.Player(CLEO)) }
        assertEquals(listOf(0, 0, 1), play.scores())
        val law = play.state.laws().single()
        assertEquals("Political Censure" to Choice.Player(CLEO), law.name to law.elected)
    }

    @Test
    fun `a law that was hidden and voted down is put right afterwards`() {
        val play = covert { }
        play.resolveAs("regulations", Choice.Against)
        play.act { correctVote(votesOnLawsGone().single(), Choice.For) }
        assertEquals("Fleet Regulations", play.state.laws().single().name)
    }

    @Test
    fun `a directive that was hidden is put right afterwards, points with it`() {
        val play = covert {
            points(BEN, 2)
            vote(Choice.Named("For"), 3, BEN)
            vote(Choice.Named("Against"), 4, CLEO)
            rider(ANNA, Choice.Named("For"), imperial = true)
        }
        play.resolveAs("mutiny", Choice.Against)
        assertEquals(listOf(0, 1, 0), play.scores())
        play.act { correctVote(agenda.resolved.last(), Choice.For) }
        assertEquals(listOf(1, 3, 0), play.scores())
        play.undo()
        assertEquals(listOf(0, 1, 0), play.scores())
    }
}
