package orrery.app

import java.util.logging.Level
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okio.IOException
import orrery.game.GameId
import orrery.game.SeatId
import orrery.game.log.Command
import orrery.store.Clock
import orrery.store.GameFiles
import orrery.sync.AskTime
import orrery.sync.Copy
import orrery.sync.Guest
import orrery.sync.GuestStep
import orrery.sync.JoinCode
import orrery.sync.MOST_CHARACTERS
import orrery.sync.NotLetIn
import orrery.sync.OtherVersion
import orrery.sync.PROTOCOL
import orrery.sync.Parting
import orrery.sync.Refusal
import orrery.sync.Reign
import orrery.sync.openAsGuest
import orrery.sync.readToGuest

/** Questions for the time in quick succession after joining, so that one of them has a short way there and back. */
private const val QUICK_QUESTIONS = 5
private val QUICKLY = 200.milliseconds

private const val NOT_LET_IN =
    "The other device did not let this one in. Check the code: that device may have a new one by now."
internal const val HAS_NEW_CODE =
    "The other device has a new code: scan its QR code again. Until then the game shows as it was and takes no taps."
private const val NO_ADDRESS = "That is not an address: it looks like 192.168.1.20:47800."
private const val TOO_SOON = "You tapped again before your first tap showed, so only the first one counted."

/**
 * One connection to a host. Lives on the main thread, from when it is made until [end], which it calls itself before
 * [onOver] says why.
 *
 * @param device this device's own time
 * @param shares whether what this device has of a game is the game as it was shared, see [Guest]
 * @param onJoined takes in the game that came from the address: puts what is new into its file and opens it; false when
 * it cannot be opened. It may throw a [Failure]
 * @param onOffset hears how far the host's time is ahead
 * @param onReachable hears where the host says it can be reached
 * @param onClaimed hears which seats other devices have claimed
 * @param onBattle hears what the host says about the battle
 * @param onWaiting hears whether a tap has been without an answer for longer than it takes
 */
