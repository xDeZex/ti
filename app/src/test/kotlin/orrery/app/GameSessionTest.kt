package orrery.app

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem
import orrery.game.GameId
import orrery.game.clock.pauseClock
import orrery.game.clock.resumeClock
import orrery.game.event.GameCreated
import orrery.game.event.RulesetEdited
import orrery.game.event.TurnEnded
import orrery.game.log.Command
import orrery.game.log.Undo
import orrery.game.log.fold
import orrery.game.round.activeSeat
import orrery.game.round.endTurn
import orrery.game.round.nextRound
import orrery.game.round.pass
import orrery.game.score.adjustPoints
import orrery.game.score.points
import orrery.store.GameFiles
import orrery.sync.BringBack
import orrery.sync.Do
import orrery.sync.TakeBack
import orrery.sync.Unreadable
import orrery.testkit.ANNA
import orrery.testkit.BASE_GAME
import orrery.testkit.BEN
import orrery.testkit.CATALOG
import orrery.testkit.CLEO
import orrery.testkit.FakeClock
import orrery.testkit.FlakyFileSystem
import orrery.testkit.SOAK
import orrery.testkit.game
import orrery.testkit.randomCommand

class GameSessionTest {
    private val fileSystem = FakeFileSystem()
    private val files = GameFiles(fileSystem, "/games".toPath())
    private val session = GameSession(files, FakeClock(5), CATALOG)
    private val id = GameId("one")
    private val state get() = assertNotNull(session.state.value)

    private fun create() = session.create(id, game(seats = 3).log.liveActs.first().events)

    /** What the session keeps as it goes is what another reads from the file, the words on the buttons included. */
    @Test
    fun `a long random game is shown as it is read back`() = (1..if (SOAK) 5 else 1).forEach { seed ->
        val random = Random(seed)
        val clock = FakeClock(5)
        val session = GameSession(files, clock, CATALOG)
        val id = GameId("random-$seed")
        session.create(id, game(seats = 8).log.liveActs.first().events)
        repeat(if (SOAK) 3_000 else 400) { tap ->
            clock.time += random.nextInt(1, 20_000)
            when (random.nextInt(12)) {
                0 -> session.undo()
                1 -> session.undo(random.nextInt(2, 20))
                2, 3 -> session.redo()
                else -> session.perform(randomCommand(random))
            }
            if (tap % 100 == 99) {
                val shown = assertNotNull(session.state.value)
                val reader = GameSession(files, clock, CATALOG).also { it.open(id) }
                val read = assertNotNull(reader.state.value)
                val where = "seed $seed, tap $tap"
                assertEquals(read.log, shown.log, where)
                assertEquals(read.game, shown.game, where)
                assertEquals(read.undo to read.redo, shown.undo to shown.redo, where)
            }
        }
    }

    @Test
    fun `the state always equals the folded file`() {
        create()
        session.perform { listOf(TurnEnded(ANNA)) }
        session.perform { listOf(TurnEnded(BEN)) }
        session.undo()
        assertEquals(BEN, state.game.activeSeat())
        assertEquals("Anna ended turn", state.undo)
        assertEquals("Ben ended turn", state.redo)
        assertEquals(state.log, files.load(id).log)
        assertEquals(fold(CATALOG, state.log.liveActs), state.game)
    }

    @Test
    fun `pausing after an undo leaves the redo there`() {
        create()
        session.perform { endTurn() }
        session.undo()
        session.perform { pauseClock() }
        assertEquals("Anna ended turn", state.redo)
        session.redo()
        assertEquals(BEN, state.game.activeSeat())
    }

    @Test
    fun `undo takes a finished pause along with the last act`() {
        create()
        session.perform { endTurn() }
        session.perform { pauseClock() }
        assertEquals("Paused", state.undo)
        session.perform { resumeClock() }
        assertEquals("Anna ended turn", state.undo)
        session.undo()
        assertEquals(ANNA, state.game.activeSeat())
        assertNull(state.undo)
        assertEquals("Anna ended turn", state.redo)
        session.redo()
        assertEquals(BEN, state.game.activeSeat())
        assertNull(state.redo)
        assertEquals("Anna ended turn", state.undo)
    }

