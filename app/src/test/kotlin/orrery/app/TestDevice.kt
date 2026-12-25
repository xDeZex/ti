package orrery.app

import kotlin.random.Random
import okio.FileSystem
import okio.ForwardingFileSystem
import okio.Path
import okio.Path.Companion.toPath
import okio.Source
import okio.buffer
import okio.fakefilesystem.FakeFileSystem
import orrery.app.platform.TimerAlarm
import orrery.game.GameId
import orrery.game.clock.TimerRules
import orrery.game.clock.TimerSignal
import orrery.game.event.TimerSet
import orrery.store.BattleFile
import orrery.store.GameFiles
import orrery.store.MembershipFile
import orrery.store.SettingsFile
import orrery.store.TimerSignals
import orrery.testkit.CATALOG
import orrery.testkit.FakeClock
import orrery.testkit.Script

// Where a device keeps its files, as AppGraph lays them out.

internal val FILES = "/files".toPath()
internal val GAMES = FILES / "games"
internal val SHARING = FILES / "sharing.json"
internal val SETTINGS = FILES / "settings.json"
internal val BATTLE = FILES / "battle.json"
internal val SIDES = FILES / "sides.json"
internal val ASIDE = FILES / "aside.json"
internal val BATTLES = FILES / "battles"

/** Keeps what the turn timer called, in order. */
class FakeAlarm : TimerAlarm {
    val calls = mutableListOf<Pair<TimerSignal, TimerSignals>>()
    val signals get() = calls.map { it.first }

    override fun call(signal: TimerSignal, how: TimerSignals) {
        calls += signal to how
    }
}

/** A device's files. Each [start] is a new process that finds what the last one left. */
class Device {
    val fileSystem = FakeFileSystem()
    val clock = FakeClock(1_800_000_000_000)
    val alarm = FakeAlarm()

    /**
     * [crashedAt] is when the process before died of a crash, [games] what the game files are read through, and [means]
     * what it shares games with. All other files are read through [rest].
     */
    fun start(
        crashedAt: Long = 0,
        games: FileSystem = fileSystem,
        means: SharingMeans? = null,
        rest: FileSystem = fileSystem,
        random: Random = Random(1),
    ) = AppState(
        catalog = CATALOG,
        files = GameFiles(games, GAMES),
        members = MembershipFile(rest, SHARING),
        settings = SettingsFile(rest, SETTINGS),
        battle = BattleFile(rest, BATTLE),
        sides = BattleFile(rest, SIDES),
        aside = BattleFile(rest, ASIDE),
        sharedBattle = { BattleFile(rest, BATTLES / "${it.value}.json") },
        clock = clock,
        random = random,
        alarm = alarm,
        crashedAt = crashedAt,
        means = means,
    )

    fun gameFile(id: GameId) = GAMES / "${id.value}.jsonl"

    /** The files, with every read of the game [id] failing as a fault nobody has foreseen would. */
    fun failing(id: GameId): FileSystem = object : ForwardingFileSystem(fileSystem) {
        override fun source(file: Path): Source {
            check(!file.name.startsWith(id.value)) { "a fault nobody has foreseen" }
            return super.source(file)
        }
    }

    /** A process that has [play] open on [screen], from the first act on the clock where there is a [timer]. */
    fun start(
        play: Script,
        screen: Screen.InGame = Screen.Now,
        timer: TimerRules? = null,
        means: SharingMeans? = null,
    ) = start(means = means).also { app ->
        app.navigator.home()
        app.startGame(play.log.liveActs.first().events + listOfNotNull(timer?.let(::TimerSet)))
        play.log.liveActs.drop(1).forEach { app.session.perform { it.events } }
        app.navigator.switchTo(Screen.Now)
        if (screen != Screen.Now) app.navigator.open(screen)
    }

    /** Adds the game "unreadable", which has a folder where its file would be. */
    fun addUnreadableGame() = fileSystem.createDirectories(gameFile(GameId("unreadable")))

    /** The game [id] loses its last [acts] on the disk; an app that has read it does not know. */
    fun shorten(id: GameId, acts: Int = 1) {
        val lines = fileSystem.read(gameFile(id)) { readUtf8() }.lines().dropLast(1)
        fileSystem.write(gameFile(id)) { writeUtf8(lines.dropLast(acts).joinToString("") { "$it\n" }) }
    }

    /** From now on nothing about sharing can be written down: a folder is in the way of the file. */
    fun blockSharingFile() = fileSystem.createDirectories(FILES / "${SHARING.name}.tmp" / "in the way")

    /** A line no Orrery can read, so that the next [start] opens the game read-only. */
    fun damageOpenGame() {
        val file = fileSystem.list(GAMES).single()
        fileSystem.appendingSink(file).buffer().use { it.writeUtf8("not a record\n") }
    }
}