internal class GuestSide(
    private val session: GameSession,
    private val files: GameFiles,
    private val device: Clock,
    private val means: SharingMeans,
    shares: (GameId) -> Boolean,
    private val onJoined: (GuestStep.Joined, address: String) -> Boolean,
    private val onOffset: (Long) -> Unit,
    private val onReachable: (List<String>) -> Unit,
    private val onClaimed: (Set<SeatId>) -> Unit,
    private val onBattle: (String) -> Unit,
    private val onWaiting: (Boolean) -> Unit,
    private val onOver: (End) -> Unit,
) {
    /** What the end of a connection leads to. */
    enum class Next {
        /** Another attempt may well do. */
        TryAgain,

        /** As [TryAgain], but the host seems to have another code by now, which only the players can bring. */
        AskForCode,

        /** As [TryAgain], but the players are to know what was in the way. */
        SayAndTryAgain,

        /** The host has said that it has another code, which only the players can bring. */
        NewCode,

        /** The same would only happen again. */
        GiveUp,
    }

    /** @property undecided so many taps may or may not have counted */
    class End(val words: String, val next: Next, val undecided: Int)

    /** The [copy] of the game to go on with, if there is one, the last known [reign] of it, and where its host is. */
    class Known(val copy: Copy?, val reign: Reign?, val at: List<String>)

    private val scope = CoroutineScope(means.scope.coroutineContext + SupervisorJob(means.scope.coroutineContext[Job]))
    private val wires = Wires()
    private val guest = Guest(::saved, shares) { session.state.value?.takeUnless { it.readOnly }?.game }
    private var talk: Talk? = null

    /** So many taps have no answer yet. */
    val undecided: Int get() = guest.undecided

    /** The one that led to the host. */
    private var address = ""
    private var over = false

    /** The host has let this device in. */
    private var isIn = false

    /**
     * Tries [addresses] in their order. [known] is asked once a host has let this device in.
     */
    fun connect(addresses: List<String>, code: JoinCode, known: () -> Known) {
        scope.launch {
            val why = try {
                follow(addresses, code, known)
                LOST
            } catch (e: CancellationException) {
                throw e
            } catch (e: Failure) {
                e
            } catch (e: IOException) {
                logger.log(Level.INFO, "The connection to the host is lost", e)
                LOST
            } catch (e: Exception) { // Whatever a host sends, it costs no more than the connection.
                logger.log(Level.WARNING, "What the host sent cannot be shown", e)
                Failure("What the other device sent cannot be shown, so the connection was ended.", Next.SayAndTryAgain)
            }
            // Closing the wires of what was cancelled looks like a lost host, and is none.
            ensureActive()
            finish(why)
        }
    }

    private fun saved(id: GameId): List<String> = try {
        files.lines(id)
    } catch (e: IOException) {
        logger.log(Level.WARNING, "The copy of ${id.value} cannot be read", e)
        throw Failure(
            "The copy of the game on this device cannot be read, so it cannot be joined.",
            Next.SayAndTryAgain,
        )
    }

    class Failure(val words: String, val next: Next) : Exception(words)

    private suspend fun follow(addresses: List<String>, code: JoinCode, known: () -> Known) {
        val talk = reach(addresses, code)
        this.talk = talk
        val mine = known()
        carryOut(listOf(guest.hello(mine.copy, mine.reign, mine.at)))
        while (!over) {
            val received = talk.receive { readToGuest(it) to device.now() }
            val (message, now) = received.message ?: break
            carryOut(guest.receive(message, now))
        }
    }

    private suspend fun reach(addresses: List<String>, code: JoinCode): Talk {
        val failures = mutableListOf<IOException>()
        for (address in addresses) {
            var late = false
            var opened: Wire? = null
            // As at the host: one that sends a byte now and then would never run into a read's own limit.
            val limit = scope.launch {
                delay(means.handshake)
                late = true
                opened?.close()
            }
            try {
                val wire = withContext(means.io) { wires.add(means.network.connect(address)) }
                opened = wire
                if (late) throw IOException("the connection took too long")
                val link = withContext(means.io) {
                    wire.patience(means.handshake.inWholeMilliseconds.toInt())
                    openAsGuest(wire.source, wire.sink, code, means.version).also {
                        wire.patience(means.silence.inWholeMilliseconds.toInt())
                    }
                }
                this.address = address
                // The host may lack as much as a whole game.
                return Talk(wire, link, means, catchUp = MOST_CHARACTERS)
            } catch (e: IOException) {
                logger.log(Level.INFO, "Not let in at one address", e)
                val saysWhy = !late && (e is OtherVersion || e is NotLetIn)
                failures += if (opened == null || saysWhy) e else BrokenOff(e)
                opened?.let {
                    wires.remove(it)
                    it.close()
                }
            } finally {
                limit.cancel()
            }
        }
        throw notReached(addresses, failures)
    }

    /** Of all that was in the way at the [addresses], what came closest to the host says the most. */
    private fun notReached(addresses: List<String>, failures: List<IOException>): Failure {
        failures.firstNotNullOfOrNull { it as? OtherVersion }?.let {
            return Failure(needsUpdate(newer = it.theirs > means.version), Next.GiveUp)
        }
        // A host that goes away at this moment can look the same as another code, so it is no reason to give up.
        if (failures.any { it is NotLetIn }) return Failure(NOT_LET_IN, Next.AskForCode)
        val words = when {
            failures.any { it is BrokenOff } -> "The connection to the other device broke off. Try again."

            failures.any { it is NobodyListens } ->
                "The device at ${addresses.joinToString(" or ")} shares no game now. Share it there first."

            failures.all { it is NoAddress } -> NO_ADDRESS

            else ->
                "No device answers at ${addresses.joinToString(" or ")}. Put both on the same Wi-Fi. If they are, it " +
                    "may keep devices apart: use the hotspot of one of them."
        }
        return Failure(words, Next.TryAgain)
    }

    /** It was there, but the handshake came to no end. */
    private class BrokenOff(cause: IOException) : IOException("the handshake broke off", cause)

    fun perform(command: Command) = tapped { act(command) }

    fun undo(acts: Int) = tapped { undo(acts) }

    fun redo() = tapped { redo() }

    /** The players of [seats] play on this device. */
    fun claim(seats: Set<SeatId>) = carryOut(guest.claim(seats))

    /** Says this about the battle to the host. */
    fun battle(said: String) = carryOut(guest.battle(said))

    /** A tap reads the state and makes no file, so what it leads to is only sent or said. */
    private fun tapped(tap: Guest.() -> List<GuestStep>) = carryOut(guest.tap())

    private fun carryOut(steps: List<GuestStep>) {
        steps.forEach { carryOut(it) }
        watch()
    }

    private var watched: Int? = null
    private var patience: Job? = null

    /** An answer comes at once, or the players are to know that it does not. */
    private fun watch() {
        val asked = guest.asked
        if (asked == watched) return
        watched = asked
        patience?.cancel()
        onWaiting(false)
        if (asked == null) return
        patience = scope.launch {
            delay(means.slow)
            onWaiting(true)
        }
    }

    private fun carryOut(step: GuestStep) {
        when (step) {
            is GuestStep.Send -> talk?.send(step.message)

            is GuestStep.Joined -> joined(step)

            is GuestStep.Add -> save { session.receive(step.lines, guest.wish) }

            is GuestStep.Shift -> onOffset(step.offset)

            is GuestStep.Reachable -> onReachable(step.addresses)

            is GuestStep.Claimed -> onClaimed(step.seats)

            is GuestStep.Battle -> onBattle(step.said)

            is GuestStep.Dropped -> session.tell(words(step.why))

            GuestStep.TooSoon -> session.tell(TOO_SOON)

            is GuestStep.Over -> throw if (step.newCode) {
                Failure(HAS_NEW_CODE, Next.NewCode)
            } else {
                Failure(words(step, isIn), next(step.why))
            }
        }
    }

    private fun joined(step: GuestStep.Joined) {
        if (!save { onJoined(step, address) }) throw Failure(NOT_SHOWN, Next.SayAndTryAgain)
        isIn = true
        scope.launch {
            var asked = 0
            while (true) {
                talk?.send(AskTime(device.now()))
                delay(if (++asked < QUICK_QUESTIONS) minOf(QUICKLY, means.beat) else means.beat)
            }
        }
    }

    private fun <T> save(write: () -> T): T = try {
        write()
    } catch (e: IOException) {
        logger.log(Level.WARNING, "The host's lines are not saved", e)
        throw Failure(
            "This device could not save the game: ${e.message ?: "the file cannot be written"}.",
            Next.SayAndTryAgain,
        )
    }

    private fun finish(why: Failure) {
        if (over) return
        end()
        onOver(End(why.words, why.next, guest.undecided))
    }

    fun end() {
        over = true
        talk?.finish()
        // The talk closes its own a little later, so that what was sent goes out.
        if (talk == null) wires.close()
        scope.cancel()
    }

    companion object {
        const val OUTDATED =
            "That device had the game before another one took it over. Open the game on this device: it finds the " +
                "one that has it now. If that one is not coming back, choose Leave under Several devices and join again."
        const val NOT_SHOWN = "The game is saved on this device but cannot be shown."
        private val LOST get() = Failure("The connection to the other device is lost.", Next.TryAgain)
    }
}

