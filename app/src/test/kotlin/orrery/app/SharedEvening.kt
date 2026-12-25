package orrery.app

import java.net.InetSocketAddress
import java.net.ServerSocket
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okio.Buffer
import okio.ByteString
import okio.Closeable
import okio.FileHandle
import okio.ForwardingFileSystem
import okio.ForwardingSink
import okio.IOException
import okio.Path
import okio.buffer
import orrery.app.platform.TcpNetwork
import orrery.app.platform.secureRandom
import orrery.game.GameId
import orrery.game.clock.given
import orrery.game.log.Command
import orrery.game.log.GameState
import orrery.game.round.activeSeat
import orrery.game.round.endTurn
import orrery.store.GameFiles
import orrery.store.MembershipFile
import orrery.store.Role
import orrery.store.isOwnVersion
import orrery.sync.LINK_VERSION
import orrery.testkit.game

// Whole apps joined over real sockets, for the tests of sharing.

/**
 * Holds [port] itself, or null when it is not free within [patience]. A door that was closed keeps its port for a moment,
 * until the thread that waits at it has noticed; whoever listens then is given another one.
 */
internal fun hold(port: Int, patience: Duration): ServerSocket? {
    val start = TimeSource.Monotonic.markNow()
    while (true) {
        val socket = ServerSocket()
        try {
            socket.reuseAddress = true
            socket.bind(InetSocketAddress(port))
            return socket
        } catch (_: IOException) {
            socket.close()
        }
        if (start.elapsedNow() > patience) return null
        Thread.sleep(5)
    }
}

/** The network of one process, and the port it was reached at last. */
internal class Loopback : Network {
    private val tcp = TcpNetwork()
    private val open = Wires()
    var port = 0
    var door: Door? = null

    /** So many of the next connections fail while they are let in. */
    val failures = AtomicInteger()

    /** So many of the next attempts to listen fail. */
    val deaf = AtomicInteger()

    /** What this device sends is lost, and its connections do not know. */
    @Volatile
    var mute = false

    /** How often this device has looked for another. */
    val attempts = AtomicInteger()

    /** Where it looked, in that order. */
    val tried = CopyOnWriteArrayList<String>()

    /** Addresses that lead to others, as a router or a new network would have it. */
    val ways = ConcurrentHashMap<String, String>()
    private val wires = CopyOnWriteArrayList<Wire>()

    /** Where a door is found as well, since this device went to another network. */
    @Volatile
    var moved: String? = null

    /** This device has lost the network, though its process goes on. */
    @Volatile
    var away = false
        set(value) {
            field = value
            if (value) wires.forEach(Wire::close)
        }

    override fun listen(port: Int): Door {
        if (deaf.getAndUpdate { maxOf(it - 1, 0) } > 0) throw IOException("no socket")
        // A new host takes a port of the system's choosing, not the app's own: builds of other worktrees on the
        // same machine run these tests at the same time, and would meet each other there.
        if (port != 0) hold(port, patience = 1.seconds)?.close()
        val real = open.add(tcp.listen(if (port == 0) ServerSocket(0).use { it.localPort } else port))
        this.port = real.port
        door = real
        return object : Door by real {
            override val addresses get() = listOfNotNull(moved, "127.0.0.1:${real.port}")

            override fun accept(): Wire {
                val wire = open.add(real.accept())
                wires += wire
                if (!away && failures.getAndUpdate { maxOf(it - 1, 0) } == 0) return wire
                wire.close()
                throw IOException("connection reset")
            }
        }
    }

    override fun connect(address: String): Wire {
        attempts.incrementAndGet()
        tried += address
        if (away) throw IOException("no network")
        return open.add(tcp.connect(ways[address] ?: address)).mutable().also { wires += it }
    }

    private fun Wire.mutable(): Wire {
        val real = this
        val muffled = object : ForwardingSink(real.sink) {
            override fun write(source: Buffer, byteCount: Long) {
                if (mute) source.skip(byteCount) else super.write(source, byteCount)
            }
        }.buffer()
        return object : Wire by real {
            override val sink = muffled
        }
    }

    /** Without a goodbye. */
    fun die() = open.close()
}

/** What can be seen on the network by all who are on it. */
internal class Air {
    val hosts = MutableStateFlow(emptyList<NearbyHost>())
    var count = 0
}

