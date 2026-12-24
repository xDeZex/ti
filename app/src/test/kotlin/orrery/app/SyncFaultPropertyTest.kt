package orrery.app

import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread
import kotlin.random.Random
import kotlin.test.Test
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okio.FileHandle
import okio.ForwardingFileSystem
import okio.IOException
import okio.Path
import okio.Path.Companion.toPath
import okio.buffer
import okio.fakefilesystem.FakeFileSystem
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import orrery.app.platform.secureRandom
import orrery.app.ui.combat.Course
import orrery.app.ui.combat.rolling
import orrery.app.ui.combat.taking
import orrery.catalog.UnitType
import orrery.combat.FightStep
import orrery.combat.Matchup
import orrery.combat.Party
import orrery.combat.fight
import orrery.game.event.NoteSet
import orrery.game.log.Act
import orrery.game.round.activeSeat
import orrery.game.round.endTurn
import orrery.game.sheet.setNote
import orrery.game.sheet.sheet
import orrery.store.BattleFile
import orrery.store.GameFiles
import orrery.store.MembershipFile
import orrery.store.Role
import orrery.store.SettingsFile
import orrery.store.readRecord
import orrery.testkit.CATALOG
import orrery.testkit.FakeClock
import orrery.testkit.game

private val GAMES = "/files/games".toPath()

private val FUZZ_FLEETS = Matchup(
    attacker = Party(counts = mapOf(UnitType.Dreadnought to 2, UnitType.Fighter to 2)),
    defender = Party(counts = mapOf(UnitType.Cruiser to 3)),
)

/** A network between the devices that keeps the order of each stream, and can stall, slow or cut it. */
private class Proxy {
    private class Line(val near: Socket, val far: Socket) {
        @Volatile var stalledUntil = 0L

        @Volatile var lag = 0L

        /** So many bytes still pass, in both directions together. */
        @Volatile var budget = Long.MAX_VALUE

        fun cut() {
            runCatching { near.close() }
            runCatching { far.close() }
        }
    }

    private val doors = ConcurrentHashMap<Int, ServerSocket>()
    private val lines = CopyOnWriteArrayList<Line>()

    /** For connections made from now on. */
    @Volatile var nextBudget = Long.MAX_VALUE

    @Volatile var nextStall = 0L

    fun to(port: Int): String {
        val door = doors.getOrPut(port) {
            ServerSocket(0, 50, InetAddress.getByName("127.0.0.1")).also { door ->
                thread(isDaemon = true) {
                    while (true) {
                        val near = runCatching { door.accept() }.getOrNull() ?: break
                        val far = runCatching { Socket("127.0.0.1", port) }.getOrNull()
                        if (far == null) {
                            near.close()
                            continue
                        }
                        val line = Line(near, far)
                        line.budget = nextBudget.also { nextBudget = Long.MAX_VALUE }
                        line.stalledUntil = nextStall.also { nextStall = 0 }
                        lines += line
                        pump(line, near, far)
                        pump(line, far, near)
                    }
                }
            }
        }
        return "127.0.0.1:${door.localPort}"
    }

    private fun pump(line: Line, from: Socket, to: Socket) = thread(isDaemon = true) {
        val buffer = ByteArray(4096)
        try {
            while (true) {
                val count = from.getInputStream().read(buffer)
                while (System.currentTimeMillis() < line.stalledUntil && !to.isClosed) Thread.sleep(5)
                if (line.lag > 0) Thread.sleep(line.lag)
                if (count < 0) {
                    to.shutdownOutput()
                    break
                }
                val passes = minOf(count.toLong(), line.budget).toInt()
                line.budget -= passes
                to.getOutputStream().write(buffer, 0, passes)
                if (passes < count) {
                    line.cut()
                    break
                }
            }
        } catch (_: java.io.IOException) {
            line.cut()
        }
    }

    private fun alive() = lines.filter { !it.near.isClosed }

    fun cut(random: Random) = alive().forEach { if (random.nextBoolean()) it.cut() }

