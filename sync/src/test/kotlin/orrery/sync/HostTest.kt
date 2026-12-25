package orrery.sync

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import orrery.game.GameId
import orrery.game.SeatId
import orrery.game.event.TurnEnded
import orrery.store.hashOf
import orrery.sync.HostStep.HangUp
import orrery.sync.HostStep.Send
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.CLEO

class HostTest {
    private val id = GameId("one")
    private val reign = Reign(1, "me")
    private val lines = listOf("header", "a", "b", "c")
    private val host = Host(id, reign, lines, ::hashOf)
    private val wish = Do(listOf(TurnEnded(ANNA)))

    private fun copy(count: Int) = Copy(id, count, hashOf(lines.take(count)))
    private fun parted(guest: Int, why: Parting) = listOf(Send(guest, Bye(why)), HangUp(guest))
    private fun join(guest: Int) = host.receive(guest, Hello(PROTOCOL), now = 0)

    @Test
    fun `a device gets what it lacks`() {
        val welcome = Welcome(id, 4, reign)
        assertEquals(listOf(Send(1, welcome), Send(1, Lines(0, lines))), join(1))
        val partial = host.receive(2, Hello(PROTOCOL, copy(2)), now = 0)
        assertEquals(listOf(Send(2, welcome), Send(2, Lines(2, listOf("b", "c")))), partial)
        assertEquals(listOf(Send(3, welcome)), host.receive(3, Hello(PROTOCOL, copy(4)), now = 0))
        val another = Hello(PROTOCOL, Copy(GameId("two"), 9, "x"))
        assertEquals(listOf(Send(4, welcome), Send(4, Lines(0, lines))), host.receive(4, another, now = 0))
        assertEquals(4, host.count)
    }

    @Test
    fun `a device is told where the host can be reached, behind the lines, and again when that changes`() {
        val host = Host(id, reign, lines, ::hashOf, listOf("10.0.0.1:47800", "10.0.0.2:47800"))
        val told = host.receive(1, Hello(PROTOCOL), now = 0).last()
        assertEquals(Send(1, Topic("addresses", "10.0.0.1:47800\n10.0.0.2:47800")), told)
        assertEquals(listOf(Send(1, Topic("addresses", "10.0.0.3:47800"))), host.moved(listOf("10.0.0.3:47800")))
        assertEquals(emptyList(), host.moved(emptyList()))
    }

    @Test
    fun `a long game goes out in messages that fit`() {
        val long = List(20) { "\"".repeat(100_000) + it }
        val steps = Host(id, reign, long, ::hashOf).receive(1, Hello(PROTOCOL), now = 0)
        val sent = steps.map { assertIs<Send>(it).message }.filterIsInstance<Lines>()
        assertEquals(long, sent.flatMap { it.lines })
        assertEquals(sent.runningFold(0) { from, it -> from + it.lines.size }.dropLast(1), sent.map { it.from })
        assertTrue(sent.size > 1 && sent.all { it.encode().size < MAX_MESSAGE })
    }

    @Test
    fun `a device whose copy is not the beginning of the game gets the whole of it, and is told so`() {
        val counts = listOf(5, 0, -1).map { copy(4).copy(lines = it) }
        for ((guest, copy) in (counts + copy(3).copy(hash = "x")).withIndex()) {
            val whole = listOf(Send(guest, Welcome(id, 4, reign, apart = true)), Send(guest, Lines(0, lines)))
            assertEquals(whole, host.receive(guest, Hello(PROTOCOL, copy), now = 0))
        }
    }

    @Test
    fun `whose game went another way under an earlier host waits until it may be replaced`() {
        val mine = Reign(2, "m")
        val earlier = Reign(1, "z")
        val other = Hello(PROTOCOL, copy(4).copy(hash = "x"), earlier, at = listOf("10.0.0.2:47800"))
        val longer = other.copy(copy = Copy(id, 6, "x"))
        val parted = parted(1, Parting.Closed) + HostStep.Parted(earlier, other.at)
        val host = Host(id, mine, lines, ::hashOf, common = 3)
        assertEquals(parted, host.receive(1, other, now = 0))
        assertEquals(parted, host.receive(1, longer, now = 0))
        assertEquals(0, host.count)
        host.replace(earlier)
        val whole = listOf(Send(1, Welcome(id, 4, mine, apart = true)), Send(1, Lines(0, lines)))
        assertEquals(whole, host.receive(1, other, now = 0))
    }

