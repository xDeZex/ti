package orrery.app

import java.util.logging.Level
import kotlin.math.abs
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okio.ByteString
import okio.IOException
import orrery.game.GameId
import orrery.game.SeatId
import orrery.game.log.Command
import orrery.store.Clock
import orrery.store.GameFiles
import orrery.store.Membership
import orrery.store.MembershipFile
import orrery.store.Role
import orrery.store.hashOf
import orrery.sync.Copy
import orrery.sync.GuestStep
import orrery.sync.Host
import orrery.sync.HostKey
import orrery.sync.HostStep
import orrery.sync.JoinCode
import orrery.sync.LINK_VERSION
import orrery.sync.Reign
import orrery.sync.sendable

private const val CODE_BYTES = 5
private const val SALT_BYTES = 16
private const val ID_BYTES = 8

/** More than a device has, and few enough to try one after the other. */
private const val MOST_ADDRESSES = 8

/** In milliseconds. Less than this is not worth writing down again, and nobody sees it on a clock. */
private const val SHIFTED = 100

private const val NOT_CONNECTED = "Not connected to the other device."
private const val AGAIN = " The game shows as it was and takes no taps. It connects again by itself."
private const val SHUT_OUT = "The device that shares the game is there but does not let this one in. It may have a " +
    "new code: scan its QR code again. Until then the game shows as it was and takes no taps."
private const val DISCONNECTED = "Disconnected. The game shows as it was and takes no taps. It connects again " +
    "when Orrery is opened next."
private const val NOT_AGAIN = " The game shows as it was and takes no taps. To go on with it on this device alone, " +
    "choose Leave under Several devices."
internal const val NO_CODE = "That is not a code: it has eight letters and digits, as in K7QM-2XRP."
private const val NOT_HOSTED =
    "This device could not go on sharing the game, so what is done here reaches nobody yet. " +
        "It tries again by itself."
private const val CUT_OFF = "The connection to all other devices is lost. If they play on, it is this device that is " +
    "cut off: look at its Wi-Fi before you go on."
private const val KEPT =
    "This device's copy had gone another way than the game of the others, so it is kept beside it, " +
        "as this device's version under All games."
private const val UNKNOWN = "Orrery can no longer read which games are shared, and this one may be another device's."

/**
 * What sharing a game takes from the platform.
 *
 * @property scope on the main thread, where all state changes
 * @property io for what blocks: the network, and keys that are slow to make on purpose
 * @property secret so many random bytes that nobody can guess
 * @property battles whether a battle is shared too; an app before that takes no notice of any
 * @property beat how often a joined device lets the host hear from it
 * @property silence how long either side hears nothing before the connection counts as lost
 * @property handshake how long a device has to show that it has the code
 * @property soon how long a joined device waits before it first looks for its host again; each wait is twice the last
 * @property late the longest of these waits
 * @property notice how long the host's screen says that a device could not join
 * @property version of the handshake this app speaks
 * @property nearby where a host announces itself and is looked for
 * @property slow how long a tap may be without an answer before the screen says that it waits
 * @property calm the longest wait for the host while the app is kept running out of sight
 * @property gone how long the host has to be gone before another device is offered to take its place
 */
class SharingMeans(
    val scope: CoroutineScope,
    val io: CoroutineDispatcher,
    val network: Network,
    val secret: (bytes: Int) -> ByteString,
    val beat: Duration = 4.seconds,
    val silence: Duration = 12.seconds,
    val handshake: Duration = 10.seconds,
    val soon: Duration = 500.milliseconds,
    val late: Duration = 15.seconds,
    val notice: Duration = 1.minutes,
    val version: Int = LINK_VERSION,
    val nearby: Nearby = Nearby.None,
    val calm: Duration = 1.minutes,
    val slow: Duration = 1.seconds,
    val battles: Boolean = true,
    val gone: Duration = 30.seconds,
)

/**
 * One game on several devices (docs/SYNC.md). Call it from the main thread. What this device is to a game is in
 * [members], and holds until somebody ends it: a game that is hosted or followed is so again whenever it is opened.
 * For any other game this opens no socket and starts nothing, and the session goes on as if it were not there.
 *
 * @param device this device's own time, [clock] the time of the open game
 * @param means null where no game can be shared
 * @param combat has the battle of the open game, which is shared along with it
 * @param onJoined hears that the game somebody asked to join is open, and whether it was open before
 */