    fun cutSoon(random: Random) = alive().randomOrNull(random)?.let { it.budget = random.nextLong(0, 400) }

    fun stall(random: Random, millis: Long) =
        alive().randomOrNull(random)?.let { it.stalledUntil = System.currentTimeMillis() + millis }

    fun lag(random: Random) = alive().randomOrNull(random)?.let { it.lag = random.nextLong(0, 60) }

    fun heal() {
        nextBudget = Long.MAX_VALUE
        nextStall = 0
        alive().forEach {
            it.budget = Long.MAX_VALUE
            it.stalledUntil = 0
            it.lag = 0
        }
    }

    fun close() {
        doors.values.forEach { runCatching { it.close() } }
        lines.forEach { it.cut() }
    }
}

/** A device whose process can die at any write. */
private class Fuzzed(val name: String, private val main: CoroutineScope, private val air: Air) {
    val disk = FakeFileSystem()
    val clock = FakeClock(1_800_000_000_000)
    lateinit var network: Loopback
    private lateinit var ear: Ear
    lateinit var app: AppState
    private var process: CoroutineScope? = null
    private var seen: Job? = null
    var alive = false
        private set

    /** The process dies at the write that brings this to nothing; none while it is negative. */
    var fuse = -1
    var deaths = 0
    val inSight get() = seen != null

    private val crashing = object : ForwardingFileSystem(disk) {
        private fun step(): Boolean {
            if (!alive && process != null) throw IOException("dead")
            if (fuse < 0) return false
            return fuse-- == 0
        }

        private fun dieHere(): Nothing {
            die()
            throw IOException("died")
        }

        override fun openReadWrite(file: Path, mustCreate: Boolean, mustExist: Boolean): FileHandle {
            if (!alive && process != null) throw IOException("dead")
            val real = super.openReadWrite(file, mustCreate, mustExist)
            return object : FileHandle(readWrite = true) {
                override fun protectedRead(fileOffset: Long, array: ByteArray, arrayOffset: Int, byteCount: Int) =
                    real.read(fileOffset, array, arrayOffset, byteCount)

                override fun protectedWrite(fileOffset: Long, array: ByteArray, arrayOffset: Int, byteCount: Int) {
                    if (step()) {
                        real.write(fileOffset, array, arrayOffset, byteCount / 2)
                        dieHere()
                    }
                    real.write(fileOffset, array, arrayOffset, byteCount)
                }

                override fun protectedFlush() {
                    if (step()) dieHere()
                    real.flush()
                }

                override fun protectedResize(size: Long) {
                    if (step()) dieHere()
                    real.resize(size)
                }

                override fun protectedSize() = real.size()

                override fun protectedClose() = real.close()
            }
        }

        override fun atomicMove(source: Path, target: Path) {
            if (step()) dieHere()
            super.atomicMove(source, target)
        }

        override fun delete(path: Path, mustExist: Boolean) {
            if (step()) dieHere()
            super.delete(path, mustExist)
        }
    }

    fun start() {
        val scope = CoroutineScope(main.coroutineContext + SupervisorJob(main.coroutineContext[Job]))
        process = scope
        alive = true
        network = Loopback()
        ear = Ear(air)
        val means = SharingMeans(
            scope,
            Dispatchers.IO,
            network,
            ::secureRandom,
            beat = 60.milliseconds,
            silence = 900.milliseconds,
            handshake = 2.seconds,
            notice = 1.seconds,
            soon = 20.milliseconds,
            late = 200.milliseconds,
            nearby = ear,
            calm = 300.milliseconds,
        )
        app = AppState(
            catalog = CATALOG,
            files = GameFiles(crashing, GAMES),
            members = MembershipFile(crashing, SHARING),
            settings = SettingsFile(crashing, "/files/settings.json".toPath()),
            battle = BattleFile(crashing, "/files/battle.json".toPath()),
            sides = BattleFile(crashing, "/files/sides.json".toPath()),
            aside = BattleFile(crashing, "/files/aside.json".toPath()),
            sharedBattle = { BattleFile(crashing, "/files/battles/${it.value}.json".toPath()) },
            clock = clock,
            random = Random(name.hashCode() + deaths),
            alarm = FakeAlarm(),
            crashedAt = 0,
            means = means,
        )
        show()
    }

