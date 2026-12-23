package orrery.app

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem
import orrery.game.GameId
import orrery.game.event.TurnEnded
import orrery.game.log.fold
import orrery.game.round.activeSeat
import orrery.store.GameFiles
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.CATALOG
import orrery.testkit.FakeClock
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
        session.perform(listOf(TurnEnded(ANNA)))
        session.perform(listOf(TurnEnded(BEN)))
        session.undo()
        assertEquals(BEN, state.game.activeSeat())
        assertEquals("Anna ended turn", state.undo)
        assertEquals("Ben ended turn", state.redo)
        assertEquals(state.log, files.load(id).log)
        assertEquals(fold(CATALOG, state.log.liveActs), state.game)
    }

    @Test
    fun `a tap that does nothing leaves no record`() {
        create()
        session.perform(emptyList())
        session.undo()
        session.redo()
        assertEquals(1, files.load(id).log.records.size)
    }

    @Test
    fun `what cannot be saved is not shown`() {
        create()
        fileSystem.delete("/games/one.jsonl".toPath())
        session.perform(listOf(TurnEnded(ANNA)))
        assertEquals(ANNA, state.game.activeSeat())
        assertNotNull(state.problem)
    }

    @Test
    fun `a game with an unknown line is shown but not changed`() {
        create()
        fileSystem.appendingSink("/games/one.jsonl".toPath()).use { sink ->
            okio.Buffer().writeUtf8("{\"t\":\"later\"}\n").let { sink.write(it, it.size) }
        }
        session.open(id)
        session.perform(listOf(TurnEnded(ANNA)))
        assertEquals(ANNA, state.game.activeSeat())
        assertEquals(true, state.readOnly)
    }

    @Test
    fun `a missing game does not open`() {
        assertFalse(session.open(GameId("gone")))
        assertNull(session.state.value)
    }
}
