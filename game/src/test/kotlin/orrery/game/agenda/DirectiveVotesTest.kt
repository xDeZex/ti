package orrery.game.agenda

import kotlin.test.Test
import kotlin.test.assertEquals
import orrery.game.SeatId
import orrery.game.log.setEliminated
import orrery.game.round.activeSeat
import orrery.game.round.giveSpeaker
import orrery.game.round.speaker
import orrery.game.score.points
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.CLEO
import orrery.testkit.DAN
import orrery.testkit.Script
import orrery.testkit.agendaPhase
import orrery.testkit.game
import orrery.testkit.openCard
import orrery.testkit.resolve
import orrery.testkit.rider
import orrery.testkit.vote

/** What a vote did to the points and the speaker token, put right after it. Anna is the first speaker. */
class DirectiveVotesTest {
    private fun voted(card: String, outcome: Choice, before: Script.() -> Unit = {}) = game(seats = 4) {
        agendaPhase()
        openCard(card)
        before()
        resolve(outcome)
    }

    private fun Script.politics(seat: SeatId, prediction: Choice) =
        act { playRider(seat, prediction, name = "Politics Rider", bars = true) }

    private fun Script.points() = state.setup.seats.map { state.points(it.id) }

    private fun Script.correct(outcome: Choice) = act { correctVote(agenda.resolved.last(), outcome) }

    @Test
    fun `the points of a directive go to who had to get them then, whatever was scored since`() {
        val play = voted("seed_empire", Choice.For) {
            points(BEN, 3)
            points(CLEO, 1)
            points(DAN, 1)
        }
        assertEquals(listOf(0, 4, 1, 1), play.points())
        play.points(ANNA, 5)
        play.correct(Choice.Against)
        assertEquals(listOf(6, 3, 1, 1), play.points())
        play.correct(Choice.For)
        assertEquals(listOf(5, 4, 1, 1), play.points())
    }

    @Test
    fun `points and token follow every further correction, and a point entered by hand stays`() {
        val play = voted("execution", Choice.Player(ANNA)) {
            rider(DAN, Choice.Player(ANNA), imperial = true)
            rider(BEN, Choice.Player(CLEO), imperial = true)
        }
        play.points(CLEO, 1)
        repeat(2) {
            play.correct(Choice.Player(CLEO))
            assertEquals(listOf(0, 1, 1, 0) to ANNA, play.points() to play.state.speaker())
            play.correct(Choice.Player(ANNA))
            assertEquals(listOf(0, 0, 1, 1) to BEN, play.points() to play.state.speaker())
        }
    }

    @Test
    fun `who leads and who trails is counted among those who played at the vote`() {
        fun play(outcome: Choice) = voted("seed_empire", outcome) {
            points(ANNA, 1)
            points(BEN, 2)
            points(CLEO, 3)
        }

        val last = play(Choice.For)
        last.act { setEliminated(DAN, true) }
        last.correct(Choice.Against)
        assertEquals(listOf(1, 2, 3, 0), last.points())

        val leader = play(Choice.For)
        leader.act { setEliminated(CLEO, true) }
        assertEquals(emptyList(), leader.state.run { correctVote(agenda.resolved.last(), Choice.For) })
    }

    @Test
    fun `a point the card took from a voter eliminated before the outcome is known as its own`() {
        val play = voted("mutiny", Choice.Against) {
            points(BEN, 2)
            vote(Choice.For, 2, BEN)
            act { setEliminated(BEN, true) }
        }
        assertEquals(emptyList(), play.state.run { correctVote(agenda.resolved.last(), Choice.Against) })
    }

    @Test
    fun `who had no point to lose at the vote loses none later`() {
        val play = voted("mutiny", Choice.For) {
            vote(Choice.For, 2, BEN)
            vote(Choice.For, 2, CLEO)
            points(CLEO, 1)
        }
        assertEquals(listOf(0, 1, 2, 0), play.points())
        play.points(BEN, 4)
        play.correct(Choice.Against)
        assertEquals(listOf(0, 4, 0, 0), play.points())
    }

    @Test
    fun `the riders on a directive follow its outcome`() {
        val play = voted("execution", Choice.Player(CLEO)) {
            rider(BEN, Choice.Player(CLEO), imperial = true)
            rider(DAN, Choice.Player(ANNA), imperial = true)
        }
        play.correct(Choice.Player(ANNA))
        assertEquals(listOf(0, 0, 0, 1), play.points())
    }

    @Test
    fun `the token goes on when the speaker was elected after all, and back when not`() {
        val missed = voted("execution", Choice.Player(CLEO))
        missed.correct(Choice.Player(ANNA))
        assertEquals(BEN, missed.state.speaker())

        val wrong = voted("execution", Choice.Player(ANNA))
        assertEquals(BEN, wrong.state.speaker())
        wrong.correct(Choice.Player(CLEO))
        assertEquals(ANNA, wrong.state.speaker())
        wrong.undo()
        assertEquals(BEN, wrong.state.speaker())
    }

    @Test
    fun `a Politics Rider on a law takes the token, gives it back and takes it again with the outcome`() {
        val play = voted("regulations", Choice.Against) { politics(CLEO, Choice.For) }
        assertEquals(ANNA, play.state.speaker())
        play.correct(Choice.For)
        assertEquals(CLEO, play.state.speaker())
        play.correct(Choice.Against)
        assertEquals(ANNA, play.state.speaker())
        play.correct(Choice.For)
        assertEquals(CLEO, play.state.speaker())
    }

    @Test
    fun `a speaker the table changed since the vote stays, also when it is changed back`() {
        val play = voted("regulations", Choice.Against) { politics(CLEO, Choice.For) }
        play.act { giveSpeaker(DAN) }
        play.act { giveSpeaker(ANNA) }
        play.correct(Choice.For)
        assertEquals(ANNA, play.state.speaker())
        assertEquals(1, play.state.laws().size)
    }

    @Test
    fun `the token a later vote or an elimination moved stays`() {
        val later = voted("regulations", Choice.For) { politics(CLEO, Choice.For) }
        later.openCard("execution")
        later.resolve(Choice.Player(CLEO))
        assertEquals(DAN, later.state.speaker())
        later.act { correctVote(agenda.resolved.first(), Choice.Against) }
        assertEquals(DAN, later.state.speaker())

        val left = voted("minister_war", Choice.Player(CLEO)) { politics(CLEO, Choice.Player(CLEO)) }
        left.act { setEliminated(CLEO, true) }
        assertEquals(DAN, left.state.speaker())
        left.correct(Choice.Player(BEN))
        assertEquals(DAN, left.state.speaker())
    }

    @Test
    fun `whoever has the turn keeps it when the token moves`() {
        val play = voted("regulations", Choice.Against) { politics(CLEO, Choice.For) }
        play.nextRound()
        play.startActionPhase()
        play.endTurn()
        assertEquals(BEN, play.state.activeSeat())
        play.correct(Choice.For)
        assertEquals(CLEO, play.state.speaker())
        assertEquals(BEN, play.state.activeSeat())
    }
}