    @Test
    fun `who has more than a new host that did nothing yet is let in and brings it`() {
        val host = Host(id, Reign(2, "m"), lines, ::hashOf, common = 4, commonWith = "z")
        val further = Hello(PROTOCOL, Copy(id, 6, hashOf(lines + "d" + "e")), Reign(1, "z"))
        assertEquals(Send(1, Welcome(id, 4, Reign(2, "m"), apart = true)), host.receive(1, further, now = 0).first())
        host.taken(1, listOf("d", "e"))
        assertEquals(6, host.common)
        host.saved(listOf("f"))
        assertEquals(6, host.common)
    }

    @Test
    fun `who has more than a new host, but of another's game than that followed, waits until somebody says so`() {
        val host = Host(id, Reign(3, "m"), lines, ::hashOf, common = 4, commonWith = "p")
        val more = lines + "d" + "e"
        val further = Hello(PROTOCOL, Copy(id, 6, hashOf(more)), Reign(1, "z"))
        val steps = parted(1, Parting.Closed) + HostStep.Parted(Reign(1, "z"), emptyList())
        assertEquals(steps, host.receive(1, further, now = 0))
        host.replace(Reign(1, "z"))
        host.receive(1, further, now = 0)
        assertTrue(host.knows(1))
        host.taken(1, listOf("d", "e"))
        assertEquals(4, host.common, "the one followed before may not have these")
    }

    @Test
    fun `who knows of a later host is not let in, and this one hears where that was`() {
        val host = Host(id, Reign(2, "m"), lines, ::hashOf)
        for (later in listOf(Reign(2, "n"), Reign(3, "a"))) {
            val steps = host.receive(1, Hello(PROTOCOL, copy(2), later, at = listOf("10.0.0.2:47800", "a b")), now = 0)
            assertEquals(parted(1, Parting.Outdated) + HostStep.Later(listOf("10.0.0.2:47800")), steps)
        }
        val unsound = Hello(PROTOCOL, copy(2), Reign(Int.MAX_VALUE, "n"))
        assertEquals(parted(1, Parting.Unreadable), host.receive(1, unsound, now = 0))
        for (earlier in listOf(Reign(2, "m"), Reign(2, "l"), Reign(1, "z"))) {
            host.gone(1)
            val steps = host.receive(1, Hello(PROTOCOL, copy(4), earlier), now = 0)
            assertEquals(listOf(Send(1, Welcome(id, 4, Reign(2, "m")))), steps)
        }
    }

    @Test
    fun `a reign of another game says nothing about this one`() {
        host.receive(1, Hello(PROTOCOL, Copy(GameId("two"), 9, "x"), Reign(9, "z")), now = 0)
        assertTrue(host.knows(1))
    }

    @Test
    fun `another protocol is turned away, and the host hears of it`() {
        assertEquals(parted(1, Parting.Protocol) + HostStep.Turned(9), host.receive(1, Hello(9), now = 0))
    }

    @Test
    fun `nothing but one hello opens a connection`() {
        for (message in listOf(Propose(1, 4, wish), AskTime(1), Topic("a", "b"), null)) {
            assertEquals(parted(1, Parting.Unreadable), host.receive(1, message, now = 0))
        }
        join(2)
        assertEquals(parted(2, Parting.Unreadable), join(2))
        assertEquals(0, host.count)
    }

    @Test
    fun `a proposal is saved once, and everybody gets the line before the answer`() {
        join(1)
        join(2)
        assertEquals(listOf(HostStep.Save(1, 7, wish)), host.receive(1, Propose(7, 4, wish), now = 0))
        val news = Lines(4, listOf("d"))
        assertEquals(listOf(Send(1, news), Send(2, news)), host.saved(listOf("d")))
        assertEquals(listOf(Send(1, Answer(7))), host.answer(1, 7, null))
        assertEquals(listOf(Send(2, Answer(1, Refusal.Stale))), host.receive(2, Propose(1, 4, wish), now = 0))
    }

