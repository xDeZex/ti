package orrery.store

import com.sun.management.ThreadMXBean
import java.lang.management.ManagementFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem
import orrery.game.GameId

/** Counts bytes allocated, not time: copying the whole file once per line shows on any machine. */
class GameReadCostTest {
    private val fileSystem = FakeFileSystem()
    private val directory = "/games".toPath()
    private val files = GameFiles(fileSystem, directory)

    @Test
    fun `reading the lines of a long game does not copy the file once per line`() {
        val acts = 4_000
        val text = "{\"schema\":1,\"gameId\":\"long\"}\n" +
            "{\"t\":\"act\",\"at\":1900000000000,\"events\":[{\"t\":\"clockPaused\"}]}\n".repeat(acts)
        fileSystem.createDirectories(directory)
        fileSystem.write(directory / "long.jsonl") { writeUtf8(text) }
        val threads = ManagementFactory.getThreadMXBean() as ThreadMXBean
        val before = threads.currentThreadAllocatedBytes
        val lines = files.lines(GameId("long"))
        val allocated = threads.currentThreadAllocatedBytes - before
        assertEquals(acts + 1, lines.size)
        assertTrue(allocated < 100L * text.length, "${allocated / 1_000_000} MB for a file of ${text.length} bytes")
    }
}
