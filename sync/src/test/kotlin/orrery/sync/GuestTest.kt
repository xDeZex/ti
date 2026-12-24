package orrery.sync

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import orrery.catalog.ObjectiveId
import orrery.game.GameId
import orrery.game.SeatId
import orrery.game.clock.TimerRules
import orrery.game.clock.changeBank
import orrery.game.clock.given
import orrery.game.clock.setTimer
import orrery.game.event.GameEvent
import orrery.game.event.TurnEnded
import orrery.game.log.Command
import orrery.game.round.activeSeat
import orrery.game.round.endTurn
import orrery.game.round.pass
import orrery.game.score.adjustPoints
import orrery.game.score.hasScored
import orrery.game.score.points
import orrery.game.score.toggleScore
import orrery.game.sheet.Counter
import orrery.game.sheet.adjustCounter
import orrery.sync.GuestStep.Add
import orrery.sync.GuestStep.Dropped
import orrery.sync.GuestStep.Joined
import orrery.sync.GuestStep.Over
import orrery.sync.GuestStep.Send
import orrery.sync.GuestStep.Shift
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.game

/** The game of the host is [play]; a line is only a name here, and whoever does something plays it there too. */
class GuestTest {
    private val id = GameId("one")
    private val reign = Reign(1, "host")
    private val play = game(seats = 3)
    private var file = emptyList<String>()
    private val guest = Guest({ file }) { play.state }
    private var lines = 0

    private fun receive(message: ToGuest?) = guest.receive(message, now = 0)

    private fun join() {
        guest.hello(copy = null, reign = null)
        receive(Welcome(id, 2, reign))
        assertIs<Joined>(receive(Lines(0, listOf("header", "a"))).single())
        lines = 2
    }

    private fun happens(events: List<GameEvent>) {
        play.act { events }
        assertEquals(listOf(Add(listOf("line"))), receive(Lines(lines++, listOf("line"))))
    }

    /** The only step is a proposal, which the host takes. */
    private fun taken(steps: List<GuestStep>): List<GuestStep> {
        val proposal = proposed(steps)
        happens(assertIs<Do>(proposal.wish).events)
        return receive(Answer(proposal.id))
    }

    private fun proposed(steps: List<GuestStep>): Propose {
        val proposal = assertIs<Propose>(assertIs<Send>(steps.single()).message)
        assertEquals(lines, proposal.base)
        return proposal
    }

    private val over = listOf(Over(Parting.Unreadable))

    @Test
    fun `a game it lacks comes whole, however many messages it takes`() {
        assertEquals(Send(Hello(PROTOCOL)), guest.hello(copy = null, reign = null))
        assertEquals(emptyList(), receive(Welcome(id, 3, reign)))
        assertEquals(emptyList(), receive(Lines(0, listOf("header", "a"))))
        assertEquals(listOf(Joined(id, 0, listOf("header", "a", "b"), reign)), receive(Lines(2, listOf("b"))))
    }

    @Test
    fun `it hears where the host can be reached, and of other topics nothing`() {
        join()
        val some = "10.0.0.1:47800\n\nwith space\n${"x".repeat(65)}\n10.0.0.2:47800"
        assertEquals(
            listOf(GuestStep.Reachable(listOf("10.0.0.1:47800", "10.0.0.2:47800"))),
            receive(Topic("addresses", some)),
        )
        val many = receive(Topic("addresses", List(99) { "10.0.0.$it:47800" }.joinToString("\n")))
        assertEquals(8, assertIs<GuestStep.Reachable>(many.single()).addresses.size)
        assertEquals(emptyList(), receive(Topic("weather", "10.0.0.1:47800")))
    }