    fun show() {
        seen?.cancel()
        seen = process!!.launch { app.sharing.whileSeen() }
    }

    fun hide() {
        seen?.cancel()
        seen = null
    }

    fun die() {
        if (!alive) return
        alive = false
        deaths++
        fuse = -1
        process!!.cancel()
        network.die()
        ear.die()
    }

    fun away() {
        network.away = true
        ear.away(true)
    }

    fun back() {
        network.away = false
        ear.away(false)
    }

    val files get() = GameFiles(disk, GAMES)
    val shown get() = app.session.state.value
    val sharing get() = app.sharing.state.value
    fun member() = shown?.let { MembershipFile(disk, SHARING).of(it.id) }

    /** Every whole record line of every game on the disk. */
    fun records(): Set<String> = disk.listOrNull(GAMES).orEmpty()
        .filter { it.name.endsWith(".jsonl") }
        .flatMap { file -> disk.read(file) { readUtf8() }.split('\n').dropLast(1).drop(1) }
        .toSet()
}

private class Broken(message: String) : AssertionError(message)

private class Run(private val seed: Int, private val steps: Int) {
    private val random = Random(seed)
    private val trace = mutableListOf<String>()
    private val uncaught = CopyOnWriteArrayList<Throwable>()
    private val proxy = Proxy()
    private lateinit var devices: List<Fuzzed>
    private val had = mutableMapOf<String, Set<String>>()
    private var tags = 0

    private fun note(what: String) {
        trace += "${trace.size}: $what"
    }

    private fun fail(why: String): Nothing = throw Broken(
        "seed $seed: $why\n" + trace.joinToString("\n") + "\n" + devices.joinToString("\n") { describe(it) },
    )

    private fun describe(d: Fuzzed): String {
        if (!d.alive) return "${d.name}: dead"
        val s = d.sharing
        val state = d.shown
        return "${d.name}: $s\n   member=${d.member()}\n   records=${state?.log?.records?.size} game=${state?.id} " +
            "readOnly=${state?.readOnly} problem=${state?.problem}"
    }

    /** Ways go through the proxy, for whatever port any device listens on now. */
    private fun route() {
        val ports = devices.filter { it.alive && it.network.port != 0 }.map { it.network.port }
        devices.filter { it.alive }.forEach { d ->
            ports.forEach { d.network.ways["127.0.0.1:$it"] = proxy.to(it) }
        }
    }

    private suspend fun wait(millis: Long) {
        val end = System.currentTimeMillis() + millis
        do {
            route()
            delay(minOf(10, millis))
            check()
        } while (System.currentTimeMillis() < end)
    }

    private fun check() {
        uncaught.firstOrNull()?.let { fail("uncaught ${it.stackTraceToString()}") }
        for (d in devices) {
            val now = d.records()
            val lost = had[d.name].orEmpty() - now
            if (lost.isNotEmpty()) fail("${d.name} no longer has $lost in any game")
            had[d.name] = now
            for (id in d.files.ids()) {
                val saved = try {
                    d.files.load(id)
                } catch (e: Exception) {
                    fail("${d.name}: ${id.value} does not load: $e")
                }
                if (saved.readOnly || saved.log.liveActs.isEmpty()) fail("${d.name}: ${id.value} is unreadable")
                val texts = saved.log.records.filterIsInstance<Act>()
                    .flatMap { act -> act.events.filterIsInstance<NoteSet>().map { it.text } }
                if (texts.size != texts.toSet().size) fail("${d.name}: an act was applied twice in ${id.value}")
            }
        }
    }