    @Test
    fun `a proposal it cannot read is refused, and one of a game that never was ends the connection`() {
        join(1)
        val unread = host.receive(1, Propose(1, 4, Unreadable), now = 0)
        assertEquals(listOf(Send(1, Answer(1, Refusal.Unreadable))), unread)
        assertEquals(parted(1, Parting.Unreadable), host.receive(1, Propose(2, 5, wish), now = 0))
        join(2)
        assertEquals(parted(2, Parting.Unreadable), host.receive(2, Propose(2, -1, wish), now = 0))
    }

    @Test
    fun `a game that is as large as a guest accepts grows no further`() {
        val step = "x".repeat(1024 * 1024)
        for (full in listOf(List(200_000) { "a" }, List(32) { step })) {
            val host = Host(id, reign, full, ::hashOf)
            host.receive(1, Hello(PROTOCOL), now = 0)
            val refused = host.receive(1, Propose(1, full.size, wish), now = 0)
            assertEquals(listOf(Send(1, Answer(1, Refusal.NotSaved))), refused)
        }
    }

    @Test
    fun `it tells its time, knows no topic, and says goodbye to all`() {
        join(1)
        join(2)
        assertEquals(listOf(Send(1, Time(5, 99))), host.receive(1, AskTime(5), now = 99))
        assertEquals(emptyList(), host.receive(1, Topic("weather", "{}"), now = 0))
        host.gone(2)
        assertEquals(parted(1, Parting.Closed), host.stop())
        join(1)
        assertEquals(parted(1, Parting.Outdated), host.stop(outdated = true))
        assertEquals(emptyList(), host.saved(listOf("d")))
        assertEquals(emptyList(), host.answer(1, 1, null))
        join(3)
        // A topic, which an older app passes over, so that the goodbye still means to it what it did.
        assertEquals(listOf(Send(3, Topic("newCode", ""))) + parted(3, Parting.Closed), host.stop(newCode = true))
    }

    private fun rest(guest: Int, from: Int, vararg more: String, of: Int = from + more.size) =
        host.receive(guest, Rest(from, more.toList(), of), now = 0)

    @Test
    fun `lines it lacks are taken once all have come, and go to everybody`() {
        join(1)
        join(2)
        assertEquals(emptyList(), rest(1, 4, "d", of = 6))
        assertEquals(listOf(HostStep.Take(1, listOf("d", "e"))), rest(1, 5, "e", of = 6))
        val news = Lines(4, listOf("d", "e"))
        assertEquals(listOf(Send(1, news), Send(2, news)), host.saved(listOf("d", "e")))
        assertEquals(listOf(HostStep.Take(1, listOf("f"))), rest(1, 6, "f"))
        assertEquals(listOf(Send(1, Declined)), host.decline(1))
        assertEquals(parted(1, Parting.NotSaved), host.failed(1))
        assertEquals(emptyList(), host.failed(1) + host.decline(1))
    }

    @Test
    fun `of two that bring lines at once the second is asked only for what the first did not have`() {
        join(1)
        join(2)
        rest(2, 4, "d", of = 6)
        assertEquals(listOf(HostStep.Take(1, listOf("d"))), rest(1, 4, "d"))
        host.saved(listOf("d"))
        assertEquals(listOf(HostStep.Take(2, listOf("e"))), rest(2, 5, "e", of = 6))
        host.saved(listOf("e"))
        assertEquals(emptyList(), rest(1, 4, "d", "e"), "it has them all")
        assertEquals(emptyList(), rest(1, 4, "d", "x", "f"), "it went another way, which the lines have told")
    }

