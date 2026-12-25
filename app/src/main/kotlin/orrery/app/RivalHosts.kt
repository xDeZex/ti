package orrery.app

import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import orrery.game.GameId
import orrery.sync.JoinCode

/**
 * While this device hosts, looks whether another one hosts the same game. Lives on the main thread.
 *
 * @param seen whether the app is visible; nothing is looked for while it is not
 * @param own where this device can be reached itself
 * @param guestSide makes the connection to another host, which this device did not ask for
 * @param known what this device says of the open game to a host that has let it in
 * @param onOver hears of the end of a connection that was handed over
 */
internal class RivalHosts(
    private val seen: Flow<Boolean>,
    private val own: () -> List<String>,
    private val guestSide: (List<String>, JoinCode, SharingMeans, onOver: (GuestSide.End) -> Unit) -> GuestSide,
    private val known: (JoinCode) -> GuestSide.Known,
    private val onOver: (GuestSide.End) -> Unit,
) {
    private var looking: Job? = null

    /** The connection to such a one, on which it turns out which of the two goes on. */
    private var rival: GuestSide? = null
    private val meeting = Mutex()

    /** Where one was that took over from this host, as a device that knows of it says. */
    private val later = MutableStateFlow(emptyList<String>())

    /** Looks for others than the one announced as [tag], until [end]. */
    fun look(id: GameId, code: JoinCode, tag: String, means: SharingMeans) {
        looking = means.scope.launch {
            launch { meetRivals(id, code, tag, means) }
            launch { meetLater(code, means) }
        }
    }

    fun heardOf(addresses: List<String>) {
        later.value = addresses
    }

    /** The connection to the other host, if there is one, which from now on is the caller's to end. */
    fun handOver(): GuestSide? = rival.also { rival = null }

    fun end() {
        looking?.cancel()
        looking = null
        endRival()
        later.value = emptyList()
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
            val others = addresses - own().toSet()
            if (others.isEmpty()) break
            meeting.withLock { meet(others.take(MOST_ADDRESSES), code, means) }
            delay(wait)
            wait = minOf(wait * 2, means.late)
        }
    }

    /** Returns when that has come to nothing. If the other one goes on as the host, this ends with [end]. */
    private suspend fun meet(addresses: List<String>, code: JoinCode, means: SharingMeans) {
        val nothing = Job()
        val side = guestSide(addresses, code, means) {
            if (rival == null) onOver(it) else nothing.complete()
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
}