private fun next(why: Parting) = when (why) {
    Parting.Protocol -> GuestSide.Next.GiveUp
    Parting.Closed, Parting.Outdated -> GuestSide.Next.TryAgain
    Parting.Unreadable, Parting.NotSaved -> GuestSide.Next.SayAndTryAgain
}

private fun words(why: Refusal) = when (why) {
    Refusal.Stale -> "Somebody else was faster, so your tap did not count."
    Refusal.NotSaved -> "The other device could not save that, so your tap did not count."
    Refusal.Unreadable -> "Your tap did not count: the device that shares the game needs the newest Orrery."
}

/** Which of the two needs the update, when the other one is [newer] or older. */
private fun needsUpdate(newer: Boolean) = if (newer) {
    "The other device has a newer Orrery. Update Orrery on this device."
} else {
    "The other device has an older Orrery. Update Orrery on that device."
}

/** [wasIn] is whether the host had let this device in before that. */
private fun words(over: GuestStep.Over, wasIn: Boolean) = when (over.why) {
    Parting.Protocol -> needsUpdate(newer = over.protocol > PROTOCOL)
    Parting.Outdated -> if (wasIn) "Another device has taken over sharing the game." else GuestSide.OUTDATED
    Parting.NotSaved -> "The other device could not save what this one has of the game beyond its own."
    Parting.Closed -> "The other device has stopped sharing the game."
    Parting.Unreadable -> "The two devices do not understand each other. Update Orrery on both."
}

/** Whatever ended the connection, [taps] that were under way are not lost without a word. It goes behind why; empty for none. */
internal fun undecided(taps: Int): String {
    val which = when (taps) {
        0 -> return ""
        1 -> "tap"
        else -> "$taps taps"
    }
    return " Your last $which may or may not have counted: the game shows it once it is connected, or look at the " +
        "other device."
}
