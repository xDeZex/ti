package orrery.app

import java.util.logging.Level
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okio.IOException
import orrery.game.SeatId
import orrery.store.Clock
import orrery.sync.Host
import orrery.sync.HostKey
import orrery.sync.HostStep
import orrery.sync.OtherVersion
import orrery.sync.PROTOCOL
import orrery.sync.Refusal
import orrery.sync.openAsHost
import orrery.sync.readToHost

/** More devices than people at any table. */
private const val MOST_GUESTS = 16

/** Before the next one is let in: what made one connection fail, too many open files say, may still be there. */
private val AFTER_FAILURE = 200.milliseconds

/**
 * Hosts the open game for whoever comes through [door]. Lives on the main thread, from when it is made until [end].
 *
 * @param clock the time of the game
 * @param onGuests hears that a device has come or gone, or that [notice] or [parted] has changed
 * @param onClaimed hears which seats the joined devices have claimed
 * @param onBattle hears what the joined device of this number says about the battle
 * @param onBroken hears why others can no longer be let in, after which it is to be ended
 * @param onLater hears where another device was that has taken over since, and may host the game still
 * @param onDeserted hears that the last device is gone without a goodbye: it may be this one that is cut off
 * @param onTaken hears that the game has gone on by what another device had of it
 */
internal class HostSide(
    private val session: GameSession,
    private val host: Host,
    val door: Door,
    private val key: HostKey,
    private val clock: Clock,
    private val means: SharingMeans,
    private val onGuests: () -> Unit,
    private val onClaimed: (Set<SeatId>) -> Unit,
    private val onBattle: (from: Int, said: String) -> Unit,
    private val onBroken: (String) -> Unit,
    private val onLater: (List<String>) -> Unit,
    private val onDeserted: () -> Unit,
    private val onTaken: () -> Unit,
) {
    private val scope = CoroutineScope(means.scope.coroutineContext + SupervisorJob(means.scope.coroutineContext[Job]))
    private val wires = Wires()
    private val talks = mutableMapOf<Int, Talk>()
    private val strangers = Strangers()
    private var next = 0

    val guests: Int get() = host.count

    /** Why a device could not join just now, in words. */
    var notice: String? = null
        private set
    private var fading: Job? = null

    /** The one that is not let in, because its game would be replaced, as long as it is about. */
    var parted: HostStep.Parted? = null
        private set
    private var waiting: Job? = null

    /** See [Host.common]. */
    val common: Int get() = host.common

    init {
        scope.launch { letIn() }
    }

    private suspend fun letIn() {
        while (true) {
            val wire = try {
                withContext(means.io) { wires.add(door.accept()) }
            } catch (e: IOException) {
                // The door was closed by end(): by now something else may be shared, which this must not stop.
                currentCoroutineContext().ensureActive()
                if (!door.closed) {
                    logger.log(Level.INFO, "A device could not connect", e)
                    delay(AFTER_FAILURE)
                    continue
                }
                logger.log(Level.WARNING, "No device can connect any more", e)
                onBroken("Sharing has stopped: other devices cannot reach this one any more.")
                return
            }
            if (host.count >= MOST_GUESTS) {
                wires.remove(wire)
                wire.close()
            } else {
                strangers.add(wire)?.close()
                val guest = next++
                scope.launch { talkTo(guest, wire) }
            }
        }
    }

    private suspend fun talkTo(guest: Int, wire: Wire) {
        var talk: Talk? = null
        var lost = false
        // One that sends a byte now and then would never run into a read's own limit.
        val limit = scope.launch {
            delay(means.handshake)
            wire.close()
        }
        try {
            val link = withContext(means.io) {
                wire.patience(means.handshake.inWholeMilliseconds.toInt())
                openAsHost(wire.source, wire.sink, key, means.version) { scope.launch { strangers.heard(wire) } }.also {
                    wire.patience(means.silence.inWholeMilliseconds.toInt())
                }
            }
            wires.remove(wire)
            talk = Talk(wire, link, means, catchUp = host.size)
            talks[guest] = talk
            while (true) {
                val received = talk.receive(::readToHost)
                if (received.end) break
                if (talk.finished) continue
                carryOut(host.receive(guest, received.message, clock.now()))
                if (host.knows(guest)) {
                    limit.cancel()
                    strangers.remove(wire)
                    onGuests()
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: OtherVersion) {
            // Anybody can claim this, so it is one line of fixed words on the sharing's own screen and no more.
            logger.log(Level.FINE, "A device could not join", e)
            show(turnedAway(newer = e.theirs > means.version))
        } catch (e: Exception) { // Whatever a stranger sends, it costs no more than the connection.
            logger.log(Level.FINE, "A device has gone", e)
            lost = host.knows(guest)
        } finally {
            limit.cancel()
            strangers.remove(wire)
            wires.remove(wire)
            // A talk still sends its goodbye, and then closes the wire itself.
            talk?.finish() ?: wire.close()
            talks -= guest
            carryOut(host.gone(guest))
            onGuests()
            if (lost && guests == 0) onDeserted()
        }
    }

    private fun carryOut(steps: List<HostStep>) {
        for (step in steps) {
            when (step) {
                is HostStep.Send -> talks[step.to]?.send(step.message)

                is HostStep.Claimed -> onClaimed(step.seats)

                is HostStep.Battle -> onBattle(step.from, step.said)

                is HostStep.HangUp -> talks[step.guest]?.finish()

                // The session tells saved() of the line before it returns, so the answer goes out behind it.
                is HostStep.Save -> {
                    val refusal = if (session.take(step.wish)) null else Refusal.NotSaved
                    carryOut(host.answer(step.from, step.id, refusal))
                }

                // This one had the code, so the game says it too.
                is HostStep.Turned -> {
                    val words = turnedAway(newer = step.protocol > PROTOCOL)
                    session.tell(words)
                    show(words)
                }

                is HostStep.Take -> when (session.take(step.lines)) {
                    Taken.Saved -> {
                        carryOut(host.taken(step.from, step.lines))
                        onTaken()
                    }

                    Taken.Unreadable -> carryOut(host.decline(step.from))

                    Taken.NotSaved -> carryOut(host.failed(step.from))
                }

                is HostStep.Later -> onLater(step.at)

                is HostStep.Parted -> meet(step)
            }
        }
    }

    private fun meet(other: HostStep.Parted) {
        parted = other
        onGuests()
        waiting?.cancel()
        waiting = scope.launch {
            // It asks again more often than that, unless it has gone.
            delay(means.notice)
            parted = null
            onGuests()
        }
    }

    /** The game here goes on: who waits is let in when it asks next. */
    fun replaceParted() {
        parted?.let { host.replace(it.reign) }
        parted = null
        waiting?.cancel()
        onGuests()
    }

    private fun show(words: String) {
        notice = words
        onGuests()
        fading?.cancel()
        fading = scope.launch {
            delay(means.notice)
            notice = null
            onGuests()
        }
    }

    /** To be told of every line. False when the game is too long with it; sharing cannot go on without it. */
    fun saved(line: String): Boolean {
        if (!host.takes(listOf(line))) return false
        carryOut(host.saved(listOf(line)))
        return true
    }

    /** This device can be reached at other [addresses] now. */
    fun moved(addresses: List<String>) = carryOut(host.moved(addresses))

    /** The players of [seats] play on this device. */
    fun claim(seats: Set<SeatId>) = carryOut(host.claim(seats))

    /** Tells every device how the battle stands, also those that join later. */
    fun battle(said: String) = carryOut(host.battle(said))

    /** Tells the one of this number again. */
    fun battleFor(guest: Int) = carryOut(host.battleFor(guest))

    /**
     * Says goodbye to all. With [successor], that the game goes on there, at these addresses; with [newCode], that it
     * goes on here under another code.
     */
    fun end(successor: List<String>? = null, newCode: Boolean = false) {
        successor?.let(::moved)
        carryOut(host.stop(outdated = successor != null, newCode = newCode))
        // A device may be on its way in, between the code and its hello.
        talks.values.forEach(Talk::finish)
        door.close()
        wires.close()
        scope.cancel()
    }
}

private fun turnedAway(newer: Boolean) = if (newer) {
    "A device could not join: its Orrery is newer. Update Orrery on this device."
} else {
    "A device could not join: its Orrery is older. Update Orrery on that device."
}