    @Test
    fun `a tap that does nothing leaves no record`() {
        create()
        session.perform { emptyList() }
        session.undo()
        session.redo()
        assertEquals(1, files.load(id).log.records.size)
    }

    @Test
    fun `what cannot be saved is not shown`() {
        create()
        fileSystem.delete("/games/one.jsonl".toPath())
        session.perform { listOf(TurnEnded(ANNA)) }
        assertEquals(ANNA, state.game.activeSeat())
        assertNotNull(state.problem)
    }

    private val flaky = FlakyFileSystem(fileSystem)
    private val flakySession = GameSession(GameFiles(flaky, "/games".toPath()), FakeClock(5), CATALOG)
    private val shown get() = assertNotNull(flakySession.state.value)

    @Test
    fun `after a failed flush the file holds what is shown, and the next tap works`() {
        flakySession.create(id, game(seats = 3).log.liveActs.first().events)
        flaky.failingFlushes = 1
        flakySession.perform { listOf(TurnEnded(ANNA)) }
        assertEquals(ANNA, shown.game.activeSeat())
        assertEquals(shown.log, files.load(id).log)
        assertNotNull(shown.problem)

        flakySession.perform { listOf(TurnEnded(ANNA)) }
        assertEquals(BEN, shown.game.activeSeat())
        assertEquals(shown.log, files.load(id).log)
        assertNull(shown.problem)
    }

    @Test
    fun `when a failed record cannot be taken out the game is read-only until it is opened again`() {
        flakySession.create(id, game(seats = 3).log.liveActs.first().events)
        flaky.failingFlushes = 1
        flaky.failResizes = true
        flakySession.perform { listOf(TurnEnded(ANNA)) }
        assertTrue(shown.readOnly)
        assertNotNull(shown.problem)
        flakySession.perform { listOf(TurnEnded(ANNA)) }
        assertEquals(1, shown.log.records.size)
        assertEquals(2, files.load(id).log.records.size)

        flaky.failResizes = false
        flakySession.open(id)
        assertFalse(shown.readOnly)
        assertEquals(files.load(id).log, shown.log)
        assertEquals(BEN, shown.game.activeSeat())
    }

    @Test
    fun `a game with an unknown line is shown but not changed`() {
        create()
        fileSystem.appendingSink("/games/one.jsonl".toPath()).use { sink ->
            okio.Buffer().writeUtf8("{\"t\":\"later\"}\n").let { sink.write(it, it.size) }
        }
        session.open(id)
        session.perform { listOf(TurnEnded(ANNA)) }
        assertEquals(ANNA, state.game.activeSeat())
        assertEquals(true, state.readOnly)
    }

    @Test
    fun `a double tap ends one turn, passes once and starts one round`() {
        create()
        val end: Command = { endTurn(ANNA) }
        session.perform(end)
        session.perform(end)
        assertEquals(2, state.log.liveActs.size)
        val benPasses: Command = { pass(BEN) }
        session.perform(benPasses)
        session.perform(benPasses)
        assertEquals(3, state.log.liveActs.size)
        repeat(2) { session.perform { pass() } }
        val next: Command = { nextRound() }
        session.perform(next)
        session.perform(next)
        assertEquals(6, state.log.liveActs.size)
        assertEquals(2, state.game.round.number)
    }

    @Test
    fun `two quick plus taps give two points`() {
        create()
        val plus: Command = { adjustPoints(BEN, 1) }
        session.perform(plus)
        session.perform(plus)
        assertEquals(2, state.game.points(BEN))
    }

