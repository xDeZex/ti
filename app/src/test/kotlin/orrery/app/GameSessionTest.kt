package orrery.app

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
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.CATALOG
import orrery.testkit.FakeClock
import orrery.testkit.FlakyFileSystem
import orrery.testkit.game

class GameSessionTest {
    private val fileSystem = FakeFileSystem()
    private val files = GameFiles(fileSystem, "/games".toPath())
    private val session = GameSession(files, FakeClock(5), CATALOG)
    private val id = GameId("one")
    private val state get() = assertNotNull(session.state.value)

    private fun create() = session.create(id, game(seats = 3).log.liveActs.first().events)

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
