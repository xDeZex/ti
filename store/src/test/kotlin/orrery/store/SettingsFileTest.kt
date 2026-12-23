package orrery.store

import kotlin.test.Test
import kotlin.test.assertEquals
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem

class SettingsFileTest {
    private val fileSystem = FakeFileSystem()
    private val path = "/data/settings.json".toPath()
    private val file = SettingsFile(fileSystem, path)

    @Test
    fun `without a file the defaults apply`() {
        assertEquals(Settings(), file.read())
    }

    @Test
    fun `what was written is read back`() {
        file.write(Settings(lastUpdateCheck = 1))
        file.write(Settings(lastUpdateCheck = 42))
        assertEquals(Settings(lastUpdateCheck = 42), file.read())
        assertEquals(listOf(path), fileSystem.list("/data".toPath()))
    }

    @Test
    fun `a theme this app does not know loses none of the other settings`() {
        fileSystem.createDirectories("/data".toPath())
        fileSystem.write(path) { writeUtf8("{\"lastUpdateCheck\":42,\"theme\":\"sepia\"}") }
        assertEquals(Settings(lastUpdateCheck = 42, theme = Theme.Night), file.read())
    }

    @Test
    fun `the theme is saved by name`() {
        file.write(Settings(theme = Theme.Day))
        assertEquals("{\"theme\":\"day\"}", fileSystem.read(path) { readUtf8() })
    }

    @Test
    fun `a damaged file falls back to the defaults`() {
        fileSystem.createDirectories("/data".toPath())
        fileSystem.write(path) { writeUtf8("{\"lastUpd") }
        assertEquals(Settings(), file.read())
    }

    @Test
    fun `a file that cannot be read falls back to the defaults`() {
        fileSystem.createDirectories(path)
        assertEquals(Settings(), file.read())
    }

    @Test
    fun `a change that cannot be saved is dropped, not thrown`() {
        fileSystem.createDirectories(path)
        file.update { it.copy(lastUpdateCheck = 1) }
        assertEquals(Settings(), file.read())
    }
}