    private fun tap(d: Fuzzed) {
        val state = d.shown ?: return
        when (random.nextInt(10)) {
            0 -> d.app.session.undo().also { note("${d.name} undo") }

            1 -> d.app.session.redo().also { note("${d.name} redo") }

            2 -> state.game.activeSeat()?.let { seat ->
                note("${d.name} endTurn")
                d.app.session.perform { endTurn(seat) }
            }

            else -> {
                val tag = "t${tags++}"
                val seat = state.game.setup.seats.random(random).id
                note("${d.name} note $tag")
                d.app.session.perform { setNote(seat, tag) }
            }
        }
    }

    private fun battle(d: Fuzzed) {
        val id = d.shown?.id ?: return
        if (!d.app.combat.takesActs(id)) return
        val seen = d.app.combat.battle(id)
        fun fresh() = Course(checkNotNull(FUZZ_FLEETS.fight(CATALOG, random.nextLong(1000))))
        val next: Course? = when {
            seen == null -> fresh()

            random.nextInt(8) == 0 -> null

            random.nextInt(8) == 0 -> fresh()

            random.nextInt(4) == 0 && seen.canStepBack -> seen.stepBack()

            seen.now.step is FightStep.Roll -> seen.act(seen.now.rolling(seen.now.step as FightStep.Roll))

            seen.now.step is FightStep.TakeHits ->
                seen.act(seen.now.taking(seen.now.step as FightStep.TakeHits, seen.now.suggestion()))

            else -> fresh()
        }
        note("${d.name} battle ${if (next == null) "away" else "step"}")
        if (next == null) d.app.combat.done(id, seen) else d.app.combat.play(id, next, seen)
    }

    private fun code(): String? = devices.filter { it.alive && it.member()?.role == Role.Hosts }
        .maxByOrNull { it.member()!!.term }?.member()?.code

    private fun joinByHand(d: Fuzzed, hosts: List<Fuzzed>) {
        val host = hosts.randomOrNull(random) ?: return
        val code = host.member()!!.code
        note("${d.name} joins ${host.name} by hand")
        route()
        d.app.sharing.join("127.0.0.1:${host.network.port}", code)
    }

    private fun hosts() = devices.filter { it.alive && it.sharing is SharingState.Hosting }

    private suspend fun step() {
        val d = devices.random(random)
        if (!d.alive) {
            if (random.nextInt(3) == 0) {
                note("${d.name} starts")
                d.start()
            }
            return
        }
        val s = d.sharing
        when (random.nextInt(100)) {
            in 0..34 -> tap(d)

            in 35..44 -> battle(d)

            in 45..50 -> proxy.cut(random).also { note("cut") }

            in 51..54 -> proxy.cutSoon(random).let { note("cut after some bytes") }

            in 55..56 ->
                proxy.nextBudget =
                    random.nextLong(0, 700).also { note("next connection dies after $it bytes") }

            in 57..59 -> {
                val millis = random.nextLong(50, 1500)
                proxy.stall(random, millis)
                note("stall $millis")
            }

            60 -> proxy.nextStall = (System.currentTimeMillis() + 500).also { note("next connection stalls") }

            61, 62 -> proxy.lag(random).let { note("lag") }

            in 63..65 -> d.away().also { note("${d.name} away") }

            in 66..70 -> d.back().also { note("${d.name} back") }

            71, 72 -> d.die().also { note("${d.name} dies") }

            73, 74 -> {
                d.fuse = random.nextInt(8)
                note("${d.name} will die at write ${d.fuse}")
            }

            in 75..80 -> if (s is SharingState.Following && s.canTakeOver && !s.connected) {
                note("${d.name} takes over")
                d.app.sharing.takeOver()
            }

            81, 82 -> if (s is SharingState.Hosting) {
                note("${d.name} stops")
                d.app.sharing.stop()
            }

            in 83..85 -> if (s is SharingState.Alone && d.shown != null) {
                note("${d.name} shares")
                d.app.sharing.host()
            }

            86 -> if (s is SharingState.Hosting) {
                note("${d.name} new code")
                d.app.sharing.newCode()
            }

            87 -> if (s is SharingState.Following) {
                note("${d.name} leaves")
                d.app.sharing.leave()
            }

            in 88..91 -> if (s !is SharingState.Hosting) joinByHand(d, hosts().filter { it !== d })

            92 -> d.hide().also { note("${d.name} hides") }

            93, 94 -> d.show().also { note("${d.name} shows") }

            95 -> d.app.sharing.disconnect().also { note("${d.name} disconnects") }

            else -> proxy.heal().also { note("network heals") }
        }
    }

