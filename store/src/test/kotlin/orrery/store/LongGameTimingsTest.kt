package orrery.store

import kotlin.test.Test
import kotlin.time.measureTime
import okio.Buffer
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem
import org.junit.Assume.assumeTrue
import orrery.game.GameId
import orrery.game.log.GameLog
import orrery.game.log.fold
import orrery.game.log.gameSummary
import orrery.game.log.timeline
import orrery.testkit.CATALOG
import orrery.testkit.SOAK
import orrery.testkit.randomGame

/** Prints what a long game costs, to compare before and after a change. It asserts no time; run it with `-Psoak`. */
class LongGameTimingsTest {
    @Test
    fun `timings of long games`() {
        assumeTrue("run with -Psoak", SOAK)
        // The first round warms the JVM up.
        for (steps in listOf(1_000, 1_000, 4_000, 16_000)) {
            val log = randomGame(seed = 1, steps = steps, senseless = false).log
            val id = GameId("long")
            val files = GameFiles(FakeFileSystem(), "/games".toPath())
            val export = Buffer()
            val times = listOf(
                "save" to measureTime { files.save(id, log) },
                "log" to measureTime { GameLog(log.records) },
                "fold" to measureTime { fold(CATALOG, log) },
                "timeline" to measureTime { timeline(CATALOG, log.liveActs) },
                "summary" to measureTime { gameSummary(CATALOG, log) },
                "load" to measureTime { files.load(id) },
                "export" to measureTime { files.export(listOf(id), export) },
                "import" to measureTime { GameFiles(FakeFileSystem(), "/g".toPath()).import(export) },
            )
            println("${log.records.size} records: " + times.joinToString { (what, took) -> "$what $took" })
        }
    }
}
