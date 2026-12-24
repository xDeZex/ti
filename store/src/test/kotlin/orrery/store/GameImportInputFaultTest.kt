package orrery.store

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTime
import okio.Buffer
import okio.ByteString.Companion.encodeUtf8
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem
import orrery.game.GameId
import orrery.testkit.game

class GameImportInputFaultTest {
    private val files = GameFiles(FakeFileSystem(), "/games".toPath())
    private val id = GameId("one")

    /** The export of a three seat game: a header and its first act. */
    private fun export(): String {
        val source = GameFiles(FakeFileSystem(), "/games".toPath())
        source.save(id, game(seats = 3).log)
        return Buffer().also { source.export(listOf(id), it) }.readUtf8()
    }

    /** A line no Orrery wrote: an object without its type first, holding deeply nested arrays. */
    private val bomb = "{\"x\":" + "[".repeat(200_000) + "]".repeat(200_000) + "}\n"

    @Test
    fun `a deeply nested line makes its line unreadable, not the reader overflow`() {
        val export = export()
        files.import(Buffer().writeUtf8(export + bomb))
        assertEquals(export.count { it == '\n' } + 1, files.load(id).unreadableLine)
    }

    @Test
    fun `a longer second copy of a game in one file is not silently dropped`() {
        val short = export()
        val long = short + "{\"t\":\"act\",\"at\":1900000000000,\"events\":[{\"t\":\"clockPaused\"}]}\n"
        files.import(Buffer().writeUtf8(short + long))
        assertEquals(long.count { it == '\n' } - 1, files.load(id).log.records.size)
    }

    private fun cutOff(text: String) = assertFailsWith<PartialImportException> {
        files.import(Buffer().writeUtf8(text))
    }

    @Test
    fun `a file cut off inside a record keeps the whole records and says so`() {
        val whole = export()
        val e = cutOff(whole + "{\"t\":\"act\",\"at\":19000")
        assertEquals(listOf(id), e.imported.added)
        assertEquals(1, files.load(id).log.records.size)
        assertTrue("cut off" in e.message.orEmpty(), e.message)
    }

    @Test
    fun `a game cut off inside its first record is not added`() {
        val e = cutOff(export().dropLast(5))
        assertEquals(emptyList(), e.imported.added)
        assertEquals(1, e.wanted)
        assertEquals(emptyList(), files.ids())
    }

    @Test
    fun `the games before the one a file is cut off in are added`() {
        val first = export()
        val e = cutOff(first + "{\"schema\":1,\"gameId\":\"two\"}\n{\"t\":\"act\"")
        assertEquals(listOf(id), e.imported.added)
        assertEquals(2, e.wanted)
        assertEquals(listOf(id), files.ids())
    }

    @Test
    fun `an imported game of many undone acts loads in reasonable time`() {
        val acts = 100_000
        val export = export() +
            "{\"t\":\"act\",\"at\":1900000000000,\"events\":[]}\n".repeat(acts) +
            "{\"t\":\"undo\",\"at\":1900000000000}\n".repeat(acts)
        // Parsed from memory: the fake file system's own cost for a large file would drown what is measured.
        val copy = export.encodeUtf8()
        val took = measureTime { files.readCopy(id, copy) }
        assertTrue(took < 30.seconds, "${export.length / 1_000_000} MB took $took to load")
    }
}