    @Test
    fun `of a game it has it takes the rest, also when the hello did not name it`() {
        file = listOf("header", "a")
        guest.hello(Copy(id, 2, "hash"), reign)
        receive(Welcome(id, 3, reign))
        assertEquals(listOf(Joined(id, 2, listOf("b"), reign)), receive(Lines(2, listOf("b"))))

        guest.hello(copy = null, reign = null)
        receive(Welcome(id, 3, reign))
        assertEquals(listOf(Joined(id, 2, listOf("b"), reign)), receive(Lines(0, listOf("header", "a", "b"))))

        guest.hello(Copy(id, 2, "hash"), reign)
        assertEquals(listOf(Joined(id, 2, emptyList(), reign)), receive(Welcome(id, 2, reign)))
    }

    @Test
    fun `a file that says something else, or more, gives its place to the host's`() {
        val whole = listOf("header", "a", "b")
        for (mine in listOf(listOf("header", "x"), listOf("header", "a", "b", "c"))) {
            file = mine
            val replaced = listOf(Joined(id, mine.size, whole, reign, apart = true))
            guest.hello(copy = null, reign = null)
            receive(Welcome(id, 3, reign))
            assertEquals(replaced, receive(Lines(0, whole)))

            guest.hello(Copy(id, mine.size, "hash"), reign)
            receive(Welcome(id, 3, reign, apart = true))
            assertEquals(replaced, receive(Lines(0, whole)))
        }
    }

    @Test
    fun `a file that grew another way since the hello gives its place to the host's`() {
        file = listOf("header", "a", "x")
        guest.hello(Copy(id, 2, "hash"), reign)
        receive(Welcome(id, 3, reign))
        val whole = listOf("header", "a", "b")
        assertEquals(listOf(Joined(id, 3, whole, reign, apart = true)), receive(Lines(2, listOf("b"))))
    }

    private val sharer = Guest({ file }, { true }) { play.state }
    private val theirs = listOf("header", "a")

    /** The host has only the beginning of [file], and this device offers the rest. */
    private fun offer(vararg rest: String) {
        file = theirs + rest
        sharer.hello(Copy(id, file.size, "hash"), reign)
        sharer.receive(Welcome(id, 2, reign, apart = true), now = 0)
        val offer = sharer.receive(Lines(0, theirs), now = 0)
        assertEquals(listOf(Send(Rest(2, rest.toList(), file.size))), offer)
    }

    private fun hears(message: ToGuest) = sharer.receive(message, now = 0)

    @Test
    fun `a file that has gone on from the host's is offered, and joined once the host has it`() {
        offer("b", "c")
        assertEquals(emptyList(), hears(Topic("claims", "1")))
        assertEquals(emptyList(), hears(Topic("battle", "{}")))
        assertEquals(emptyList(), hears(Lines(2, listOf("b"))))
        val joined = listOf(Joined(id, 4, emptyList(), reign), GuestStep.Claimed(setOf(BEN)), GuestStep.Battle("{}"))
        assertEquals(joined, hears(Lines(3, listOf("c"))))
        assertEquals(listOf(Add(listOf("d"))), hears(Lines(4, listOf("d"))))
    }

    @Test
    fun `word of a new code is heard while this device still offers its lines`() {
        offer("b")
        assertEquals(emptyList(), hears(Topic("newCode", "")))
        assertEquals(listOf(Over(Parting.Closed, newCode = true)), hears(Bye(Parting.Closed)))
    }

    @Test
    fun `lines that came to the file while others were on their way are offered too`() {
        offer("b")
        file = file + "c"
        assertEquals(listOf(Send(Rest(3, listOf("c"), 4))), hears(Lines(2, listOf("b"))))
        assertEquals(listOf(Joined(id, 4, listOf("d"), reign)), hears(Lines(3, listOf("c", "d"))))
    }

    @Test
    fun `a host that went another way meanwhile, or declines, is followed all the same`() {
        offer("b", "c")
        val another = listOf(Joined(id, 4, theirs + "x", reign, apart = true))
        assertEquals(another, hears(Lines(2, listOf("x"))))
        offer("b", "c")
        assertEquals(listOf(Joined(id, 4, theirs, reign, apart = true)), hears(Declined))
        assertEquals(over, hears(Declined))
    }

