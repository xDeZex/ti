package orrery.game.agenda

import kotlin.test.Test
import kotlin.test.assertEquals
import orrery.catalog.AgendaOutcome
import orrery.catalog.AgendaType
import orrery.catalog.VpSourceId
import orrery.game.SeatId
import orrery.game.log.Act
import orrery.game.log.summary
import orrery.game.score.addPoints
import orrery.game.score.ledger
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.CLEO
import orrery.testkit.Script
import orrery.testkit.agendaPhase
import orrery.testkit.game
import orrery.testkit.openAgenda
import orrery.testkit.openCard
import orrery.testkit.removeLaw
import orrery.testkit.resolve
import orrery.testkit.rider
import orrery.testkit.scores

/** The vote on a law, put right rounds later. */
class LawVotesTest {
    private fun voted(card: String, outcome: Choice, pointTo: SeatId? = null, before: Script.() -> Unit = {}) =
        game(seats = 3) {
            agendaPhase()
            openCard(card)
            before()
            resolve(outcome, pointTo)
            nextRound()
        }

    private fun Script.correct(outcome: Choice, pointTo: SeatId? = null) =
        act { correctVote(agenda.resolved.last(), outcome, pointTo) }

    private fun Script.elected() = state.laws().map { it.elected }

    @Test
    fun `Against becomes For and back, riders with it, and what was played since stays`() {
        val play = voted("regulations", Choice.Against) {
            rider(BEN, Choice.For, imperial = true)
            rider(ANNA, Choice.Against, imperial = true)
        }
        play.points(CLEO, 2)
        assertEquals(listOf(1, 0, 2), play.scores())
        assertEquals(listOf("Fleet Regulations"), play.state.votesOnLawsGone().map { it.name })

        play.correct(Choice.For)
        assertEquals(listOf(0, 1, 2), play.scores())
        assertEquals(listOf<Choice>(Choice.For), play.elected())
        assertEquals(1, play.state.passedIn(play.state.laws().single()))
        assertEquals(emptyList(), play.state.votesOnLawsGone())
        assertEquals(2, play.state.round.number)

        play.correct(Choice.Against)
        assertEquals(listOf(1, 0, 2), play.scores())
        assertEquals(emptyList(), play.elected())

        play.undo()
        assertEquals(listOf(0, 1, 2), play.scores())
        assertEquals(listOf<Choice>(Choice.For), play.elected())
    }

    @Test
    fun `another player elected has the law and its point`() {
        for (card in listOf("shard_of_the_throne", "crown_of_emphidia", "censure")) {
            val play = voted(card, Choice.Player(BEN)) { rider(ANNA, Choice.Player(BEN), imperial = true) }
            assertEquals(listOf(1, 1, 0), play.scores(), card)
            play.correct(Choice.Player(CLEO))
            assertEquals(listOf(0, 0, 1), play.scores(), card)
            assertEquals(listOf<Choice>(Choice.Player(CLEO)), play.elected(), card)
        }
    }

    @Test
    fun `another planet elected gives the point to who controls that one`() {
        val play = voted("holy_planet_of_ixth", Choice.Named("Bereg"), BEN)
        assertEquals(true, play.state.needsPointFor(play.state.agenda.resolved.last()))
        play.correct(Choice.Named("Lodor"), CLEO)
        assertEquals(listOf(0, 0, 1), play.scores())
        assertEquals(listOf<Choice>(Choice.Named("Lodor")), play.elected())
        play.correct(Choice.Named("Bereg"))
        assertEquals(listOf(0, 0, 0), play.scores())
    }

    @Test
    fun `a law wrongly removed comes back, and a point it left is not given twice`() {
        val play = voted("shard_of_the_throne", Choice.Player(BEN))
        play.removeLaw(LawId(1))
        play.correct(Choice.Player(BEN))
        assertEquals(listOf(0, 1, 0), play.scores())
        assertEquals(listOf<Choice>(Choice.Player(BEN)), play.elected())
    }

    @Test
    fun `a vote that is not the last on its law, or is right already, changes nothing`() {
        val play = voted("regulations", Choice.For)
        val first = play.state.agenda.resolved.last()
        assertEquals(emptyList(), play.state.correctVote(first, Choice.For))
        play.removeLaw(LawId(1))
        play.agendaPhase()
        play.openCard("regulations")
        play.resolve(Choice.Against)
        assertEquals(emptyList(), play.state.correctVote(first, Choice.For))
    }

