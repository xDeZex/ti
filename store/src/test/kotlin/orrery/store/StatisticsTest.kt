package orrery.store

import kotlin.test.Test
import kotlin.test.assertEquals
import okio.Buffer
import okio.ForwardingFileSystem
import okio.Path
import okio.Path.Companion.toPath
import okio.Source
import okio.fakefilesystem.FakeFileSystem
import orrery.catalog.FactionId
import orrery.catalog.ObjectiveId
import orrery.catalog.VpSourceId
import orrery.game.GameId
import orrery.game.PlayerColor
import orrery.game.Seat
import orrery.game.SeatId
import orrery.game.score.PointChange
import orrery.game.score.VpSource
import orrery.game.score.grants
import orrery.game.setup.createGame
import orrery.testkit.ANNA
import orrery.testkit.BASE_GAME
import orrery.testkit.BEN
import orrery.testkit.CATALOG
import orrery.testkit.CLEO
import orrery.testkit.Script

class StatisticsTest {
    private val fileSystem = FakeFileSystem()
    private val files = GameFiles(fileSystem, "/games".toPath())

    private val arborec = FactionId("arborec")
    private val hacan = FactionId("hacan")
    private val sol = FactionId("sol")

    private fun table(vararg seats: Pair<String, FactionId?>, play: Script.() -> Unit): Script {
        val players = seats.mapIndexed { index, (name, faction) ->
            Seat(SeatId(index), name, PlayerColor.entries[index], faction)
        }
        return Script(createGame(players, BASE_GAME, ANNA)).apply(play)
    }

    private fun Script.score(seat: SeatId, source: VpSource, points: Int = 1) =
        act { grants(listOf(PointChange(seat, points, source))) }

    private fun Script.playRound() {
        pick(1, 2, 3, 4, 5, 6)
        startActionPhase()
        everyonePasses()
        nextRound()
    }

    /** Anna wins in round 3. */
    private val first = table("Anna" to arborec, "Ben" to sol, "Cleo" to hacan) {
        score(BEN, VpSource.Custodians)
        playRound()
        score(ANNA, VpSource.Objective(ObjectiveId("corner")), 2)
        playRound()
        points(CLEO, 1)
        endGame(ANNA)
    }

    /** Ben wins in round 1, ended a second time after a reopening. */
    private val second = table("Anna" to sol, "Ben " to arborec, "Dan" to null) {
        score(BEN, VpSource.Imperial)
        score(ANNA, VpSource.Named(VpSourceId("shard")))
        score(BEN, VpSource.Manual("late"), 3)
        score(CLEO, VpSource.Custodians)
        undo()
        endGame(ANNA)
        reopen()
        endGame(BEN)
    }

    /** Still running: reopened, so its points and rounds count nowhere. */
    private val third = table("Cleo" to hacan, "Eve" to sol, "Anna" to arborec) {
        score(ANNA, VpSource.Custodians, 5)
        playRound()
        endGame(ANNA)
        reopen()
    }

    private val expected = Statistics(
        finished = 2,
        running = 1,
        players = listOf(Tally("Anna", 2, 1), Tally("Ben", 2, 1), Tally("Cleo", 1, 0), Tally("Dan", 1, 0)),
        factions = listOf(Tally(arborec, 2, 2), Tally(hacan, 1, 0), Tally(sol, 2, 0)),
        averageRounds = 2.0,
        points = mapOf(
            PointsKind.Manual to 4,
            PointsKind.Objectives to 2,
            PointsKind.Custodians to 1,
            PointsKind.Imperial to 1,
            PointsKind.Named(VpSourceId("shard")) to 1,
        ),
    )

    private fun save(name: String, script: Script) = files.save(GameId(name), script.log)

    private fun saveAll() {
        save("a", first)
        save("b", second)
        save("c", third)
    }

    private fun put(name: String, text: String) = fileSystem.write("/games/$name.jsonl".toPath()) { writeUtf8(text) }

    @Test
    fun `a seat nobody named is no player`() {
        save("a", table("Player 1" to sol, "Ben" to arborec, "Player 7 " to hacan) { endGame(ANNA) })
        val statistics = files.statistics(CATALOG).statistics
        assertEquals(listOf("Ben"), statistics.players.map { it.key })
        assertEquals(3, statistics.factions.size)
    }

    @Test
    fun `three saved games add up`() {
        saveAll()
        val result = files.statistics(CATALOG)
        assertEquals(ArchiveStatistics(expected, damaged = emptyList()), result)
        assertEquals(listOf(PointsKind.Manual, PointsKind.Objectives), result.statistics.points.keys.take(2))
    }

    @Test
    fun `damaged files are reported and the others still count`() {
        saveAll()
        val whole = fileSystem.read("/games/a.jsonl".toPath()) { readUtf8() }
        put("junk", "junk\n")
        put("newer", whole + "{\"t\":\"from the future\"}\n")
        put("header-only", "{\"schema\":1,\"gameId\":\"header-only\"}\n")
        // A torn last line is what a flat battery leaves, not damage.
        fileSystem.appendingSink("/games/c.jsonl".toPath()).use { sink ->
            Buffer().writeUtf8("{\"t\":\"ac").let { sink.write(it, it.size) }
        }
        val damaged = listOf("header-only", "junk", "newer").map(::GameId)
        assertEquals(ArchiveStatistics(expected, damaged), files.statistics(CATALOG))
    }

    @Test
    fun `a file whose reading fails in a way nobody foresaw is damaged and hides no other`() {
        saveAll()
        put("z", "anything")
        val failing = object : ForwardingFileSystem(fileSystem) {
            override fun source(file: Path): Source {
                check(file.name != "z.jsonl") { "a fault nobody has foreseen" }
                return super.source(file)
            }
        }
        val result = GameFiles(failing, "/games".toPath()).statistics(CATALOG)
        assertEquals(ArchiveStatistics(expected, listOf(GameId("z"))), result)
    }

    @Test
    fun `a trashed game does not count`() {
        saveAll()
        files.trash(GameId("c"))
        assertEquals(0, files.statistics(CATALOG).statistics.running)
    }

    @Test
    fun `a version kept beside a shared game does not count, nor is it reported`() {
        saveAll()
        val own = files.keepOwnVersion(GameId("a"))
        assertEquals(ArchiveStatistics(expected, damaged = emptyList()), files.statistics(CATALOG))
        put(own.value, "junk\n")
        assertEquals(ArchiveStatistics(expected, damaged = emptyList()), files.statistics(CATALOG))
    }

    @Test
    fun `nothing to sum up`() {
        val none = Statistics(0, 0, emptyList(), emptyList(), averageRounds = null, points = emptyMap())
        assertEquals(none, statistics(CATALOG, emptyList()))
    }
}