    @Test
    fun `a file longer than a host may take is not offered`() {
        file = theirs + List(200_000) { "b" }
        sharer.hello(copy = null, reign = null)
        hears(Welcome(id, 2, reign))
        assertTrue(assertIs<Joined>(hears(Lines(0, theirs)).single()).apart)
    }

    @Test
    fun `what is out of order or no line ends the connection`() {
        fun joining(vararg messages: ToGuest?): List<GuestStep> {
            guest.hello(copy = null, reign = null)
            return messages.map(::receive).last()
        }
        val welcome = Welcome(id, 3, reign)
        assertEquals(over, joining(null))
        assertEquals(over, joining(Lines(0, listOf("header"))))
        assertEquals(over, joining(Answer(1)))
        assertEquals(over, joining(Time(0, 0)))
        assertEquals(over, joining(welcome.copy(lines = 0)))
        assertEquals(over, joining(welcome.copy(lines = Int.MAX_VALUE)))
        assertEquals(over, joining(welcome.copy(reign = Reign(1, "x".repeat(65)))))
        assertEquals(over, joining(welcome.copy(reign = Reign(Int.MAX_VALUE, "x"))))
        assertEquals(over, joining(welcome, welcome))
        assertEquals(over, joining(welcome, Lines(1, listOf("a"))))
        assertEquals(over, joining(welcome, Lines(0, emptyList())))
        assertEquals(over, joining(welcome, Lines(0, listOf("header", "a", "b", "c"))))
        assertEquals(over, joining(welcome, Lines(0, listOf("header\na", "b", "c"))))
        assertEquals(over, joining(welcome, Lines(0, listOf("header", "a", "\ud800"))))
        assertEquals(emptyList(), receive(welcome), "nothing counts after the end")
    }

    @Test
    fun `the same holds once it follows`() {
        for (message in listOf(null, Lines(3, listOf("b")), Lines(1, listOf("b")), Answer(1), Welcome(id, 2, reign))) {
            join()
            assertEquals(over, receive(message))
        }
        join()
        val proposal = proposed(guest.act { endTurn() })
        assertEquals(over, receive(Answer(proposal.id)), "taken, but without a line")
    }

    @Test
    fun `a game that grows past every measure is followed no longer`() {
        join()
        val long = "x".repeat(1024 * 1024)
        repeat(31) { assertEquals(listOf(Add(listOf(long))), receive(Lines(lines++, listOf(long)))) }
        assertEquals(over, receive(Lines(lines, listOf(long))))

        join()
        assertEquals(over, receive(Lines(lines, List(200_000) { "a" })))
    }

    @Test
    fun `a tap that is stale is tried again when it still means the same`() {
        join()
        val first = proposed(guest.act { adjustPoints(BEN, 1) })
        happens(listOf(TurnEnded(ANNA)))
        val second = proposed(receive(Answer(first.id, Refusal.Stale)))
        assertEquals(first.wish, second.wish)
        assertEquals(1, guest.undecided)
    }

    @Test
    fun `two players who score at the same time both do`() {
        join()
        val objective = ObjectiveId("corner")
        val first = proposed(guest.act { toggleScore(BEN, objective) })
        happens(play.state.toggleScore(ANNA, objective))
        assertEquals(emptyList(), taken(receive(Answer(first.id, Refusal.Stale))))
        assertEquals(listOf(ANNA, BEN), listOf(ANNA, BEN).filter { play.state.hasScored(it, objective) })
    }

    @Test
    fun `the same point given by hand on two devices counts once`() {
        join()
        val first = proposed(guest.act { adjustPoints(BEN, 1) })
        happens(play.state.adjustPoints(BEN, 1))
        assertEquals(listOf(Dropped(Refusal.Stale)), receive(Answer(first.id, Refusal.Stale)))
    }