    /** Everything is well again, and users do what the app asks of them: then all devices hold one game. */
    private suspend fun heal(id: orrery.game.GameId) {
        note("--- heal")
        proxy.heal()
        // First by themselves: nothing is restarted or brought to the front that is running and in sight.
        devices.forEach { d ->
            d.fuse = -1
            if (!d.alive) d.start()
            d.back()
            if (!d.inSight) d.show()
        }
        reconnects()
        devices.forEach { d ->
            d.fuse = -1
            if (!d.alive) d.start()
            d.back()
            d.hide()
        }
        // Long enough for the app to know it was out of sight, which ends a Disconnect.
        wait(100)
        devices.forEach { it.show() }
        wait(600)
        devices.filter { it.shown?.id != id }.forEach { d ->
            note("${d.name} opens the game again")
            d.app.sharing.open(id)
        }
        wait(1500)
        if (hosts().isEmpty()) {
            // Whoever has the latest reign shares it again: that is what a table would do.
            val d = devices.maxBy { it.member()?.term ?: 0 }
            val s = d.sharing
            if (s is SharingState.Following) {
                note("${d.name} takes over")
                d.app.sharing.takeOver()
                // Disconnected, so taking over is not offered: leave and share.
                if (d.sharing is SharingState.Following) d.app.sharing.leave()
            }
            if (d.sharing is SharingState.Alone) {
                note("${d.name} shares")
                d.app.sharing.host()
            }
            wait(1500)
        }
        // Two hosts with one code find each other by themselves; other codes take a hand.
        val deadline = System.currentTimeMillis() + 12_000
        var nextHelp = System.currentTimeMillis() + 3_000
        while (true) {
            wait(50)
            if (converged()) return
            if (System.currentTimeMillis() < nextHelp) continue
            nextHelp += 3_000
            val best = hosts().maxByOrNull { it.member()!!.term } ?: fail("nobody hosts after healing")
            val code = best.member()!!.code
            hosts().filter { it !== best && it.member()!!.code != code }.forEach {
                note("${it.name} stops: it hosts under an old code")
                it.app.sharing.stop()
            }
            devices.filter { it !in hosts() }.forEach { d ->
                val s = d.sharing
                when {
                    s is SharingState.Following && d.member()?.code == code -> {
                        // Declared or known: refused as outdated (S12). Anything else has to come by itself.
                        val words = d.shown?.problem.orEmpty()
                        // Declared: no device goes back to a lower reign than it knows, say after whoever took over stopped.
                        if ("taken over" in words || d.member()!!.term > best.member()!!.term) {
                            note("${d.name} leaves, as it is outdated")
                            d.app.sharing.leave()
                        }
                    }

                    s is SharingState.Following -> {
                        d.app.sharing.leave()
                        joinByHand(d, listOf(best))
                    }

                    s is SharingState.Alone -> joinByHand(d, listOf(best))
                }
            }
            if (System.currentTimeMillis() > deadline) fail("not one game after healing")
        }
    }

    /** With one host, whoever follows it with its code and no later reign is connected to it again in time. */
    private suspend fun reconnects() {
        val end = System.currentTimeMillis() + 10_000
        while (true) {
            wait(50)
            val host = hosts().singleOrNull()?.member() ?: if (System.currentTimeMillis() < end) continue else return
            val stuck = devices.filter { d ->
                val s = d.sharing as? SharingState.Following
                val member = d.member()
                s != null && !s.connected && s.trying && member?.code == host.code && member.term <= host.term
            }
            if (stuck.isEmpty()) return
            if (System.currentTimeMillis() > end) fail("never reconnected: ${stuck.map { it.name }}")
        }
    }

