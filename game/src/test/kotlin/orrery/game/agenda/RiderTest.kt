package orrery.game.agenda

import kotlin.test.Test
import kotlin.test.assertEquals
import orrery.catalog.FactionId
import orrery.catalog.VpSourceId
import orrery.game.GrantId
import orrery.game.SeatId
import orrery.game.event.RiderPlayed
import orrery.game.event.VpGranted
import orrery.game.log.Act
import orrery.game.log.advise
import orrery.game.log.summary
import orrery.game.round.speaker
import orrery.game.score.VpSource
import orrery.game.score.contender
import orrery.game.score.points
import orrery.game.setup.createGame
import orrery.game.setup.defaultSeats
import orrery.testkit.ANNA
import orrery.testkit.BASE_GAME
import orrery.testkit.BEN
import orrery.testkit.CLEO
import orrery.testkit.DAN
import orrery.testkit.Script
import orrery.testkit.agendaPhase
import orrery.testkit.game
import orrery.testkit.openAgenda
import orrery.testkit.openCard
import orrery.testkit.resolve
import orrery.testkit.rider
import orrery.testkit.scores
import orrery.testkit.vote

class RiderTest {
    @Test
    fun `a correct Imperial Rider is worth a point, the speaker's first`() {
        val play = game(seats = 3) {
            openAgenda()
            rider(ANNA, Choice.For, imperial = true)
            rider(BEN, Choice.For, imperial = true)
            rider(CLEO, Choice.Against, imperial = true)
        }
        assertEquals("Imperial Rider", play.state.agenda.open?.riders?.first()?.name)
        play.resolve(Choice.For)
        assertEquals(listOf(1, 1, 0), play.scores())
        assertEquals(listOf(ANNA, BEN), play.state.score.grants.map { it.seat })
        assertEquals(VpSource.Named(VpSourceId("imp_rider")), play.state.score.grants.first().source)
        play.undo()
        assertEquals(listOf(0, 0, 0), play.scores())
    }

    @Test
    fun `a prediction without a point moves no score`() {
        val play = game(seats = 3) {
            openAgenda()
            rider(BEN, Choice.Against)
            resolve(Choice.Against)
        }
        assertEquals(listOf(0, 0, 0), play.scores())
        assertEquals(1, play.state.agendasThisRound().single().agenda.riders.size)
    }

    @Test
    fun `the point of a rider counts after what the card itself moves`() {
        val play = game(seats = 3) {
            points(BEN, 10)
            openCard("mutiny")
            vote(Choice.For, 1)
            rider(BEN, Choice.Against, imperial = true)
            resolve(Choice.Against)
        }
        assertEquals(10, play.state.points(BEN))
        val full = game(seats = 3) {
            points(BEN, 9)
            openCard("mutiny")
            vote(Choice.For, 1)
            rider(BEN, Choice.For, imperial = true)
        }
        assertEquals(2, full.state.resolveAgenda(Choice.For).size)
    }

    @Test
    fun `riders that make no sense change nothing`() {
        val play = game(seats = 3) { rider(BEN, Choice.For) }
        assertEquals(1, play.log.records.size)
        play.openAgenda()
        play.rider(SeatId(8), Choice.For)
        play.rider(BEN, Choice.Player(SeatId(8)))
        play.act { listOf(RiderPlayed(SeatId(8), Choice.For), RiderPlayed(BEN, Choice.Named(" "))) }
        assertEquals(emptyList(), play.state.agenda.open?.riders)
    }

    @Test
    fun `a seat plays the same rider once on an agenda`() {
        val play = game(seats = 3) {
            openAgenda()
            rider(BEN, Choice.For, imperial = true)
            rider(BEN, Choice.For, imperial = true)
            rider(BEN, Choice.Against, imperial = true)
            rider(BEN, Choice.For)
            rider(BEN, Choice.For)
            rider(BEN, Choice.Against)
            rider(CLEO, Choice.For, imperial = true)
        }
        assertEquals(6, play.log.records.size)
        val riders = play.state.agenda.open?.riders
        play.act { listOf(RiderPlayed(BEN, Choice.For)) }
        assertEquals(riders, play.state.agenda.open?.riders)
        play.resolve(Choice.For)
        assertEquals(listOf(0, 1, 1), play.scores())
        play.openAgenda()
        play.rider(BEN, Choice.For, imperial = true)
        assertEquals(1, play.state.agenda.open?.riders?.size)
    }

    @Test
    fun `a prediction is summed up in words`() {
        val play = game(seats = 3) { openAgenda() }
        val act = Act(play.now, listOf(RiderPlayed(BEN, Choice.Against)))
        assertEquals("Ben predicted Against", summary(play.state, act))
    }

