package orrery.store

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import okio.Buffer
import okio.ByteString
import okio.ByteString.Companion.encodeUtf8
import okio.IOException
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem
import orrery.game.GameId
import orrery.game.GrantId
import orrery.game.event.VpGranted
import orrery.game.log.Act
import orrery.game.log.GameLog
import orrery.game.log.Redo
import orrery.game.log.Undo
import orrery.game.log.plus
import orrery.game.log.setEliminated
import orrery.game.score.VpSource
import orrery.testkit.BEN
import orrery.testkit.CLEO
import orrery.testkit.FlakyFileSystem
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

    private fun save() = files.save(id, play.log)

    private fun append(text: String) = fileSystem.appendingSink(path).use { sink ->
        Buffer().writeUtf8(text).let { sink.write(it, it.size) }
    }

    @Test
    fun `a saved game is read back whole`() {
        save()
        assertEquals(SavedGame(id, play.log, torn = false, unreadableLine = null), files.load(id))
        assertEquals(listOf(id), files.ids())
    }

    @Test
    fun `a copy made of the lines is the same file, whole or piece by piece`() {
        save()
        append("""{"t":"later","of":"a newer app"}""" + "\n")
        append("torn")
        val lines = files.lines(id)
        assertEquals(play.log.records.size + 2, lines.size)
        val whole = fileSystem.read(path) { readByteString() }.let { it.substring(0, it.size - "torn".length) }

        val other = GameFiles(fileSystem, "/other".toPath())
        other.create(id, lines.take(2))
        other.append(id, lines.drop(2))
        assertEquals(whole, fileSystem.read("/other/one.jsonl".toPath()) { readByteString() })
        assertEquals(hashOf(lines), hashOf(other.lines(id)))
        assertNotEquals(hashOf(lines), hashOf(lines.dropLast(1)))
        assertEquals(files.load(id).unreadableLine, other.load(id).unreadableLine)
    }

    @Test
    fun `the line of an append is the one in the file`() {
        save()
        assertEquals(files.append(id, Undo(5)), files.lines(id).last())
        assertEquals(Undo(5), readRecord(files.lines(id).last()))
        assertNull(readRecord("""{"t":"later"}"""))
    }

    @Test
    fun `lines from another device make a game only under a sound id, with its own header, and where there is none`() {
        save()
        val lines = files.lines(id)
        assertFailsWith<IOException> { files.lines(GameId("../settings")) }
        assertFailsWith<IOException> { files.create(GameId("../settings"), lines) }
        assertFailsWith<IOException> { files.create(GameId("two"), lines) }
        assertFailsWith<IOException> { files.create(id, lines) }
        assertFailsWith<IOException> { files.create(GameId("two"), listOf("""{"schema":1,"gameId":"two"}""")) }
        assertFailsWith<IOException> {
            files.create(GameId("two"), listOf("""{"schema":2,"gameId":"two"}""") + lines.drop(1))
        }
        assertEquals(emptyList(), files.lines(GameId("two")))
        assertEquals(listOf(id), files.ids())
        assertEquals(lines, files.lines(id))
    }

    @Test
    fun `any game is read back equal`() = repeat(50) { seed ->
        val log = randomGame(seed).log
        val id = GameId("random-$seed")
        files.save(id, log)
        assertEquals(SavedGame(id, log, torn = false, unreadableLine = null), files.load(id))
    }

    @Test
    fun `a file cut at any byte loads what was whole, and the next record follows it`() {
        val log = randomGame(seed = 7, steps = 40).log
        val id = GameId("cut")
        files.save(id, log)
        val file = "/games/cut.jsonl".toPath()
        val whole = fileSystem.read(file) { readByteString() }
        val ends = (0 until whole.size).filter { whole[it] == '\n'.code.toByte() }.map { it + 1 }
        // Without the header and the first act there is no game.
        for (cut in ends[1]..whole.size) {
            fileSystem.write(file) { write(whole.substring(0, cut)) }
            val kept = log.records.take(ends.count { it <= cut } - 1)
            val saved = files.load(id)
            assertEquals(kept, saved.log.records, "cut at $cut")
            assertEquals(cut !in ends, saved.torn, "cut at $cut")
            assertFalse(saved.readOnly, "cut at $cut")
            files.append(id, Redo(0))
            assertEquals(SavedGame(id, GameLog(kept + Redo(0)), torn = false, unreadableLine = null), files.load(id))
        }
    }

    @Test
    fun `an elimination on disk`() {
        play.act { setEliminated(CLEO, true) }
        save()
        val line = fileSystem.read(path) { readUtf8() }.lines().dropLast(1).last()
        assertEquals(
            """{"t":"act","at":1005000,"events":[{"t":"eliminatedSet","seat":2,"eliminated":true}]}""",
            line,
        )
        assertEquals(SavedGame(id, play.log, torn = false, unreadableLine = null), files.load(id))
    }

    @Test
    fun `the format on disk`() {
        save()
        val lines = fileSystem.read(path) { readUtf8() }.lines()
        assertEquals("""{"schema":1,"gameId":"one"}""", lines[0])
        assertEquals("""{"t":"act","at":1001000,"events":[{"t":"turnEnded","seat":0}]}""", lines[2])
        assertEquals(
            """{"t":"act","at":1002000,"events":[{"t":"vpGranted","grant":1,"seat":1,"source":{"t":"manual"},"points":1,"capped":true}]}""",
            lines[3],
        )
        assertEquals("""{"t":"undo","at":1003000}""", lines[4])
        assertEquals("""{"t":"redo","at":1004000}""", lines[5])
    }

    @Test
    fun `a grant from before scores were capped is read and written as it was`() {
        save()
        val grant = """{"t":"vpGranted","grant":2,"seat":1,"source":{"t":"manual"},"points":13}"""
        val line = """{"t":"act","at":1005000,"events":[$grant]}"""
        append(line + "\n")
        val act = files.load(id).log.records.last() as Act
        assertEquals(listOf(VpGranted(GrantId(2), BEN, VpSource.Manual(), 13, capped = false)), act.events)
        files.append(id, act)
        assertEquals(listOf(line, line), fileSystem.read(path) { readUtf8() }.trimEnd().lines().takeLast(2))
    }

    @Test
    fun `a rewind is one line that carries its count`() {
        play.undo(2)
        save()
        val lines = fileSystem.read(path) { readUtf8() }.trimEnd().lines()
        assertEquals("""{"t":"undo","at":1005000,"acts":2}""", lines.last())
        assertEquals(play.log, files.load(id).log)
        assertEquals(1, files.load(id).log.liveActs.size)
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

    private val flaky = FlakyFileSystem(fileSystem)
    private val flakyFiles = GameFiles(flaky, "/games".toPath())

    /** Saves the game, then fails to add one more record, under the fault that [break_] switches on. */
    private fun assertNotAdded(break_: FlakyFileSystem.() -> Unit) {
        save()
        val before = files.load(id)
        flaky.break_()
        assertFailsWith<IOException> { flakyFiles.append(id, Undo(1)) }
        assertEquals(before, files.load(id))
        flakyFiles.append(id, Undo(2))
        assertEquals(before.log + Undo(2), files.load(id).log)
    }

    @Test
    fun `a record that could not be flushed is taken out again`() = assertNotAdded { failingFlushes = 1 }

    @Test
    fun `a half written record is taken out again`() = assertNotAdded { failNextWrite = true }

    @Test
    fun `when a failed record cannot be taken out that is told apart`() {
        save()
        flaky.failingFlushes = 1
        flaky.failResizes = true
        assertFailsWith<UncertainAppendException> { flakyFiles.append(id, Undo(1)) }
    }

    @Test
    fun `a record flushed to the disk is saved even when closing the file then fails`() {
        save()
        flaky.failCloses = true
        flakyFiles.append(id, Undo(1))
        assertEquals(play.log + Undo(1), files.load(id).log)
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
    fun `a field this app does not know, at any depth, is not read over`() {
        save()
        val whole = fileSystem.read(path) { readUtf8() }
        val lines = listOf(
            """{"t":"act","at":1,"events":[],"by":"tablet"}""",
            """{"t":"undo","at":1,"by":"tablet"}""",
            """{"t":"act","at":1,"events":[{"t":"turnEnded","seat":0,"forced":true}]}""",
            """{"t":"act","at":1,"events":[{"t":"vpGranted","grant":2,"seat":1,"source":{"t":"manual","by":"x"},"points":1}]}""",
            """{"t":"act","at":1,"events":[{"t":"vpGranted","grant":2,"seat":1,"source":{"t":"custodians","by":"x"},"points":1}]}""",
        )
        for (line in lines) {
            fileSystem.write(path) { writeUtf8(whole + line + "\n") }
            val saved = files.load(id)
            assertEquals(7, saved.unreadableLine, line)
            assertEquals(play.log, saved.log, line)
        }
    }

    @Test
    fun `a header with a field this app does not know is unreadable`() {
        fileSystem.createDirectories("/games".toPath())
        fileSystem.write(path) { writeUtf8("""{"schema":1,"gameId":"one","app":"later"}""" + "\n") }
        assertEquals(1, files.load(id).unreadableLine)
    }

    @Test
    fun `no malformed line can throw`() {
        save()
        val whole = fileSystem.read(path) { readUtf8() }
        val lines = listOf(
            "null",
            "[]",
            "{}",
            "{\"t\":1}",
            "{\"t\":\"act\",\"at\":1e999,\"events\":[]}",
            "{\"t\":\"act\",\"at\":1,\"events\":[{\"t\":\"turnEnded\",\"seat\":99999999999}]}",
            "\u0000\u0000",
        )
        for (line in lines) {
            fileSystem.write(path) { writeUtf8(whole + line + "\n") }
            assertEquals(7, files.load(id).unreadableLine, line)
        }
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

    private fun text(name: String) = fileSystem.read("/games/$name.jsonl".toPath()) { readUtf8() }

    private fun exported(vararg names: String) = Buffer().also { files.export(names.map(::GameId), it) }.readUtf8()

    private fun imported(text: String) = files.import(Buffer().writeUtf8(text)).added.map { it.value }

    private fun put(name: String, text: String) {
        fileSystem.createDirectories("/games".toPath())
        fileSystem.write("/games/$name.jsonl".toPath()) { writeUtf8(text) }
    }

    private fun header(name: String) = "{\"schema\":1,\"gameId\":\"$name\"}\n"

    @Test
    fun `a trashed game is gone until it is restored, also by a process started since`() {
        save()
        val before = text("one")
        files.trash(id)
        assertEquals(emptyList(), files.ids())

        val later = GameFiles(fileSystem, "/games".toPath())
        assertTrue(later.restore(id))
        assertEquals(listOf(id), later.ids())
        assertEquals(before, text("one"))
        assertFalse(later.restore(id))
    }

    @Test
    fun `trashing or restoring what is not there does nothing`() {
        files.trash(id)
        assertFalse(files.restore(id))
        save()
        files.trash(id)
        files.trash(id)
        assertTrue(files.restore(id))
    }

    @Test
    fun `the game trashed last that can come back is offered, and can be read where it is`() {
        assertEquals(null, files.lastTrashed())
        put("a", header("a"))
        put("b", header("b"))
        files.trash(GameId("b"))
        files.trash(GameId("a"))
        assertEquals(GameId("a"), files.lastTrashed())
        assertEquals(GameId("a"), files.loadTrashed(GameId("a")).id)

        put("a", header("a"))
        assertEquals(GameId("b"), files.lastTrashed())
        assertTrue(files.restore(GameId("b")))
        assertEquals(null, files.lastTrashed())
    }

    @Test
    fun `only the games trashed last are kept`() {
        val names = (0..TRASHED_KEPT + 1).map { "g$it" }
        // Trashed against the order of their names, which must not be what counts.
        for (name in names.reversed()) {
            put(name, header(name))
            files.trash(GameId(name))
        }
        assertEquals(names.take(TRASHED_KEPT), names.filter { files.restore(GameId(it)) })
        assertEquals(TRASHED_KEPT, fileSystem.list("/games".toPath()).size)
    }

    @Test
    fun `an own version is kept once with all its lines, and the other device's takes its place`() {
        save()
        val mine = files.lines(id)
        val own = files.keepOwnVersion(id)
        assertTrue(own.isOwnVersion)
        assertFalse(id.isOwnVersion)
        assertEquals(mine.drop(1), files.lines(own).drop(1))
        assertEquals(play.log, files.load(own).log)
        assertFalse(files.load(own).readOnly)

        // As after a crash, also when the version kept has been played on.
        assertEquals(own, files.keepOwnVersion(id))
        files.append(own, Undo(9, 1))
        assertEquals(own, files.keepOwnVersion(id))
        assertEquals(2, files.ids().size)

        val theirs = mine.dropLast(1)
        files.replace(id, theirs)
        assertEquals(theirs, files.lines(id))
        files.append(id, Undo(10, 1))
        val second = files.keepOwnVersion(id)
        assertNotEquals(own, second)
        assertTrue(second.isOwnVersion)
        assertFailsWith<IOException> { files.replace(id, listOf("no header")) }
        assertFailsWith<IOException> { files.replace(id, files.lines(second)) }
    }

    @Test
    fun `a new game is never taken for an own version`() {
        assertFalse(GameId("0abcdefgh-own").isOwnVersion)
        assertTrue(GameId("0abcdefgh-own-own1").isOwnVersion)
    }

    @Test
    fun `an export of a trashed game imports it again, and restore leaves that one be`() {
        save()
        val whole = exported("one")
        files.trash(id)
        assertEquals(listOf("one"), imported(whole))

        files.append(id, Undo(1))
        assertFalse(files.restore(id))
        assertEquals(play.log + Undo(1), files.load(id).log)
    }

    @Test
    fun `trashing a game again keeps only its newer copy`() {
        save()
        val whole = exported("one")
        files.trash(id)
        imported(whole)
        files.append(id, Undo(1))
        files.trash(id)

        assertEquals(1, fileSystem.list("/games".toPath()).size)
        assertTrue(files.restore(id))
        assertEquals(play.log + Undo(1), files.load(id).log)
    }

    @Test
    fun `a longer copy survives the deletion of an older import of its game, and both come back`() {
        save()
        val old = exported("one")
        files.append(id, Undo(1))
        val long = files.load(id).log
        files.trash(id)
        imported(old)
        files.trash(id)

        assertTrue(files.restore(id))
        assertEquals(play.log, files.load(id).log)
        assertEquals(id, files.lastTrashed())
        assertEquals(long, files.loadTrashed(id).log)

        assertTrue(files.restore(id))
        assertEquals(listOf("one", "one-2"), files.ids().map { it.value }.sorted())
        assertEquals(play.log, files.load(id).log)
        assertEquals(long, files.load(GameId("one-2")).log)
        assertEquals(null, files.lastTrashed())
        assertEquals(emptyList(), imported(exported("one", "one-2")))
    }

    @Test
    fun `a version of one's own that comes back where another has its name is still one's own`() {
        save()
        val original = text("one")
        files.append(id, Undo(1))
        val first = files.keepOwnVersion(id)
        files.trash(first)
        put("one", original)
        files.append(id, Undo(2))
        assertEquals(first, files.keepOwnVersion(id))

        assertTrue(files.restore(first))
        assertEquals(listOf("one", "one-own1", "one-own2"), files.ids().map { it.value }.sorted())
        assertEquals(play.log + Undo(1), files.load(GameId("one-own2")).log)
    }

    private fun differences(text: String) = files.import(Buffer().writeUtf8(text)).differing.map { it.difference }

    @Test
    fun `an import tells the same game, a shorter, a longer and a diverged copy apart`() {
        save()
        val old = exported("one")
        assertEquals(Imported(emptyList(), emptyList()), files.import(Buffer().writeUtf8(old)))

        files.append(id, Undo(1))
        val new = exported("one")
        assertEquals(listOf(Difference.Shorter), differences(old))
        assertEquals(play.log + Undo(1), files.load(id).log)

        put("one", old)
        assertEquals(listOf(Difference.Longer), differences(new))
        assertEquals(listOf(Difference.Longer), differences(new + "{\"t\":\"ac"))
        assertEquals(listOf(Difference.LongerUnreadable), differences(new + "{\"t\":\"from the future\"}\n"))
        assertEquals(play.log, files.load(id).log)

        files.append(id, Undo(2))
        assertEquals(listOf(Difference.Diverged), differences(new))
    }

    @Test
    fun `a game here that is damaged where the copy is not is told apart`() {
        save()
        val whole = text("one")
        val lines = whole.lines()
        for (damaged in listOf(0, 1, 3)) {
            put("one", lines.mapIndexed { index, line -> if (index == damaged) "junk" else line }.joinToString("\n"))
            assertEquals(listOf(Difference.DamagedHere), differences(whole), "line $damaged")
        }
        // The copy ends before the damage: taking it would lose what is still read here.
        put("one", whole + "junk\n")
        assertEquals(listOf(Difference.Shorter), differences(lines.take(3).joinToString("") { "$it\n" }))
    }

    @Test
    fun `a game whose file cannot be read is not said to differ either way`() {
        save()
        val copy = exported("one")
        fileSystem.delete(path)
        fileSystem.createDirectory(path)
        assertEquals(listOf(Difference.Unknown), differences(copy))
    }

    /** The game saved, and the copy of it that holds one record more. */
    private fun longerCopy(): ByteString {
        save()
        val old = text("one")
        files.append(id, Undo(1))
        val new = text("one")
        put("one", old)
        return new.encodeUtf8()
    }

    @Test
    fun `a longer copy takes the place of the game`() {
        val copy = longerCopy()
        assertTrue(files.replaceWithLonger(id, copy))
        assertEquals(play.log + Undo(1), files.load(id).log)
        assertEquals(listOf("one.jsonl"), fileSystem.list("/games".toPath()).map { it.name })
    }

    @Test
    fun `a copy that no longer only adds to the game is not taken`() {
        val copy = longerCopy()
        files.append(id, Undo(2))
        assertFalse(files.replaceWithLonger(id, copy))
        assertEquals(play.log + Undo(2), files.load(id).log)

        fileSystem.delete(path)
        assertFalse(files.replaceWithLonger(id, copy))
        assertEquals(emptyList(), files.ids())
    }

    @Test
    fun `a replacement that cannot be written leaves the game as it was`() {
        val copy = longerCopy()
        val flaky = FlakyFileSystem(fileSystem).apply { failNextWrite = true }
        assertFailsWith<IOException> { GameFiles(flaky, "/games".toPath()).replaceWithLonger(id, copy) }
        assertEquals(play.log, files.load(id).log)
    }

    @Test
    fun `a write that fails leaves nothing behind`() {
        flaky.failNextWrite = true
        assertFailsWith<IOException> { flakyFiles.create(id, play.log.records.first() as Act) }
        assertEquals(emptyList(), fileSystem.list("/games".toPath()))
    }

    @Test
    fun `an import that fails partway says what it added`() {
        put("a", header("a"))
        put("b", header("b"))
        val export = exported("a", "b")
        fileSystem.delete("/games/a.jsonl".toPath())
        fileSystem.delete("/games/b.jsonl".toPath())
        // Where b would be written first stands a folder that cannot be cleared.
        fileSystem.createDirectories("/games/b.tmp/full".toPath())

        val failure = assertFailsWith<PartialImportException> { files.import(Buffer().writeUtf8(export)) }
        assertEquals(Imported(listOf(GameId("a")), emptyList()), failure.imported)
        assertEquals(2, failure.wanted)
        assertEquals(listOf(GameId("a")), files.ids())
    }

    @Test
    fun `an export imported into a clean file system gives equal logs`() {
        val logs = (1..3).associate { GameId("random-$it") to randomGame(it).log }
        for ((id, log) in logs) files.save(id, log)
        val export = Buffer().also { files.export(logs.keys.toList(), it) }

        val other = GameFiles(FakeFileSystem(), "/elsewhere".toPath())
        assertEquals(logs.keys.toList(), other.import(export).added)
        assertEquals(logs, other.ids().associateWith { other.load(it).log })
    }

    @Test
    fun `an export is the logs one after the other, byte for byte`() {
        put("a", header("a") + "{\"t\":\"from the future\"}\n")
        put("b", header("b"))
        assertEquals(text("a") + text("b"), exported("a", "b"))
    }

    @Test
    fun `a torn last line is left out of an export, so the next log keeps its header`() {
        put("a", header("a") + "{\"t\":\"ac")
        put("b", header("b"))
        assertEquals(header("a") + header("b"), exported("a", "b"))
    }

    @Test
    fun `a game without a header cannot be exported`() {
        put("a", "junk\n")
        assertFailsWith<IOException> { exported("a") }
    }

    @Test
    fun `what was exported is imported as it was, unreadable lines and all`() {
        save()
        put("b", header("b") + "{\"t\":\"from the future\"}\n")
        val whole = exported("one", "b")
        val (one, b) = text("one") to text("b")
        fileSystem.delete(path)
        fileSystem.delete("/games/b.jsonl".toPath())

        assertEquals(listOf("one", "b"), imported(whole))
        assertEquals(one, text("one"))
        assertEquals(b, text("b"))
        assertEquals(play.log, files.load(id).log)
    }

    @Test
    fun `an import never overwrites a game`() {
        put("a", header("a"))
        val other = header("a") + "{\"t\":\"redo\",\"at\":1}\n"
        assertEquals(listOf("b"), imported(other + header("b") + header("b") + "{}\n"))
        assertEquals(header("a"), text("a"))
        assertEquals(header("b"), text("b"))
    }

    @Test
    fun `of two copies of a game in one file the longer one is taken`() {
        val short = header("a")
        val long = short + "{\"t\":\"redo\",\"at\":1}\n"
        assertEquals(listOf("a"), imported(short + long + short))
        assertEquals(long, text("a"))
    }

    @Test
    fun `a file of another format imports nothing and says so`() {
        val bad = listOf("", "junk\n", "{\"t\":\"redo\",\"at\":1}\n" + header("a"), header("a").trimEnd())
        for (text in bad) assertFailsWith<IOException>(text) { imported(text) }
        assertEquals(emptyList(), files.ids())
    }

    @Test
    fun `an id that could not have been made here imports nothing`() {
        for (name in listOf("../up", "a/b", "a.b", "", "A", "a".repeat(65))) {
            assertFailsWith<IOException>(name) { imported(header("fine") + header(name)) }
        }
        assertEquals(emptyList(), files.ids())
    }

    @Test
    fun `a file too large to be games is refused before it is read whole`() {
        val huge = Buffer().writeUtf8(header("a")).write(ByteArray(33 * 1024 * 1024))
        assertFailsWith<IOException> { files.import(huge) }
        assertEquals(emptyList(), files.ids())
    }
}
