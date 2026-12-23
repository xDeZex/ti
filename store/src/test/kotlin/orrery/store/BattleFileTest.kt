package orrery.store

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import okio.IOException
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem
import orrery.testkit.FlakyFileSystem

class BattleFileTest {
    private val disk = FakeFileSystem()
    private val fileSystem = FlakyFileSystem(disk)
    private val path = "/data/battle.json".toPath()
    private val file = BattleFile(fileSystem, path)

    @Test
    fun `without a file there is no battle, and clearing it is no fault`() {
        assertNull(file.read())
        file.clear()
        assertNull(file.read())
    }

    @Test
    fun `the battle written last is read back, and nothing else is left lying`() {
        file.write("the first, which is longer")
        file.write("the second")
        assertEquals("the second", file.read())
        assertEquals(listOf(path), disk.list("/data".toPath()))
    }

    @Test
    fun `a cleared battle is gone`() {
        file.write("a battle")
        file.clear()
        assertNull(file.read())
        assertEquals(emptyList(), disk.list("/data".toPath()))
    }

    @Test
    fun `a write that fails half way leaves the battle before it, and the next one succeeds`() {
        file.write("the first")
        fileSystem.failNextWrite = true
        assertFailsWith<IOException> { file.write("the second") }
        assertEquals("the first", file.read())

        fileSystem.failingFlushes = 1
        assertFailsWith<IOException> { file.write("the second") }
        assertEquals("the first", file.read())

        file.write("the second")
        assertEquals("the second", file.read())
    }

    @Test
    fun `a file that cannot be read gives no battle`() {
        disk.createDirectories(path)
        assertNull(file.read())
    }
}