    @Test
    fun `and dropped when it means nothing or something else now`() {
        join()
        val command: Command = { endTurn(ANNA) }
        val whoever: Command = { pass() }
        for (tap in listOf(command, whoever)) {
            val proposal = proposed(guest.act(tap))
            happens(play.state.endTurn())
            assertEquals(listOf(Dropped(Refusal.Stale)), receive(Answer(proposal.id, Refusal.Stale)))
            play.undo()
            happens(emptyList())
        }
        assertEquals(0, guest.undecided)
    }

    @Test
    fun `a stale undo or redo is never tried again`() {
        join()
        for (step in listOf<Guest.() -> List<GuestStep>>({ undo(1) }, { redo() })) {
            val proposal = proposed(guest.step())
            happens(play.state.endTurn())
            assertEquals(listOf(Dropped(Refusal.Stale)), receive(Answer(proposal.id, Refusal.Stale)))
        }
    }

    @Test
    fun `a second tap waits for the first, so two plus taps count twice`() {
        join()
        val plus: Command = { adjustPoints(BEN, 1) }
        val first = guest.act(plus)
        assertEquals(emptyList(), guest.act(plus))
        assertEquals(emptyList(), taken(taken(first)))
        assertEquals(2, play.state.points(BEN))
    }

    /** What was advised against was accepted as the sheet described it, so it is not to become anything else. */
    @Test
    fun `an advised tap that waited behind this device's own has to mean the same`() {
        join()
        val first = proposed(guest.act { endTurn() })
        // Too many command tokens for one player, more of them after the turn has ended.
        guest.act { adjustCounter(ANNA, Counter.Tactic, if (activeSeat() == ANNA) 30 else 40) }
        assertEquals(listOf(GuestStep.TooSoon), taken(listOf(Send(first))))
    }

    @Test
    fun `an advised tap that is stale is tried again while it says the same`() {
        join()
        val tooMany: Command = { adjustCounter(ANNA, Counter.Tactic, 30) }
        val first = proposed(guest.act(tooMany))
        happens(play.state.endTurn())
        assertEquals(first.wish, proposed(receive(Answer(first.id, Refusal.Stale))).wish)
    }

    @Test
    fun `a double End turn ends one, without a word`() {
        join()
        val end: Command = { endTurn(ANNA) }
        val first = guest.act(end)
        guest.act(end)
        assertEquals(emptyList(), taken(first))
        assertEquals(0, guest.undecided)
    }

    @Test
    fun `a tap that waited while somebody else acted has to mean the same`() {
        join()
        val first = proposed(guest.act { adjustPoints(BEN, 1) })
        guest.act { pass() }
        happens(play.state.endTurn())
        val again = receive(Answer(first.id, Refusal.Stale))
        assertEquals(listOf(Dropped(Refusal.Stale)), taken(again))
    }

    @Test
    fun `an undo that waited is dropped, for it named another act`() {
        join()
        val first = guest.act { endTurn() }
        guest.undo(1)
        assertEquals(listOf(GuestStep.TooSoon), taken(first), "nobody else was there to be faster")
    }

    @Test
    fun `a refusal clears what waited`() {
        join()
        for (refusal in listOf(Refusal.NotSaved, Refusal.Unreadable)) {
            val proposal = proposed(guest.act { adjustPoints(BEN, 1) })
            guest.act { adjustPoints(BEN, 1) }
            assertEquals(listOf(Dropped(refusal)), receive(Answer(proposal.id, refusal)))
            assertEquals(0, guest.undecided)
        }
    }

    @Test
    fun `at the end it still knows how many taps were left without an answer`() {
        join()
        guest.act { adjustPoints(BEN, 1) }
        guest.act { adjustPoints(BEN, 1) }
        assertEquals(listOf(Over(Parting.Closed)), receive(Bye(Parting.Closed)))
        assertEquals(2, guest.undecided)
    }

