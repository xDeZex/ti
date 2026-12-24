package orrery.store

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import okio.IOException
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem
import orrery.game.GameId
import orrery.game.SeatId

class MembershipFileTest {
    private val fileSystem = FakeFileSystem()
    private val path = "/data/sharing.json".toPath()
    private val file = MembershipFile(fileSystem, path)
    private val one = GameId("one")
    private val two = GameId("two")
    private val follows =
        Membership(Role.Follows, "K7QM-2XRP", 1, "ab12", offset = -90_000, listOf("192.168.1.20:47800"))

    /** A new process. */
    private fun reopened() = MembershipFile(fileSystem, path)

    private fun damage(text: String) = fileSystem.write(path) { writeUtf8(text) }

    @Test
    fun `without a file every game is this device's own, and nothing is written for one that is not shared`() {
        assertEquals(Membership(), file.of(one))
        file.started(one)
        file.trashed(one)
        file.restored(one)
        assertFalse(fileSystem.exists(path))
    }

    @Test
    fun `what is put is there for the next process, each game for itself`() {
        file.put(one, follows)
        file.put(two, Membership(Role.Hosts, "0000-0000", 1, "cd34", port = 47801))
        assertEquals(follows, reopened().of(one))
        assertEquals(Role.Hosts, reopened().of(two).role)
        assertEquals(listOf(path), fileSystem.list("/data".toPath()))
    }

    @Test
    fun `the words in the file are permanent`() {
        file.put(one, follows)
        assertEquals(
            """{"games":{"one":{"role":"follows","code":"K7QM-2XRP","term":1,"host":"ab12","offset":-90000,""" +
                """"addresses":["192.168.1.20:47800"]}}}""",
            fileSystem.read(path) { readUtf8() },
        )
    }

    @Test
    fun `a deleted game has no role until it is brought back`() {
        file.put(one, follows)
        file.trashed(one)
        assertEquals(Membership(), reopened().of(one))
        reopened().restored(one)
        assertEquals(follows, reopened().of(one))
    }

    @Test
    fun `after a damaged file no game is taken for this device's own until somebody says so`() {
        file.put(one, follows)
        for (text in listOf("", "{\"games\":{\"one\"", "{\"games\":{\"one\":{\"role\":\"reigns\"}}}")) {
            damage(text)
            assertEquals(Role.Unknown, file.of(one).role, text)
            file.put(two, Membership())
            assertEquals(Role.None, reopened().of(two).role, text)
            assertEquals(Role.Unknown, reopened().of(one).role, text)
        }
        file.started(one)
        assertEquals(Role.None, reopened().of(one).role)
    }

    @Test
    fun `a disk that takes nothing is said so`() {
        file.put(one, follows)
        fileSystem.createDirectories("/data/sharing.json.tmp/in the way".toPath())
        assertFailsWith<IOException> { file.put(one, Membership()) }
        assertEquals(follows, file.of(one))
    }

    @Test
    fun `whose players play here is kept, and nobody is not the same as not asked`() {
        file.put(one, follows.copy(claims = listOf(SeatId(1), SeatId(2))))
        file.put(two, follows.copy(claims = emptyList()))
        assertEquals(listOf(SeatId(1), SeatId(2)), reopened().of(one).claims)
        assertEquals(emptyList(), reopened().of(two).claims)
        assertEquals(true, """"claims":[1,2]""" in fileSystem.read(path) { readUtf8() })
        reopened().trashed(one)
        reopened().restored(one)
        assertEquals(listOf(SeatId(1), SeatId(2)), reopened().of(one).claims)
    }
}