/** One process on the [air]: what it announced goes with it. */
internal class Ear(private val air: Air) : Nearby {
    private var own = emptyList<NearbyHost>()
    private val away = MutableStateFlow(false)

    override fun announce(port: Int, tag: String): Closeable {
        val host = NearbyHost("${air.count++}", listOf("127.0.0.1:$port"), tag)
        own += host
        if (!away.value) air.hosts.value += host
        return Closeable {
            own -= host
            air.hosts.value -= host
        }
    }

    override fun find() = combine(air.hosts, away) { hosts, away -> if (away) emptyList() else hosts }

    fun away(now: Boolean) {
        away.value = now
        if (now) air.hosts.value -= own.toSet() else air.hosts.value += own
    }

    fun die() {
        air.hosts.value -= own.toSet()
    }
}

/** Sharing over [network] with waits short enough for a test. */
internal fun testMeans(
    scope: CoroutineScope,
    network: Network,
    nearby: Nearby,
    beat: Duration,
    silence: Duration,
    handshake: Duration,
    notice: Duration,
    version: Int = LINK_VERSION,
    battles: Boolean = true,
    gone: Duration = 30.seconds,
) = SharingMeans(
    scope,
    Dispatchers.IO,
    network,
    ::secureRandom,
    beat = beat,
    silence = silence,
    handshake = handshake,
    notice = notice,
    version = version,
    soon = 20.milliseconds,
    late = 200.milliseconds,
    nearby = nearby,
    calm = 300.milliseconds,
    battles = battles,
    gone = gone,
)

/** A device, and the app on it, which can [die] and [start] again on the files it left. */
internal class Player(
    private val main: CoroutineScope,
    private val silence: Duration,
    private val version: Int,
    private val air: Air?,
    private val handshake: Duration,
    private var battles: Boolean,
    private val gone: Duration,
) {
    val device = Device()
    private var ear: Ear? = null

    /** No game that is there can be replaced: where a process would have to die for a test of what it left. */
    var stuck = false

    /** Nothing can be added to a game. */
    var full = false
    private val games = object : ForwardingFileSystem(device.fileSystem) {
        override fun openReadWrite(file: Path, mustCreate: Boolean, mustExist: Boolean): FileHandle {
            if (full && mustExist) throw IOException("the disk is full")
            return super.openReadWrite(file, mustCreate, mustExist)
        }

        override fun atomicMove(source: Path, target: Path) {
            if (stuck && exists(target)) throw IOException("stuck")
            super.atomicMove(source, target)
        }
    }
    lateinit var network: Loopback
        private set
    lateinit var app: AppState
        private set
    private lateinit var process: CoroutineScope
    private var seen: Job? = null

    init {
        start()
    }

    /** The first moment of a process: nothing it has begun by itself runs before the test waits. */
    fun start(crashedAt: Long = 0, version: Int = this.version, battles: Boolean = this.battles) {
        this.battles = battles
        process = CoroutineScope(main.coroutineContext + SupervisorJob(main.coroutineContext[Job]))
        network = Loopback()
        ear = air?.let(::Ear)
        val means = testMeans(
            process,
            network,
            ear ?: Nearby.None,
            beat = 100.milliseconds,
            silence = silence,
            handshake = handshake,
            notice = 2.seconds,
            version = version,
            battles = battles,
            gone = gone,
        )
        app = device.start(crashedAt, games, means = means)
        show()
    }

    fun show() {
        seen = process.launch { app.sharing.whileSeen() }
    }

    fun hide() {
        seen?.cancel()
    }

    /** Out of reach of the others, and they of it, until it is [back]. */
    fun away() {
        network.away = true
        ear?.away(true)
    }

    fun back() {
        network.away = false
        ear?.away(false)
    }

    /** As when Android or a flat battery ends it. */
    fun die() {
        process.cancel()
        network.die()
        ear?.die()
    }

    val shown get() = assertNotNull(app.session.state.value)
    val sharing get() = app.sharing.state.value
    val address get() = "127.0.0.1:${network.port}"

    fun play(command: Command) = app.session.perform(command)

    fun file(): ByteString = device.fileSystem.read(device.gameFile(shown.id)) { readByteString() }

    fun member() = MembershipFile(device.fileSystem, SHARING).of(shown.id)

    val files get() = GameFiles(device.fileSystem, GAMES)

    fun lines(id: GameId = shown.id) = files.lines(id)

    /** One other game holds all of [lines] but the id, can be played, and the player has been told. */
    fun assertKept(lines: List<String>) {
        assertEquals(2, files.ids().size)
        val own = files.ids().single { it.isOwnVersion }
        assertEquals(lines.drop(1), lines(own).drop(1))
        assertFalse(files.load(own).readOnly)
        assertEquals(Role.None, MembershipFile(device.fileSystem, SHARING).of(own).role)
        assertTrue("this device's version" in assertNotNull(app.savedGame(own).title { _, _ -> "" }))
        assertTrue("kept beside it" in assertNotNull(shown.problem))
    }

    suspend fun takeOver() {
        untilCutOff()
        app.sharing.takeOver()
        untilSharing<SharingState.Hosting> { it.addresses.isNotEmpty() }
    }

    /** Another device has gone on with the game too, and somebody here says which goes on. */
    suspend fun settle(here: Boolean) {
        untilSharing<SharingState.Hosting> { it.parted }
        app.sharing.settle(here)
    }

    suspend fun until(holds: (GameState) -> Boolean) {
        app.session.state.first { it != null && holds(it.game) }
    }

    suspend inline fun <reified T : SharingState> untilSharing(crossinline holds: (T) -> Boolean = { true }): T =
        app.sharing.state.first { it is T && holds(it) } as T

    suspend fun untilTold() {
        app.session.state.first { it?.problem != null }
    }

    /** Shares a game of three; gives the code. */
    suspend fun share(): String {
        app.startGame(game(seats = 3).log.liveActs.first().events)
        return shareOpenGame()
    }

    suspend fun shareOpenGame(): String {
        app.sharing.host()
        return untilSharing<SharingState.Hosting>().code
    }

    suspend fun join(host: Player, code: String) {
        app.sharing.join(host.address, code)
        untilConnected()
    }

    suspend fun untilConnected() = untilSharing<SharingState.Following> { it.connected }

    suspend fun untilCutOff() = untilSharing<SharingState.Following> { !it.connected }

    /** Neither shows nor saves a tap. */
    fun assertTakesNoActs() {
        val before = file()
        assertTrue(shown.readOnly)
        assertNotNull(shown.problem)
        play { endTurn(shown.game.activeSeat()!!) }
        app.session.undo()
        assertEquals(before, file())
    }
}

