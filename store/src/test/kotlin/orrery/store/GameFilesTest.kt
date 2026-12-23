package orrery.store

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem
import orrery.game.GameId
import orrery.game.log.Act
import orrery.game.log.GameLog
import orrery.testkit.BEN
import orrery.testkit.game
import orrery.testkit.randomGame

class GameFilesTest {
    private val fileSystem = FakeFileSystem()
    private val files = GameFiles(fileSystem, "/games".toPath())
    private val id = GameId("one")
    private val path = "/games/one.jsonl".toPath()

    private val play = game(seats = 3) {
        endTurn()
        points(BEN, 1)
        undo()
        redo()
    }

    private fun save() {
        files.create(id, play.log.records.first() as Act)
        play.log.records.drop(1).forEach { files.append(id, it) }
    }

    private fun append(text: String) = fileSystem.appendingSink(path).use { sink ->
        okio.Buffer().writeUtf8(text).let { sink.write(it, it.size) }
    }

    @Test
    fun `a saved game is read back whole`() {
        save()
        assertEquals(SavedGame(id, play.log, torn = false, unreadableLine = null), files.load(id))
        assertEquals(listOf(id), files.ids())
    }

    @Test
    fun `any game is read back equal`() = repeat(50) { seed ->
        val log = randomGame(seed).log
        val id = GameId("random-$seed")
        files.create(id, log.records.first() as Act)
        log.records.drop(1).forEach { files.append(id, it) }
        assertEquals(SavedGame(id, log, torn = false, unreadableLine = null), files.load(id))
    }

    @Test
    fun `the format on disk`() {
        save()
        val lines = fileSystem.read(path) { readUtf8() }.lines()
        assertEquals("""{"schema":1,"gameId":"one"}""", lines[0])
        assertEquals("""{"t":"act","at":1001000,"events":[{"t":"turnEnded","seat":0}]}""", lines[2])
        assertEquals(
            """{"t":"act","at":1002000,"events":[{"t":"vpGranted","grant":1,"seat":1,"source":{"t":"manual"},"points":1}]}""",
            lines[3],
        )
        assertEquals("""{"t":"undo","at":1003000}""", lines[4])
        assertEquals("""{"t":"redo","at":1004000}""", lines[5])
    }

    @Test
    fun `a torn last line is dropped, and the next record takes its place`() {
        save()
        append("""{"t":"act","at":10""")
        val saved = files.load(id)
        assertTrue(saved.torn)
        assertFalse(saved.readOnly)
        assertEquals(play.log, saved.log)

        play.pass()
        files.append(id, play.log.records.last())
        assertEquals(SavedGame(id, play.log, torn = false, unreadableLine = null), files.load(id))
    }

    @Test
    fun `a line from a newer app opens the game read-only up to it`() {
        save()
        append(
            """{"t":"act","at":1,"events":[{"t":"wormholeOpened","seat":1}]}""" + "\n" + """{"t":"undo","at":2}""" +
                "\n",
        )
        val saved = files.load(id)
        assertEquals(7, saved.unreadableLine)
        assertTrue(saved.readOnly)
        assertEquals(play.log, saved.log)
    }

    @Test
    fun `a file without a header this app knows is unreadable, not fatal`() {
        fileSystem.createDirectories("/games".toPath())
        for (text in listOf("", "{\"sch", "junk\n", "{\"schema\":2,\"gameId\":\"one\"}\n")) {
            fileSystem.write(path) { writeUtf8(text) }
            assertEquals(1, files.load(id).unreadableLine, text)
            assertEquals(GameLog(), files.load(id).log)
        }
    }

    @Test
    fun `ids sort by age and differ within a millisecond`() {
        val random = Random(1)
        val ids = listOf(1L, 1L, 1_800_000_000_000L).map { newGameId(it, random).value }
        assertEquals(3, ids.toSet().size)
        assertEquals(ids[2], ids.max())
    }

    @Test
    fun `no games yet`() {
        assertEquals(emptyList(), files.ids())
    }
}