    @Test
    fun `a rider keeps its player from voting, a prediction only when it says so`() {
        val play = game(seats = 3) {
            openAgenda()
            rider(BEN, Choice.For, imperial = true)
            rider(CLEO, Choice.For, bars = true)
            rider(ANNA, Choice.For)
        }
        assertEquals(listOf(ANNA), play.state.votingOrder())
        assertEquals(ANNA, play.state.voter())
        assertEquals(listOf(BEN, CLEO), play.state.nonVoters())
        for (seat in listOf(BEN, CLEO)) {
            val events = play.state.castVote(Choice.For, 2, seat)
            val advice = advise(play.state, events)
            assertEquals(listOf("agenda.rider"), advice.map { it.code })
        }
        play.vote(Choice.For, 2, BEN)
        assertEquals(2, play.state.tally()[Choice.For])
        assertEquals(listOf(CLEO), play.state.nonVoters())
        play.resolve(Choice.For)
        play.openAgenda()
        assertEquals(listOf(BEN, CLEO, ANNA), play.state.votingOrder())
    }

    @Test
    fun `an Imperial Rider of an older log keeps from voting too`() {
        val play = game(seats = 3) { openAgenda() }
        play.act { listOf(RiderPlayed(BEN, Choice.For, "Imperial Rider", VpSourceId("imp_rider"))) }
        assertEquals(CLEO, play.state.voter())
    }

    @Test
    fun `a faction that does not vote can be made to vote anyway`() {
        val players = defaultSeats(3).map { if (it.id == BEN) it.copy(faction = FactionId("nekro")) else it }
        val play = Script(createGame(players, BASE_GAME))
        play.openAgenda()
        assertEquals(listOf(BEN), play.state.nonVoters())
        val events = play.state.castVote(Choice.For, 2, BEN)
        val advice = advise(play.state, events)
        assertEquals(listOf("agenda.cannotVote"), advice.map { it.code })
        play.vote(Choice.For, 2, BEN)
        assertEquals(2, play.state.tally()[Choice.For])
        assertEquals(emptyList(), play.state.nonVoters())
        assertEquals(CLEO, play.state.voter())
        assertEquals(emptyList(), play.state.castVote(Choice.For, 2, BEN))
    }

    @Test
    fun `the card's points reach the target before a rider's`() {
        val play = game(seats = 4, speaker = ANNA) {
            points(ANNA, 9)
            points(CLEO, 9)
            agendaPhase()
            openCard("mutiny")
            rider(ANNA, Choice.For, imperial = true)
            vote(Choice.For, 3, CLEO)
            resolve(Choice.For)
        }
        assertEquals(listOf(10, 0, 10), play.scores())
        assertEquals(CLEO, play.state.contender())
    }

    @Test
    fun `riders that reach the target together go in speaker order`() {
        val play = game(seats = 3, speaker = BEN) {
            points(ANNA, 9)
            points(CLEO, 9)
            agendaPhase()
            openAgenda()
            rider(ANNA, Choice.For, imperial = true)
            rider(CLEO, Choice.For, imperial = true)
            resolve(Choice.For)
        }
        assertEquals(CLEO, play.state.contender())
    }

    @Test
    fun `a rider comes after the card in games from before scores were capped too`() {
        val play = game(seats = 4, speaker = ANNA) {
            agendaPhase()
            act {
                listOf(
                    VpGranted(GrantId(1), CLEO, VpSource.Named(VpSourceId("mutiny")), 10),
                    VpGranted(GrantId(2), ANNA, VpSource.Named(VpSourceId("imp_rider")), 10),
                )
            }
        }
        assertEquals(CLEO, play.state.contender())
    }

    @Test
    fun `a Politics Rider that comes true takes the speaker token by itself`() {
        fun speakerAfter(outcome: Choice) = game(seats = 3) {
            agendaPhase()
            openAgenda()
            act { playRider(CLEO, Choice.For, name = "Politics Rider", bars = true) }
            resolve(outcome)
        }.state.speaker()
        assertEquals(CLEO, speakerAfter(Choice.For))
        assertEquals(ANNA, speakerAfter(Choice.Against))
    }

    @Test
    fun `a Politics Rider on Public Execution has the last word on the speaker token`() {
        val play = game(seats = 4) {
            agendaPhase()
            openCard("execution")
            act { playRider(DAN, Choice.Player(ANNA), name = "Politics Rider", bars = true) }
            resolve(Choice.Player(ANNA))
        }
        assertEquals(DAN, play.state.speaker())
    }
}