internal class Evening {
    val players = mutableListOf<Player>()
    private lateinit var here: CoroutineScope

    fun begin(scope: CoroutineScope) {
        here = CoroutineScope(scope.coroutineContext + SupervisorJob())
    }

    fun player(
        silence: Duration = 20.seconds,
        version: Int = LINK_VERSION,
        on: Air? = null,
        handshake: Duration = 10.seconds,
        battles: Boolean = true,
        gone: Duration = 30.seconds,
    ) = Player(here, silence, version, on, handshake, battles, gone).also { players += it }

    fun launchIn(listen: suspend () -> Unit) = here.launch { listen() }

    fun end() {
        players.forEach {
            it.app.sharing.stop()
            it.app.sharing.leave()
        }
        here.cancel()
    }
}

internal fun evening(play: suspend Evening.() -> Unit) = runBlocking {
    val evening = Evening()
    evening.begin(this)
    try {
        withTimeout(60.seconds) { evening.play() }
    } finally {
        evening.end()
    }
}

internal fun assertSame(one: Player, other: Player) {
    assertEquals(one.file(), other.file())
    assertEquals(one.shown.log, other.shown.log)
    assertEquals(one.shown.game, other.shown.game)
}

/** An evening on one network where devices see each other. */
internal fun seeingEachOther(play: suspend Evening.(Air) -> Unit) = evening { play(Air()) }

/** The first of them hosts, the others have joined. */
internal suspend fun Evening.table(count: Int, on: Air): List<Player> {
    val host = player(on = on)
    val code = host.share()
    return listOf(host) + List(count - 1) { player(on = on).also { it.join(host, code) } }
}

internal suspend fun Evening.joinedPair(): Pair<Player, Player> {
    val host = player()
    val guest = player()
    guest.join(host, host.share())
    return host to guest
}