    private fun converged(): Boolean {
        val host = hosts().singleOrNull() ?: return false
        val others = devices - host
        if (!others.all { (it.sharing as? SharingState.Following)?.connected == true }) return false
        val id = host.shown!!.id
        val lines = host.files.lines(id)
        return others.all { it.shown?.id == id && it.files.lines(id) == lines }
    }

    fun go() = runBlocking {
        val handler = CoroutineExceptionHandler { _, e -> uncaught += e }
        val root = CoroutineScope(coroutineContext + SupervisorJob() + handler)
        val air = Air()
        devices = listOf("H", "A", "B").map { Fuzzed(it, root, air) }
        try {
            devices.forEach { it.start() }
            route()
            val host = devices[0]
            host.app.startGame(game(seats = 3).log.liveActs.first().events)
            host.app.sharing.host()
            while (host.sharing !is SharingState.Hosting) delay(5)
            val id = host.shown!!.id
            route()
            devices.drop(1).forEach { d ->
                d.app.sharing.join("127.0.0.1:${host.network.port}", host.member()!!.code)
                while ((d.sharing as? SharingState.Following)?.connected != true) delay(5)
            }
            repeat(steps) {
                step()
                devices.forEach { d -> d.clock.time += random.nextLong(0, 3000) }
                // Mostly no time at all, so that the next thing happens while this one is on its way.
                wait(if (random.nextInt(3) == 0) random.nextLong(0, 400) else random.nextLong(0, 15))
            }
            heal(id)
            // And a tap on each still reaches all.
            for (d in devices) {
                val tag = "end-${d.name}"
                d.app.session.perform { setNote(setup.seats.first().id, tag) }
                val end = System.currentTimeMillis() + 5_000
                while (!(
                        converged() &&
                            devices.all { it.shown!!.game.sheet(it.shown!!.game.setup.seats.first().id).note == tag }
                        )
                ) {
                    if (System.currentTimeMillis() > end) fail("the tap $tag on ${d.name} did not reach all")
                    wait(20)
                }
            }
            val battles = devices.map { d -> d.app.combat.battle(d.shown!!.id)?.now }
            val end = System.currentTimeMillis() + 3_000
            while (devices.map { d -> d.app.combat.battle(d.shown!!.id)?.now }.toSet().size != 1) {
                if (System.currentTimeMillis() > end) fail("battles differ: $battles")
                wait(20)
            }
            println(
                "seed $seed covered: " +
                    listOf("takes over", "dies", "will die", "stops", "new code", "leaves", "by hand")
                        .joinToString { word -> "$word=${trace.count { word in it }}" } +
                    ", term=${devices.maxOf { it.member()!!.term }}, records=${devices[0].files.lines(id).size}" +
                    ", ownVersions=${devices.sumOf { it.files.ids().size - 1 }}, deaths=${devices.sumOf { it.deaths }}",
            )
        } finally {
            devices.forEach { it.die() }
            root.cancel()
            proxy.close()
        }
    }
}

/** Random faults on whole apps over real sockets, against what docs/SYNC.md promises. */
@RunWith(RobolectricTestRunner::class)
class SyncFaultPropertyTest {
    @Test
    fun `random faults lose nothing, apply nothing twice and end in one game`() {
        val failures = mutableListOf<String>()
        var ran = 0
        for (seed in FIRST_SEED until FIRST_SEED + SEEDS) {
            val start = System.currentTimeMillis()
            try {
                Run(seed, STEPS).go()
                println("seed $seed ok ${System.currentTimeMillis() - start} ms")
            } catch (e: Throwable) {
                println("seed $seed FAILED: ${e.stackTraceToString()}")
                failures += e.message.orEmpty().lineSequence().first()
            }
            ran++
        }
        check(failures.isEmpty()) { "${failures.size} of $ran seeds failed:\n${failures.joinToString("\n")}" }
    }
}

private const val FIRST_SEED = 1
private const val SEEDS = 12
private const val STEPS = 80