    @Test
    fun `lines that do not follow each other, or are none, end the connection`() {
        val broken = listOf(
            Rest(0, lines, 4),
            Rest(5, listOf("e"), 6),
            Rest(4, emptyList(), 5),
            Rest(4, listOf("d", "e"), 5),
            Rest(4, listOf("d"), Int.MAX_VALUE),
            Rest(4, listOf("d\ne"), 5),
        )
        for (rest in broken) {
            join(1)
            assertEquals(parted(1, Parting.Unreadable), host.receive(1, rest, now = 0))
        }
        for (second in listOf(Rest(4, listOf("d"), 7), Rest(5, listOf("e"), 8))) {
            join(1)
            rest(1, 4, "d", of = 7)
            assertEquals(parted(1, Parting.Unreadable), host.receive(1, second, now = 0))
        }
        assertEquals(parted(3, Parting.Unreadable), rest(3, 4, "d"), "before the hello")
    }

    @Test
    fun `lines that would make the game too large are declined`() {
        val step = "x".repeat(1024 * 1000)
        val host = Host(id, reign, List(32) { step }, ::hashOf)
        host.receive(1, Hello(PROTOCOL), now = 0)
        assertEquals(listOf(Send(1, Declined)), host.receive(1, Rest(32, listOf(step), 33), now = 0))
    }

    @Test
    fun `it passes on what is said of the battle, and tells it to whoever joins, behind the lines`() {
        join(1)
        assertEquals(listOf(HostStep.Battle(1, "{}")), host.receive(1, Topic("battle", "{}"), now = 0))
        assertEquals(emptyList(), host.battleFor(1), "nothing has come of it yet")
        val all = Topic("battle", "one")
        assertEquals(listOf(Send(1, all)), host.battle("one"))
        assertEquals(Send(2, all), join(2).last())
        assertEquals(listOf(Send(1, all)), host.battleFor(1))
        assertEquals(emptyList(), host.battleFor(7))
        assertEquals(parted(7, Parting.Unreadable), host.receive(7, all, now = 0))
    }

    private fun told(guest: Int, seats: String) = Send(guest, Topic("claims", seats))

    private fun claims(guest: Int, seats: String) = host.receive(guest, Topic("claims", seats), now = 0)

    @Test
    fun `each device is told who plays on the others`() {
        join(1)
        assertEquals(listOf(told(1, "0")), host.claim(setOf(ANNA)))
        assertEquals(emptyList(), host.claim(setOf(ANNA)))
        assertEquals(told(2, "0"), join(2).last())
        assertEquals(listOf(told(1, "0,1,2"), HostStep.Claimed(setOf(BEN, CLEO))), claims(2, "2,1"))
        assertEquals(emptyList(), claims(2, "1,2"))
        assertEquals(listOf(told(2, "0,1"), HostStep.Claimed(setOf(BEN, CLEO))), claims(1, "1"), "two for one seat")
        assertEquals(listOf(told(1, "0"), HostStep.Claimed(setOf(BEN))), host.gone(2))
        assertEquals(emptyList(), host.gone(2))
    }

    @Test
    fun `once it has stopped nobody's going is news`() {
        join(1)
        claims(1, "1")
        host.stop()
        assertEquals(emptyList(), host.gone(1))
    }

    @Test
    fun `a claim it cannot read changes nothing`() {
        join(1)
        claims(1, "1")
        for (body in listOf("8", "-1", "x", "1,", ",", "1;2", "99999999999", "0,".repeat(40) + "0")) {
            assertEquals(emptyList(), claims(1, body), body)
        }
        assertEquals(listOf(HostStep.Claimed(emptySet<SeatId>())), claims(1, ""))
    }

    @Test
    fun `whoever has not joined claims nothing`() {
        host.receive(7, Topic("claims", "1"), now = 0)
        assertEquals(listOf(Send(1, Welcome(id, 4, reign)), Send(1, Lines(0, lines))), join(1))
    }

    @Test
    fun `whoever joins hears whether the host shares battles`() {
        fun welcome(battles: Boolean) = Host(id, reign, lines, ::hashOf, battles = battles)
            .receive(1, Hello(PROTOCOL), now = 0).firstNotNullOf { (it as? HostStep.Send)?.message as? Welcome }
        assertEquals(listOf("battle"), welcome(battles = true).can)
        assertEquals(emptyList(), welcome(battles = false).can)
    }
}