    @Test
    fun `the answer with the shortest way tells the host's time`() {
        join()
        assertEquals(listOf(Shift(980)), guest.receive(Time(sent = 100, host = 1_100), now = 140))
        assertEquals(listOf(Shift(998)), guest.receive(Time(sent = 200, host = 1_200), now = 204))
        assertEquals(listOf(Shift(998)), guest.receive(Time(sent = 300, host = 1_390), now = 400))
        assertEquals(emptyList(), guest.receive(Time(sent = 900, host = 1_900), now = 800))
        assertEquals(emptyList(), guest.receive(Time(sent = 900, host = Long.MAX_VALUE), now = 900))
    }

    @Test
    fun `a goodbye says why, and a topic is ignored`() {
        join()
        assertEquals(emptyList(), receive(Topic("weather", "{}")))
        assertEquals(listOf(Over(Parting.Protocol, 3)), receive(Bye(Parting.Protocol, 3)))
        assertEquals(emptyList(), guest.act { endTurn() })
    }

    @Test
    fun `it says something of the battle once it has joined, and hears of it`() {
        assertEquals(emptyList(), guest.battle("one"))
        join()
        assertEquals(listOf(Send(Topic("battle", "one"))), guest.battle("one"))
        assertEquals(listOf(GuestStep.Battle("two")), receive(Topic("battle", "two")))
    }

    @Test
    fun `it says who plays here once it has joined, and hears who plays elsewhere`() {
        assertEquals(emptyList(), guest.claim(setOf(BEN)))
        join()
        assertEquals(listOf(Send(Topic("claims", "0,1"))), guest.claim(setOf(BEN, ANNA)))
        assertEquals(listOf(Send(Topic("claims", ""))), guest.claim(emptySet()))
        assertEquals(listOf(GuestStep.Claimed(setOf(SeatId(2)))), receive(Topic("claims", "2")))
        assertEquals(emptyList(), receive(Topic("claims", "2,nobody")))
    }

    @Test
    fun `a second tap on a time before the first one shows gives nothing more, and is said`() {
        join()
        happens(play.state.setTimer(TimerRules.Default))
        val shown = play.state.given(BEN)
        val minute: Command = { changeBank(BEN, 60_000, shown) }
        val first = guest.act(minute)
        guest.act(minute)
        assertEquals(listOf(GuestStep.TooSoon), taken(first))
        assertEquals(60_000, play.state.given(BEN))
        assertEquals(0, guest.undecided)
    }

    @Test
    fun `a minute somebody else has given meanwhile is not given again`() {
        join()
        happens(play.state.setTimer(TimerRules.Default))
        val shown = play.state.given(BEN)
        val first = proposed(guest.act { changeBank(BEN, 60_000, shown) })
        happens(play.state.changeBank(BEN, 60_000))
        assertEquals(listOf(Dropped(Refusal.Stale)), receive(Answer(first.id, Refusal.Stale)))
    }

    @Test
    fun `a host that says nothing of battles shares none`() {
        for ((can, battles) in listOf(emptyList<String>() to false, listOf("chess", "battle") to true)) {
            val guest = Guest({ listOf("header") }) { null }
            guest.hello(Copy(id, 1, "h"), null)
            val steps = guest.receive(Welcome(id, 1, reign, can), now = 0)
            assertEquals(battles, (steps.first() as Joined).battles)
        }
    }

    @Test
    fun `an answer that the others cannot account for tells that a clock was set, and they are forgotten`() {
        join()
        assertEquals(listOf(Shift(980)), guest.receive(Time(sent = 100, host = 1_100), now = 140))
        // This device's clock goes five minutes on.
        val later = guest.receive(Time(sent = 300_200, host = 1_200), now = 300_240)
        assertEquals(listOf(Shift(-299_020)), later)
        assertEquals(listOf(Shift(-299_020)), guest.receive(Time(sent = 300_300, host = 1_330), now = 300_400))
    }

    @Test
    fun `a goodbye after word of a new code says so`() {
        join()
        assertEquals(emptyList(), receive(Topic("newCode", "")))
        assertEquals(listOf(Over(Parting.Closed, newCode = true)), receive(Bye(Parting.Closed)))
    }
}