    @Test
    fun `directives and agendas without a name are not offered`() {
        val play = game(seats = 3) {
            agendaPhase()
            openAgenda("House rule")
            resolve(Choice.Against)
            openAgenda("", AgendaType.Law, AgendaOutcome.ForAgainst)
            resolve(Choice.Against)
        }
        assertEquals(emptyList(), play.state.votesOnLawsGone())
    }

    @Test
    fun `the act says what is in play now`() {
        val against = voted("regulations", Choice.Against).state
        val passes = against.correctVote(against.agenda.resolved.last(), Choice.For)
        assertEquals("Law passed: Fleet Regulations", summary(against, Act(0, passes)))
        val elected = voted("minister_war", Choice.Player(BEN)).state
        val moves = elected.correctVote(elected.agenda.resolved.last(), Choice.Player(CLEO))
        assertEquals("Minister of War now with Cleo", summary(elected, Act(0, moves)))
    }

    /** Votes of one round after another, [outcomes] in turn, each with Cleo's rider for [Choice.For]. */
    private fun ridden(vararg outcomes: Pair<String, Choice>) = game(seats = 3) {
        outcomes.forEach { (card, outcome) ->
            agendaPhase()
            openCard(card)
            rider(CLEO, Choice.For, imperial = true)
            resolve(outcome)
            nextRound()
        }
    }

    private fun Script.correctFirst(outcome: Choice, pointTo: SeatId? = null) =
        act { correctVote(agenda.resolved.first(), outcome, pointTo) }

    @Test
    fun `a rider paid on a later vote is not touched`() {
        val taken = ridden("regulations" to Choice.For, "sanctions" to Choice.For)
        assertEquals(listOf(0, 0, 2), taken.scores())
        taken.correctFirst(Choice.Against)
        assertEquals(listOf(0, 0, 1), taken.scores())

        val paid = ridden("regulations" to Choice.Against, "sanctions" to Choice.For)
        assertEquals(listOf(0, 0, 1), paid.scores())
        paid.correctFirst(Choice.For)
        assertEquals(listOf(0, 0, 2), paid.scores())
        paid.correctFirst(Choice.Against)
        assertEquals(listOf(0, 0, 1), paid.scores())
    }

    @Test
    fun `a point entered by hand may be the vote's, so it stays, none is added and it is said`() {
        val play = ridden("regulations" to Choice.Against)
        play.act { addPoints(CLEO, VpSourceId("imp_rider")) }
        val vote = play.state.agenda.resolved.single()
        assertEquals(setOf(CLEO), play.state.pointsInDoubt(vote, Choice.For))
        play.correct(Choice.For)
        assertEquals(listOf(0, 0, 1), play.scores())
        assertEquals(listOf<Choice>(Choice.For), play.elected())

        val clear = ridden("regulations" to Choice.Against, "sanctions" to Choice.For).state
        assertEquals(emptySet(), clear.pointsInDoubt(clear.agenda.resolved.first(), Choice.For))
    }

    @Test
    fun `a point given while the law is gone tells no vote, so it is in doubt from then on`() {
        val play = voted("regulations", Choice.For) { rider(ANNA, Choice.Against, imperial = true) }
        play.removeLaw(LawId(1))
        play.correct(Choice.Against)
        assertEquals(listOf(1, 0, 0), play.scores())

        fun doubt(outcome: Choice) = play.state.pointsInDoubt(play.state.agenda.resolved.last(), outcome)
        assertEquals(setOf(ANNA), doubt(Choice.For))
        play.correct(Choice.For)
        assertEquals(listOf(1, 0, 0), play.scores())
        assertEquals(setOf(ANNA), doubt(Choice.Against))
        play.correct(Choice.Against)
        assertEquals(listOf(1, 0, 0), play.scores())
    }

    @Test
    fun `a point moved in play, or put right before, is still the one the vote gave`() {
        val play = voted("shard_of_the_throne", Choice.Player(BEN))
        play.transfer(play.state.ledger(BEN).single().id, ANNA)
        play.correct(Choice.Player(CLEO))
        assertEquals(listOf(0, 0, 1), play.scores())
        play.correct(Choice.Player(BEN))
        assertEquals(listOf(0, 1, 0), play.scores())
    }