class Sharing(
    private val session: GameSession,
    private val files: GameFiles,
    private val members: MembershipFile,
    private val device: Clock,
    private val clock: Clock,
    private val means: SharingMeans?,
    private val combat: Combatants,
    private val onJoined: (id: GameId, wasOpen: Boolean) -> Unit,
) : SharingActs {
    private val _state = MutableStateFlow<SharingState>(SharingState.Alone())
    override val state: StateFlow<SharingState> = _state.asStateFlow()

    /** Under way to [HostSide], which it becomes. */
    private var opening: Job? = null

    /** It came to nothing by itself, and [opening] waits for the next attempt. */
    private var resting = false
    private var hosting: HostSide? = null

    /** While this device hosts, looks whether another one hosts the same game. */
    private var rivals: Job? = null

    /** The connection to such a one, on which it turns out which of the two goes on. */
    private var rival: GuestSide? = null
    private val meeting = Mutex()

    /** Where one was that took over from this host, as a device that knows of it says. */
    private val later = MutableStateFlow(emptyList<String>())

    /** While this device hosts, since when the game had no host before it took over; null when it always had one. */
    private var hostlessSince: Long? = null

    /** The question about that time has been answered. An act from before it puts the question again. */
    private var isLostAnswered = false

    /** Others have been connected to the game that is hosted, or may have been. */
    private var others = false

    /** A connection to a host, or an attempt at one. */
    private var following: GuestSide? = null

    /** An attempt to join a game with a [code] that somebody typed or scanned. */
    private class Wanted(val side: GuestSide, val code: JoinCode)

    /** Goes on beside [following], which is let go of only once the other host has let this device in. */
    private var wanted: Wanted? = null

    /** While there is no connection, waits until the host has been gone for long. */
    private var missing: Job? = null

    /** While there is no connection, waits for the next attempt. */
    private var waiting: Job? = null

    /** While there is no connection, looks on the network for whoever hosts the game now. */
    private var looking: Job? = null

    /** What [looking] sees now, and what of it has been tried. Only the sealed channel tells whether it is the host. */
    private var found = emptyList<String>()
    private var tried = emptyList<String>()

    /** Attempts since there last was a connection that held. */
    private var tries = 0

    /** What the game says of taps that may not have counted, until it is connected again. */
    private var uncertain = ""

    /** How many screens show the app: one, or none while it is in the background. */
    private val screens = MutableStateFlow(0)

    /** Whether the service keeps the app running, which lets it go on looking out of sight. */
    private val kept = MutableStateFlow(false)
    val keptRunning: StateFlow<Boolean> = kept.asStateFlow()

    /** Whether the app is visible. */
    val seen: Flow<Boolean> = screens.map { it > 0 }.distinctUntilChanged()

    /** What this device is to the game [id], and how far that game's time is ahead of this device's. */
    private class Standing(val id: GameId, var member: Membership, var offset: Long = member.offset)

    private var last: Standing? = null

    /** Of the open game; null for one that was started since. */
    private val standing: Standing? get() = last?.takeIf { it.id == session.state.value?.id }

    /**
     * How far the time of the open game is ahead of this device's. It stays after the connection has gone, or the clocks
     * of the game would jump.
     */
    val offset: Long get() = standing?.offset ?: 0

    /** Others play along on this device's connection, or are about to. */
    val busy: Boolean
        get() = when (val now = _state.value) {
            is SharingState.Alone -> opening?.isActive == true
            is SharingState.Following -> now.connected || now.joining
            is SharingState.Hosting, SharingState.Joining -> true
        }

    /**
     * Opens a game of this device as what it is to it, from the first moment on: one that another device has takes no
     * acts until it is connected. False as in [GameSession.open]; then all is as it was.
     */
    fun open(id: GameId): Boolean {
        val member = members.of(id)
        val opened = when (member.role) {
            Role.None, Role.Hosts -> session.open(id)

            Role.Follows ->
                session.open(id, Followed(), if (member.newCode) HAS_NEW_CODE else NOT_CONNECTED + AGAIN)

            Role.Unknown -> session.open(id, Followed(), UNKNOWN + NOT_AGAIN)
        }
        if (!opened) return false
        rest()
        endOpening()
        hostlessSince = null
        last = Standing(id, member)
        combat.shared?.open(id)
        _state.value = when (member.role) {
            Role.None, Role.Hosts -> alone()

            Role.Follows -> unconnected()

            Role.Unknown ->
                SharingState.Following(connected = false, trying = false, canTakeOver = false, unknown = true)
        }
        when (member.role) {
            Role.Hosts -> hostAgain()

            Role.Follows -> {
                miss()
                tryAgain(atOnce = true)
            }

            Role.None, Role.Unknown -> Unit
        }
        return true
    }

    /**
     * To be running while the app can be seen. Without it nothing is looked for again. What was lost meanwhile is
     * looked for at once.
     */
    suspend fun whileSeen(): Nothing {
        screens.value++
        try {
            refresh()
            if (standing?.member?.role == Role.Hosts) hostAgain()
            awaitCancellation()
        } finally {
            screens.value--
        }
    }

    /** Says whether the app is kept running while it cannot be seen; then it counts as seen, at a calmer pace. */
    fun keep(running: Boolean) {
        kept.value = running
        if (!running && screens.value == 0) closeDoor()
    }

    /** What nobody sees and nothing keeps running lets nobody in. The game stays hosted, and is so again when seen. */
    private fun closeDoor() {
        val now = _state.value as? SharingState.Hosting ?: return
        if (hosting == null) return
        val since = hostlessSince
        endHosting()
        hostlessSince = since
        _state.value = now.copy(addresses = emptyList(), guests = 0, notice = null, parted = false)
        hostAgain()
    }

    private val seenOrKept = combine(screens, kept) { screens, kept -> screens > 0 || kept }

    private suspend fun seen() {
        seenOrKept.first { it }
    }

    /** Shares the open game. Nothing while one is shared or joined. */
    override fun host() {
        if (_state.value !is SharingState.Alone || (opening?.isActive == true && !resting)) return
        endOpening()
        val open = session.state.value
        when {
            means == null -> _state.value = SharingState.Alone("This device cannot share a game.")

            open == null -> _state.value = SharingState.Alone("Open the game to share first.")

            open.readOnly -> _state.value = SharingState.Alone("This game cannot be changed, so it cannot be shared.")

            // It is one that this device goes on sharing: a failure is said in the game, and tried again.
            standing?.member?.role == Role.Hosts -> hostAgain()

            else -> opening = means.scope.launch { share(open.id, means) }
        }
    }

    /** Goes on hosting the open game, unless that is under way. */
    private fun hostAgain() {
        val id = session.state.value?.id
        val waits = _state.value is SharingState.Alone || (_state.value is SharingState.Hosting && hosting == null)
        if (means == null || id == null || !waits || (opening?.isActive == true && !resting)) return
        endOpening()
        opening = means.scope.launch {
            var wait = means.soon
            while (true) {
                seen()
                if (session.state.value?.id != id || share(id, means)) break
                session.tell(NOT_HOSTED)
                resting = true
                delay(wait)
                resting = false
                wait = minOf(wait * 2, means.late)
            }
            session.withdraw(NOT_HOSTED)
        }
    }

    private fun endOpening() {
        opening?.cancel()
        resting = false
    }

    /** False when another attempt may do. */
    private suspend fun share(id: GameId, means: SharingMeans): Boolean {
        var door: Door? = null
        try {
            val known = members.of(id)
            val code = JoinCode.parse(known.code) ?: JoinCode.of(means.secret(CODE_BYTES))
            val addresses = withContext(means.io) {
                means.network.listen(known.port).also { door = it }.addresses
            }
            val key = withContext(means.io) { HostKey(code, means.secret(SALT_BYTES)) }
            val listening = door ?: return true
            // From here to the end no tap can come in between.
            if (session.state.value?.takeUnless { it.readOnly }?.id != id) {
                notHosted(problem = null)
                return true
            }
            val lines = files.lines(id)
            if (!sendable(lines)) {
                notHosted("The game cannot be shared: it is too long.")
                return true
            }
            // Again, because who plays here may have been said since.
            val before = members.of(id)
            val reign = Reign(maxOf(before.term, 1), before.host.ifEmpty { means.secret(ID_BYTES).hex() })
            val member = Membership(
                Role.Hosts,
                code.toString(),
                reign.term,
                reign.host,
                before.offset,
                addresses,
                listening.port,
                before.claims,
                common = before.common,
                commonWith = before.commonWith,
            )
            members.put(id, member)
            combat.shared?.open(id)
            combat.share(id)
            last = Standing(id, member, offset)
            val tag = NearbyTag.of(id, means.secret(ID_BYTES))
            val side = HostSide(
                session = session,
                host = Host(
                    id,
                    reign,
                    lines,
                    ::hashOf,
                    addresses,
                    means.battles,
                    before.common,
                    before.commonWith,
                ),
                door = listening.announced(means.nearby, tag),
                key = key,
                clock = clock,
                means = means,
                onGuests = { showGuests() },
                onClaimed = ::claimedElsewhere,
                onBattle = { from, said -> combat.shared?.told(from, said) },
                onBroken = { stop(it) },
                onLater = { later.value = it },
                onDeserted = { session.keepTelling(CUT_OFF) },
                onTaken = ::caughtUp,
            )
            door = null
            hosting = side
            session.shared = Hosted()
            others = before.role == Role.Hosts
            // After an attempt that came to nothing the state no longer has it.
            val shown = _state.value
            val unanswered = hostlessSince.takeUnless { isLostAnswered }
            val lostAt = if (shown is SharingState.Hosting) shown.lostAt else unanswered
            _state.value =
                SharingState.Hosting(code.toString(), addresses, guests = 0, deserted = others, lostAt = lostAt)
            session.withdraw(NOT_HOSTED)
            showClaims()
            rivals = means.scope.launch {
                launch { meetRivals(id, code, tag, means) }
                launch { meetLater(code, means) }
            }
            return true
        } catch (e: IOException) {
            // It may have failed just before it was cancelled, and would still come here.
            currentCoroutineContext().ensureActive()
            logger.log(Level.WARNING, "The game cannot be shared", e)
            notHosted("The game cannot be shared: ${e.message ?: "no network"}.")
            return false
        } finally {
            door?.close()
        }
    }

    /** Not for one that was cancelled: whoever did that has said already what holds now. */
    private fun notHosted(problem: String?) {
        session.shared = null
        _state.value = alone(problem)
    }

    /** As what this device is to the open game has it. */
    private fun alone(problem: String? = null) =
        SharingState.Alone(problem, hosts = standing?.member?.role == Role.Hosts)

    private fun showGuests() {
        val side = hosting ?: return
        val shown = _state.value as? SharingState.Hosting ?: return
        if (side.guests > 0) {
            others = true
            session.withdraw(CUT_OFF)
        }
        _state.value =
            shown.copy(
                guests = side.guests,
                notice = side.notice,
                deserted = others && side.guests == 0,
                parted = side.parted != null,
            )
    }

    /**
     * Two devices may host one game: an old host that is back does not know that another took over, and two may have
     * taken over at once. Neither hears of it from its own guests, so each looks for the other and connects to it as a
     * guest would. The channel then tells both reigns, and the one with the lower gives way, whoever connected.
     */
    private suspend fun meetRivals(id: GameId, code: JoinCode, tag: String, means: SharingMeans) =
        means.nearby.hostsOf(id, seen) { hosts ->
            keepMeeting(hosts.filter { it.tag != tag }.flatMap { it.addresses }, code, means)
        }

    /**
     * A guest that knows a later host may be the only one that tells. That host may be gone for good, too, so this one
     * goes on until the other has answered, and asks for it now and then.
     */
    private suspend fun meetLater(code: JoinCode, means: SharingMeans) =
        combine(later, seen) { addresses, seen -> if (seen) addresses else emptyList() }
            .distinctUntilChanged()
            .collectLatest { keepMeeting(it, code, means) }

    private suspend fun keepMeeting(addresses: List<String>, code: JoinCode, means: SharingMeans) {
        var wait = means.soon
        while (true) {
            // An announcement of this device's last process may still be about.
            val own = (_state.value as? SharingState.Hosting)?.addresses.orEmpty().toSet()
            val others = addresses - own
            if (others.isEmpty()) break
            meeting.withLock { meet(others.take(MOST_ADDRESSES), code, means) }
            delay(wait)
            wait = minOf(wait * 2, means.late)
        }
    }

    /** Returns when that has come to nothing. If the other one goes on as the host, this ends with [endHosting]. */
    private suspend fun meet(addresses: List<String>, code: JoinCode, means: SharingMeans) {
        val nothing = Job()
        val side = guestSide(addresses, code, means, asked = false) {
            if (rival == null) over(it) else nothing.complete()
        }
        rival = side
        try {
            side.connect(addresses, code) { known(code) }
            nothing.join()
        } finally {
            if (rival === side) endRival()
        }
    }

    private fun endRival() {
        rival?.end()
        rival = null
    }

    /** With [successor] the others are told that the game goes on there. */
    private fun endHosting(successor: List<String>? = null, newCode: Boolean = false) {
        rivals?.cancel()
        rivals = null
        endRival()
        later.value = emptyList()
        hostlessSince = null
        hosting?.end(successor, newCode)
        hosting = null
    }

    /**
     * What another device had beyond this host's game is in it now. An act made after this device lost the host shows that
     * the game had one; otherwise the time without is asked about anew, because an answer to the question as it was put
     * before that act counts for nothing.
     */
    private fun caughtUp() {
        val common = hosting?.common
        standing?.member?.let { if (common != null && common != it.common) keep(it.copy(common = common)) }
        val now = _state.value as? SharingState.Hosting ?: return
        val last = session.state.value?.log?.records?.lastOrNull()?.at ?: return
        hostlessSince = hostlessSince?.takeIf { it >= last }
        isLostAnswered = false
        _state.value = now.copy(lostAt = hostlessSince)
    }

    override fun takeOver() {
        val now = _state.value as? SharingState.Following ?: return
        val open = standing ?: return
        val means = means ?: return
        if (!now.canTakeOver) return
        try {
            if (files.load(open.id).readOnly) {
                sayCutOff(
                    "This Orrery cannot read all of the game, so it cannot share it. Update Orrery on this device.",
                    now.trying,
                )
                return
            }
            members.put(
                open.id,
                open.member.copy(
                    role = Role.Hosts,
                    term = open.member.term + 1,
                    host = means.secret(ID_BYTES).hex(),
                    offset = open.offset,
                    addresses = emptyList(),
                    port = 0,
                    lostAt = 0,
                    common = files.lines(open.id).size,
                    commonWith = open.member.commonWith.ifEmpty { open.member.host },
                ),
            )
        } catch (e: IOException) {
            logger.log(Level.WARNING, "Taking over is not saved", e)
            sayCutOff("This device could not save that it shares the game now.", now.trying)
            return
        }
        val lost = open.member.lostAt.takeIf { it > 0 }
        combat.takeOver(open.id)
        rest()
        // Opened anew, because a game without its host takes no acts. That is no leaving.
        session.shared = null
        if (!session.open(open.id, Hosted())) return session.close()
        last = Standing(open.id, members.of(open.id))
        hostlessSince = lost
        isLostAnswered = false
        // Said before the door is open: in between the game is not one of this device alone, for which nothing would
        // keep the app running.
        _state.value = SharingState.Hosting(open.member.code, addresses = emptyList(), guests = 0, lostAt = lost)
        hostAgain()
    }

    override fun settle(here: Boolean) {
        val side = hosting ?: return
        val other = side.parted ?: return
        if (here) side.replaceParted() else giveWay(other)
    }

    /** Follows whoever has the game under an earlier reign. What was played here since is kept when that one lets it in. */
    private fun giveWay(other: HostStep.Parted) {
        val open = standing ?: return
        val member = Membership(
            Role.Follows,
            open.member.code,
            other.reign.term,
            other.reign.host,
            open.offset,
            other.at,
            claims = open.member.claimsAsFollower(),
            // Until the other one is reached, what is here is still the game that this device hosted.
            commonWith = open.member.host,
        )
        try {
            members.put(open.id, member)
        } catch (e: IOException) {
            logger.log(Level.WARNING, "Giving way is not saved", e)
            session.tell("This device could not save that it follows the other one, so it still shares its game.")
            return
        }
        endHosting()
        session.shared = null
        if (!open(open.id)) session.close()
    }

    override fun newCode() {
        val means = means ?: return
        val open = standing ?: return
        if (hosting == null) return
        val member = open.member.copy(code = JoinCode.of(means.secret(CODE_BYTES)).toString())
        try {
            members.put(open.id, member)
        } catch (e: IOException) {
            logger.log(Level.WARNING, "The new code is not saved", e)
            session.tell("The new code could not be saved, so the old one still holds.")
            return
        }
        open.member = member
        endHosting(newCode = true)
        _state.value = SharingState.Hosting(member.code, addresses = emptyList(), guests = 0)
        hostAgain()
    }

    override fun askedForLost() {
        val now = _state.value
        isLostAnswered = true
        if (now is SharingState.Hosting) _state.value = now.copy(lostAt = null)
    }

    override fun refresh() {
        val side = hosting ?: return
        val means = means ?: return
        means.scope.launch {
            val now = try {
                withContext(means.io) { side.door.addresses }
            } catch (e: IOException) {
                logger.log(Level.INFO, "This device does not know its addresses", e)
                return@launch
            }
            val shown = _state.value as? SharingState.Hosting
            if (hosting !== side || shown == null || shown.addresses == now) return@launch
            _state.value = shown.copy(addresses = now)
            // What a host of before is told, should this one reach it first.
            standing?.let { keep(it.member.copy(addresses = now)) }
            side.moved(now)
        }
    }

    /** Stops hosting. The others are told and keep the game. */
    override fun stop() {
        val member = standing?.member
        val failure = if (member?.role == Role.Hosts) keep(member.copy(role = Role.None)) else null
        val problem = failure?.let {
            "Sharing has stopped, but this device could not save that: " +
                "${it.message ?: "the file cannot be written"}. It shares the game again when the game is opened next."
        }
        stop(problem)
        session.withdraw(CUT_OFF)
        problem?.let(session::tell)
    }

    /** With a [problem] the game is hosted again when it is opened next, or the app comes to the front. */
    private fun stop(problem: String?) {
        endOpening()
        if (hosting == null && _state.value !is SharingState.Hosting) {
            // Nothing is open, but it was being tried: that ends here, and what was said of it.
            if ((_state.value as? SharingState.Alone)?.hosts == true) {
                session.withdraw(NOT_HOSTED)
                _state.value = alone(problem)
            }
            return
        }
        session.shared = null
        endHosting()
        _state.value = alone(problem)
    }

    /**
     * Follows the game that is shared at the first of [addresses] that lets this device in with [code], and opens it.
     * The game that was open, and its host, are let go of when the other one is there. Nothing while this device hosts.
     */
    override fun join(addresses: List<String>, code: String) {
        val parsed = JoinCode.parse(code)
        val now = _state.value
        if (now is SharingState.Hosting) return
        if (now is SharingState.Following && now.connected && parsed != null && follows(parsed)) {
            // It is there already, or was faster by itself than whoever typed.
            cancelJoin()
            standing?.let { onJoined(it.id, true) }
            return
        }
        endOpening()
        endWanted()
        when {
            means == null -> notJoined("This device cannot join a game.")

            parsed == null -> notJoined(NO_CODE)

            else -> {
                _state.value = when (now) {
                    is SharingState.Following -> now.copy(joining = true, problem = null)
                    else -> SharingState.Joining
                }
                ask(addresses.map(String::trim), parsed, means)
            }
        }
    }

    /** Whether [code] is that of the open game, which another device hosts. */
    fun follows(code: JoinCode): Boolean =
        standing?.member?.let { it.role == Role.Follows && it.code == code.toString() } == true

    /** For somebody who did. */
    private fun ask(addresses: List<String>, code: JoinCode, means: SharingMeans) {
        lateinit var side: GuestSide
        side = guestSide(addresses, code, means, asked = true) {
            if (wanted?.side === side) notJoined(it.words) else over(it)
        }
        wanted = Wanted(side, code)
        side.connect(addresses, code) { known(code) }
    }

    private fun endWanted() {
        wanted?.side?.end()
        wanted = null
    }

    override fun cancelJoin() {
        val now = _state.value
        if (!now.joining) return
        endWanted()
        _state.value = if (now is SharingState.Following) now.copy(joining = false) else alone()
        if (standing?.member?.role == Role.Hosts) hostAgain()
    }

    /** By itself, to the host of the open game. */
    private fun connect(addresses: List<String>, code: JoinCode, means: SharingMeans) {
        val side = guestSide(addresses, code, means, asked = false, onOver = ::over)
        following = side
        side.connect(addresses, code) { known(code) }
    }

    /** [asked] is whether somebody did, and not this device by itself. */
    private fun guestSide(
        addresses: List<String>,
        code: JoinCode,
        means: SharingMeans,
        asked: Boolean,
        onOver: (GuestSide.End) -> Unit,
    ) = GuestSide(
        session = session,
        files = files,
        device = device,
        means = means,
        // Leaving takes the code away: what is played after that is a game of this device alone.
        shares = { members.of(it).code.isNotEmpty() },
        onJoined = { step, address ->
            val known = listOf(address) + addresses
            // This device may get there by itself while it still tries what somebody typed.
            val awaited = asked || wanted?.code == code
            joined(step, code, known, asked).also { if (it != null && awaited) onJoined(step.game, it) } != null
        },
        onOffset = ::shifted,
        onReachable = ::reachable,
        onClaimed = ::claimedElsewhere,
        onBattle = ::battleHeard,
        onWaiting = ::waits,
        onOver = onOver,
    )

    /** What this device says of the open game to whoever has let it in with [code]. */
    private fun known(code: JoinCode): GuestSide.Known {
        val member = standing?.member
        val reign = member?.reign(code)
        return GuestSide.Known(copyOfOpenGame(), reign, if (reign == null) emptyList() else member.addresses)
    }

    /** Null as well under another [code]: that is another sharing, which counts for itself. */
    private fun Membership.reign(code: JoinCode) =
        if (role in setOf(Role.Follows, Role.Hosts) && this.code == code.toString()) Reign(term, host) else null

    private fun copyOfOpenGame(): Copy? {
        val id = session.state.value?.id ?: return null
        return try {
            files.lines(id).takeIf { it.isNotEmpty() }?.let { Copy(id, it.size, hashOf(it)) }
        } catch (e: IOException) {
            logger.log(Level.WARNING, "The open game cannot be read", e)
            null
        }
    }

    /**
     * The host's game is complete, and is saved and opened. Whether it was open before, and null when it cannot be shown.
     * If somebody [asked] for it, whatever was followed until now is let go of.
     */
    private fun joined(step: GuestStep.Joined, code: JoinCode, known: List<String>, asked: Boolean): Boolean? {
        val before = members.of(step.game)
        val later = before.reign(code)?.let { if (before.role == Role.Hosts) it >= step.reign else it > step.reign }
        if (later == true) throw GuestSide.Failure(GuestSide.OUTDATED, GuestSide.Next.TryAgain)
        val told = if (before.code == code.toString()) before.addresses else emptyList()
        val member = Membership(
            Role.Follows,
            code.toString(),
            step.reign.term,
            step.reign.host,
            before.offset,
            (known + told).distinct().take(MOST_ADDRESSES),
            claims = before.claimsAsFollower(),
            battles = step.battles,
        )
        // First of all, so that whenever this process ends, the file is not taken for a game of this device's own.
        members.put(step.game, member)
        try {
            save(step, before)
        } catch (e: IOException) {
            if (before.role != Role.Unknown) members.put(step.game, before)
            throw e
        }
        val wasOpen = session.state.value?.id == step.game
        // The game followed until now is let go of.
        if (!wasOpen) noteLoss()
        rival?.let {
            following = it
            rival = null
        }
        endHosting(successor = member.addresses)
        // The session is opened anew on what the file holds now, and must not take that for leaving.
        val left = session.shared
        session.shared = null
        if (!session.open(step.game, Followed())) {
            session.shared = if (wasOpen) Followed() else left
            // Its file has gone on from what is shown.
            if (wasOpen) session.freeze(GuestSide.NOT_SHOWN)
            return null
        }
        if (step.apart) session.tell(KEPT)
        if (asked) {
            val side = wanted?.side
            wanted = null
            rest()
            following = side
        } else if (wanted?.code == code) {
            endWanted()
        }
        missing?.cancel()
        stopLooking()
        val goesOn =
            standing?.id == step.game && before.role == Role.Follows && before.code == member.code && !step.apart
        if (goesOn && member.battles) combat.share(step.game)
        last = Standing(step.game, member)
        combat.shared?.open(step.game)
        // What this device knew was of another sharing, or of a game that went another way.
        if (before.code != member.code || step.apart) combat.shared?.forget()
        uncertain = ""
        _state.value = SharingState.Following(connected = true, joining = wanted != null)
        // One that breaks off at once each time is not to be tried ever faster.
        waiting = means?.scope?.launch {
            delay(means.late)
            tries = 0
        }
        return wasOpen
    }

    /**
     * Puts what came into the file. A version of this device's own is kept first, so that whenever the process dies there
     * are both or the one that was; joining again then finds what is kept already.
     */
    private fun save(step: GuestStep.Joined, before: Membership) {
        when {
            step.apart -> {
                val own = files.keepOwnVersion(step.game)
                val there = members.of(own)
                // The times in it are those of the game, not of this device.
                if (there.role == Role.Unknown || there == Membership()) {
                    members.put(own, Membership(offset = before.offset, claims = before.claims))
                }
                files.replace(step.game, step.missing)
            }

            step.had == 0 -> files.create(step.game, step.missing)

            step.missing.isNotEmpty() -> files.append(step.game, step.missing)
        }
    }

    private fun waits(isWaiting: Boolean) {
        val now = _state.value as? SharingState.Following ?: return
        if (now.connected && now.waiting != isWaiting) _state.value = now.copy(waiting = isWaiting)
    }

    private fun shifted(offset: Long) {
        val now = standing ?: return
        now.offset = offset
        if (abs(offset - now.member.offset) >= SHIFTED) keep(now.member.copy(offset = offset))
    }

    /** The address that led to the host stays in front: what the host knows of itself may lead nowhere from here. */
    private fun reachable(addresses: List<String>) {
        val member = standing?.member ?: return
        val known = (member.addresses.take(1) + addresses).distinct().take(MOST_ADDRESSES)
        if (known != member.addresses) keep(member.copy(addresses = known))
    }

    /** Of the open game, what sharing can go on without. Gives why it is not saved, null when it is. */
    private fun keep(member: Membership): IOException? {
        val open = standing ?: return null
        open.member = member
        return try {
            members.put(open.id, member)
            null
        } catch (e: IOException) {
            logger.log(Level.WARNING, "How the game is shared is not saved", e)
            e
        }
    }

    /** Before the connection counts as gone, whoever ended it: from now on this device knows of no host. */
    private fun noteLoss() {
        val connected = (_state.value as? SharingState.Following)?.connected == true
        if (connected) standing?.let { keep(it.member.copy(lostAt = clock.now())) }
    }

    /** A connection has ended, or an attempt at one that this device made by itself. */
    private fun over(end: GuestSide.End) {
        following = null
        val now = _state.value as? SharingState.Following
        when {
            now?.connected == true -> {
                uncertain = undecidedWith(end.undecided)
                noteLoss()
                cutOff(end)
            }

            end.next == GuestSide.Next.AskForCode -> {
                // A host that said so itself has been heard: a refusal adds nothing to it.
                if (now?.newCode != true) session.freeze(SHUT_OUT + uncertain)
                tryAgain()
            }

            end.next == GuestSide.Next.TryAgain -> {
                // Whoever refused is not there any more. Else nothing is new, and the game says already how it stands.
                if (session.state.value?.problem == SHUT_OUT + uncertain) sayCutOff(NOT_CONNECTED, trying = true)
                tryAgain()
            }

            else -> cutOff(end)
        }
    }

    /** In the game, which shows as it was and takes no taps because of [why]. */
    private fun sayCutOff(why: String, trying: Boolean) =
        session.freeze(why + (if (trying) AGAIN else NOT_AGAIN) + uncertain)

    private fun undecidedWith(taps: Int) = undecided(taps + (combat.shared?.undecided ?: 0))

    private fun cutOff(end: GuestSide.End) {
        val trying = end.next != GuestSide.Next.GiveUp
        val before = (_state.value as? SharingState.Following)?.takeIf { !it.connected }
        if (end.next == GuestSide.Next.NewCode) {
            standing?.let { keep(it.member.copy(newCode = true)) }
            session.freeze(end.words + uncertain)
        } else {
            sayCutOff(end.words, trying)
        }
        _state.value = unconnected(trying, joining = wanted != null, long = before?.long == true)
        if (before == null) miss()
        if (trying) tryAgain() else stopLooking()
    }

    /** Following the open game without a connection to its host. */
    private fun unconnected(
        trying: Boolean = true,
        joining: Boolean = false,
        long: Boolean = false,
    ): SharingState.Following {
        // Its host shares on under a new code, so taking its place would leave two games.
        val newCode = standing?.member?.newCode == true
        return SharingState.Following(
            connected = false,
            trying = trying,
            joining = joining,
            canTakeOver = !newCode,
            long = long,
            newCode = newCode,
        )
    }

    /** From now on the host is gone, and once it has been for long the state says so. */
    private fun miss() {
        val means = means ?: return
        missing?.cancel()
        missing = means.scope.launch {
            delay(means.gone)
            val now = _state.value as? SharingState.Following ?: return@launch
            if (!now.connected) _state.value = now.copy(long = true)
        }
    }

    /** What somebody asked to join came to nothing. A game that was followed before that still is, as it was. */
    private fun notJoined(why: String) {
        val isOwnHost = wanted?.code?.let(::follows) == true
        wanted = null
        val now = _state.value
        // Its link is opened from inside the game, and leaves it on the screen.
        if (isOwnHost && now is SharingState.Following && now.canTakeOver) {
            sayCutOff(why, now.trying)
        }
        _state.value =
            if (now is SharingState.Following) now.copy(problem = why, joining = false) else alone(why)
        if (standing?.member?.role == Role.Hosts) hostAgain()
    }

    /** Looks for the host of the open game, which this device follows, when its time has come. */
    private fun tryAgain(atOnce: Boolean = false) {
        val means = means ?: return
        val id = standing?.id ?: return
        waiting?.cancel()
        if (atOnce) tries = 0
        if (looking == null) looking = means.scope.launch { means.nearby.hostsOf(id, seenOrKept, ::sighted) }
        waiting = means.scope.launch {
            if (!atOnce && tried.containsAll(found)) pause(means)
            seen()
            val member = standing?.member ?: return@launch
            val code = JoinCode.parse(member.code) ?: return@launch
            tried = found
            val addresses = inTurn(member.addresses, found)
            if (addresses.isEmpty()) tryAgain() else connect(addresses, code, means)
        }
    }

    /** What led to the host before comes first, and then one of each, so that false announcements hold up nobody for long. */
    private fun inTurn(known: List<String>, found: List<String>) = (0 until maxOf(known.size, found.size))
        .flatMap { listOfNotNull(known.getOrNull(it), found.getOrNull(it)) }
        .distinct()

    /** These say that they host the open game, which has no connection: whoever took over, or its host at a new address. */
    private fun sighted(hosts: List<NearbyHost>) {
        found = hosts.flatMap { it.addresses }.distinct().take(MOST_ADDRESSES)
        // One that went away and came back is news.
        tried = tried.filter { it in found }
        if (following == null && !tried.containsAll(found)) tryAgain(atOnce = true)
    }

    private fun stopLooking() {
        looking?.cancel()
        looking = null
        found = emptyList()
        tried = emptyList()
    }

    /** Ends early when the app comes to the front, and for nothing else: a kept app is out of sight all along. */
    private suspend fun pause(means: SharingMeans) {
        val longest = if (screens.value == 0 && kept.value) means.calm else means.late
        val wait = minOf(means.soon * (1 shl tries), longest)
        if (wait < longest) tries++
        val cameBack = withTimeoutOrNull(wait) {
            screens.first { it == 0 }
            screens.first { it > 0 }
        }
        if (cameBack != null || (screens.value == 0 && !kept.value)) tries = 0
    }

    /** Ends what is under way to a host. */
    private fun rest() {
        endWanted()
        missing?.cancel()
        waiting?.cancel()
        waiting = null
        stopLooking()
        following?.end()
        following = null
    }

    /**
     * Lets go of the host until the app is opened again. The game is still followed, so nothing is lost: what the
     * button of the ongoing notification does.
     */
    fun disconnect() {
        val now = _state.value as? SharingState.Following ?: return
        val means = means ?: return
        if (!now.trying) return
        if (now.connected) uncertain = undecidedWith(following?.undecided ?: 0)
        noteLoss()
        rest()
        val off = unconnected(trying = false)
        // The way back is the new code, not opening the app again.
        session.freeze((if (off.newCode) HAS_NEW_CODE else DISCONNECTED) + uncertain)
        _state.value = off.copy(canTakeOver = false)
        waiting = means.scope.launch {
            // Out of sight and back again, also when the button was pressed over the app.
            screens.first { it == 0 }
            screens.first { it > 0 }
            _state.value = unconnected(joining = wanted != null)
            miss()
            tryAgain(atOnce = true)
        }
    }

    /** Follows no more. The game stays, as one of this device alone. */
    override fun leave() {
        (_state.value as? SharingState.Following)?.let(::leave)
    }

    private fun leave(now: SharingState.Following) {
        val id = session.state.value?.id ?: return
        // Without the code: whoever shares this copy on shares another game than the one it was.
        val alone = Membership(offset = offset, claims = standing?.member?.claims)
        try {
            members.put(id, alone)
        } catch (e: IOException) {
            // Acts made now would be taken for the other device's after a restart.
            logger.log(Level.WARNING, "Leaving is not saved", e)
            val why = "This device could not save that it leaves: ${e.message ?: "the file cannot be written"}."
            if (now.connected) session.tell(why) else session.freeze(why + uncertain)
            return
        }
        rest()
        last = Standing(id, alone)
        session.shared = null
        _state.value = SharingState.Alone()
        // Opened anew, because a game without its host takes no acts.
        if (!session.open(id)) session.close()
    }

    /** The session has let go of the game. What this device is to it stays. */
    private fun left() {
        noteLoss()
        endHosting()
        rest()
        _state.value = SharingState.Alone()
    }

    // Who plays where. It follows from the state, whatever led to that.

    private val _claims = MutableStateFlow(Claims())
    override val claims: StateFlow<Claims> = _claims.asStateFlow()

    /** The connection that this device's own claim was said over. */
    private var informed: Any? = null
    private var elsewhere = emptySet<SeatId>()

    init {
        session.hosts = { standing?.member?.role == Role.Hosts }
        means?.scope?.launch { _state.collect { showClaims() } }
    }

    override fun claim(seats: Set<SeatId>) {
        if (_state.value !is SharingState.Hosting && _state.value !is SharingState.Following) return
        // Of a game that may be anybody's nothing can be written down.
        val open = standing?.takeIf { it.member.role != Role.Unknown } ?: return
        keep(open.member.copy(claims = seats.sortedBy { it.index }))
        showClaims()
        sayClaims()
    }

    /** A host was not asked who plays on it: it was the shared table, and stays so without a question. */
    private fun Membership.claimsAsFollower() = claims ?: emptyList<SeatId>().takeIf { role == Role.Hosts }

    private fun claimedElsewhere(seats: Set<SeatId>) {
        // First what goes with a new connection, which forgets what was heard over the last one.
        showClaims()
        elsewhere = seats
        showClaims()
    }

    private fun sayClaims() {
        hosting?.claim(claims.value.mine)
        following?.claim(claims.value.mine)
    }

    private fun showClaims() {
        val now = _state.value
        val joined = now is SharingState.Following && now.connected
        val side: Any? = hosting ?: following.takeIf { joined }
        val isNew = side !== informed
        informed = side
        if (isNew) elsewhere = emptySet()
        val said = standing?.member?.claims.takeIf { now is SharingState.Hosting || now is SharingState.Following }
        // A claim may come from another app, or from a file.
        val seats = session.state.value?.game?.setup?.seats.orEmpty().map { it.id }
        _claims.value = Claims(
            mine = seats.filter { it in said.orEmpty() }.toSet(),
            elsewhere = seats.filter { it in elsewhere }.toSet(),
            asked = said != null || !joined,
        )
        combat.shared?.look()
        if (isNew) {
            sayClaims()
            shareBattle()
        }
    }

    // The battle. It goes over the same connection, and SharedBattles decides.

    init {
        combat.shared?.table = ::battleTable
    }

    private fun battleTable(): BattleTable {
        val now = _state.value
        val member = standing?.member
        val follows = member?.role == Role.Follows || member?.role == Role.Unknown
        val reign = Reign(member?.term ?: 0, member?.host.orEmpty())
        return when {
            !follows -> BattleTable.Orders(reign, hosting, isAlone = member?.role != Role.Hosts)

            // Each device has the battle to itself then, as before battles were shared.
            member.role == Role.Follows && !member.battles ->
                BattleTable.Orders(
                    reign,
                    side = null,
                    isAlone = true,
                    isBehind = (now as? SharingState.Following)?.connected == true,
                )

            now is SharingState.Following && now.connected -> following?.let(BattleTable::Asks) ?: BattleTable.Waits

            else -> BattleTable.Waits
        }
    }

    /** There is another connection than before, or none. */
    private fun shareBattle() {
        val id = standing?.id ?: return
        combat.shared?.open(id)
        combat.shared?.connected()
    }

    private fun battleHeard(said: String) {
        // First what goes with a new connection, as for claims.
        showClaims()
        combat.shared?.heard(said)
    }

    private inner class Hosted : Shared {
        override val elsewhere = false

        override fun perform(command: Command) = Unit

        override fun undo(acts: Int) = Unit

        override fun redo() = Unit

        override fun saved(line: String) {
            if (hosting?.saved(line) == false) stop("Sharing has stopped: the game is too long to be sent now.")
        }

        override fun left() = this@Sharing.left()
    }

    private inner class Followed : Shared {
        override val elsewhere = true

        override fun perform(command: Command) {
            following?.perform(command)
        }

        override fun undo(acts: Int) {
            following?.undo(acts)
        }

        override fun redo() {
            following?.redo()
        }

        override fun saved(line: String) = Unit

        override fun left() = this@Sharing.left()
    }
}