    @Test
    fun `an undo or redo meant for a game that has moved on does nothing but say so`() {
        create()
        session.perform { endTurn() }
        val drawn = state.log.records.size
        session.perform { endTurn() }
        session.undo(seen = drawn)
        assertEquals(3, state.log.records.size)
        assertNotNull(state.problem)
        session.undo(seen = state.log.records.size)
        assertEquals(BEN, state.game.activeSeat())
        assertNull(state.problem)
        session.redo(seen = drawn)
        assertEquals(BEN, state.game.activeSeat())
        session.redo(seen = state.log.records.size)
        assertEquals(CLEO, state.game.activeSeat())
    }

    @Test
    fun `lines of another device are kept as they are, and shown up to one that cannot be read`() {
        create()
        val known = """{"t":"act","at":7,"events":[{"t":"turnEnded","seat":0}]}"""
        session.receive(listOf(known, """{"t":"later"}""", known))
        assertEquals(BEN, state.game.activeSeat())
        assertTrue(state.readOnly)
        assertTrue("Line 4" in assertNotNull(state.problem))
        assertEquals(listOf(known, """{"t":"later"}""", known), files.lines(id).takeLast(3))
        assertEquals(4, files.load(id).unreadableLine)
    }

    @Test
    fun `a wish of another device is saved like a tap, and one that makes no sense is not`() {
        create()
        assertTrue(session.take(Do(listOf(TurnEnded(ANNA)))))
        assertEquals(BEN, state.game.activeSeat())
        val endless = BASE_GAME.copy(vpTarget = Int.MAX_VALUE)
        val nonsense = listOf(
            Do(emptyList()),
            Do(listOf(RulesetEdited(endless))),
            Do(listOf(TurnEnded(BEN), GameCreated(emptyList(), endless, ANNA))),
            TakeBack(0),
            TakeBack(-1),
            TakeBack(2),
            BringBack,
            Unreadable,
        )
        nonsense.forEach { assertFalse(session.take(it), "$it") }
        assertEquals(2, files.load(id).log.records.size)
        assertTrue(session.take(TakeBack(1)))
        assertTrue(session.take(BringBack))
        assertEquals(BEN, state.game.activeSeat())
        assertEquals(state.log, files.load(id).log)
    }

    @Test
    fun `lines another device has beyond this one are kept to what a tap is kept to`() {
        create()
        val ended = """{"t":"act","at":7,"events":[{"t":"turnEnded","seat":0}]}"""
        val nonsense = listOf(
            ended.replace(""""at":7""", """"at":-7"""),
            ended.replace(""""at":7""", """"at":${2 * 60 * 60_000}"""),
            """{"t":"act","at":7,"events":[]}""",
        )
        nonsense.forEach { assertEquals(Taken.Unreadable, session.take(listOf(ended, it)), it) }
        assertEquals(1, files.load(id).log.records.size)
        assertEquals(Taken.Saved, session.take(listOf(ended)))
        assertEquals(BEN, state.game.activeSeat())
    }

    @Test
    fun `a missing game does not open`() {
        assertFalse(session.open(GameId("gone")))
        assertNull(session.state.value)
    }

    @Test
    fun `a rewind is one record, of the acts there are to withdraw`() {
        create()
        session.perform { endTurn() }
        session.perform { pass() }
        session.undo(0)
        session.undo(-3)
        assertEquals(3, files.load(id).log.records.size)
        session.undo(9)
        assertEquals(Undo(5, acts = 2), files.load(id).log.records.last())
        assertEquals(4, files.load(id).log.records.size)
        assertEquals(ANNA, state.game.activeSeat())
        assertEquals("Anna ended turn", state.redo)
        assertNull(state.undo)
        session.undo(9)
        assertEquals(4, files.load(id).log.records.size)
        assertEquals(state.log, files.load(id).log)
    }

    @Test
    fun `a rewind that cannot be saved withdraws nothing`() {
        create()
        session.perform { endTurn() }
        session.perform { endTurn() }
        val before = state.game
        fileSystem.delete("/games/one.jsonl".toPath())
        session.undo(2)
        assertEquals(before, state.game)
        assertNotNull(state.problem)
    }
}