    /** Miscount calls Ben's Shard back, and the second vote gives it to Cleo; Ben keeps the point. */
    private fun revoted(again: Script.() -> Unit) = game(seats = 3) {
        agendaPhase()
        openCard("shard_of_the_throne")
        resolve(Choice.Player(BEN))
        openCard("miscount")
        resolve(Choice.Named("Shard of the Throne"))
        again()
        resolve(Choice.Player(CLEO))
    }

    @Test
    fun `a second vote put right leaves the point of the first`() {
        val play = revoted { act { openSecondVote() } }
        assertEquals(listOf(0, 1, 1), play.scores())
        play.correct(Choice.Player(ANNA))
        assertEquals(listOf(1, 1, 0), play.scores())
    }

    @Test
    fun `a second vote typed in by hand has its card, so the point goes with the law`() {
        val play = revoted { openAgenda("shard of the throne", outcome = AgendaOutcome.ElectPlayer) }
        play.correct(Choice.Player(ANNA))
        assertEquals(listOf(1, 1, 0), play.scores())
        assertEquals(listOf<Choice>(Choice.Player(ANNA)), play.elected())
        assertEquals(listOf("shard_of_the_throne"), play.state.laws().map { it.card?.value })
    }

    @Test
    fun `a point that left with its card at the second vote is not taken for the new one`() {
        val play = game(seats = 3) {
            agendaPhase()
            openCard("censure")
            resolve(Choice.Player(BEN))
            openCard("miscount")
            resolve(Choice.Named("Political Censure"))
            act { openSecondVote() }
            resolve(Choice.Player(CLEO))
        }
        play.correct(Choice.Player(ANNA))
        assertEquals(listOf(1, 0, 0), play.scores())
    }

    @Test
    fun `of two laws with one name each is put right by its own vote`() {
        for (sameRound in listOf(true, false)) {
            val play = game(seats = 3) {
                agendaPhase()
                openAgenda("House rule", AgendaType.Law, AgendaOutcome.ElectPlayer)
                resolve(Choice.Player(BEN))
                if (!sameRound) {
                    nextRound()
                    agendaPhase()
                }
                openAgenda("House rule", AgendaType.Law, AgendaOutcome.ElectPlayer)
                resolve(Choice.Player(CLEO))
            }
            play.act { correctVote(voteOn(laws().first())!!, Choice.Player(ANNA)) }
            assertEquals(setOf<Choice>(Choice.Player(ANNA), Choice.Player(CLEO)), play.elected().toSet())
            play.act { correctVote(voteOn(laws().first())!!, Choice.Player(BEN)) }
            assertEquals(setOf<Choice>(Choice.Player(ANNA), Choice.Player(BEN)), play.elected().toSet())
        }
    }

    @Test
    fun `a law that a vote repealed comes back`() {
        val play = voted("regulations", Choice.For)
        play.agendaPhase()
        play.openAgenda("Repeal", outcome = AgendaOutcome.ElectLaw)
        play.resolve(Choice.Named("Fleet Regulations"))
        assertEquals(emptyList(), play.elected())
        play.act { correctVote(votesOnLawsGone().single(), Choice.For) }
        assertEquals(listOf<Choice>(Choice.For), play.elected())
        assertEquals(1, play.state.passedIn(play.state.laws().single()))
    }

    @Test
    fun `every law that one vote discarded comes back by itself`() {
        val play = game(seats = 3) {
            agendaPhase()
            openCard("regulations")
            resolve(Choice.For)
            openCard("censure")
            resolve(Choice.Player(BEN))
            openCard("constitution")
            resolve(Choice.For)
        }
        assertEquals(listOf(0, 0, 0), play.scores())
        play.act { correctVote(votesOnLawsGone().first(), Choice.For) }
        play.act { correctVote(votesOnLawsGone().single(), Choice.Player(BEN)) }
        assertEquals(listOf(Choice.For, Choice.Player(BEN)), play.elected())
        assertEquals(listOf(0, 1, 0), play.scores())
    }
}
