package orrery.app

import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import orrery.sync.JoinCode

/**
 * While this device follows a game without a connection to its host: when to look for the host again, and where. Lives
 * on the main thread.
 *
 * @param screens how many screens show the app
 * @param kept whether the app is kept running out of sight
 * @param seenOrKept nothing is looked for while it is false
 * @param standing what this device is to the open game
 * @param isFollowing whether there is a connection to a host, or an attempt at one
 * @param connect makes an attempt at the first of the addresses that lets this device in
 */
internal class HostSearch(
    private val means: SharingMeans?,
    private val screens: StateFlow<Int>,
    private val kept: StateFlow<Boolean>,
    private val seenOrKept: Flow<Boolean>,
    private val standing: () -> Standing?,
    private val isFollowing: () -> Boolean,
    private val connect: (addresses: List<String>, code: JoinCode, means: SharingMeans) -> Unit,
) {
    /** Waits for the next attempt, or for what has to hold before the attempts start anew. */
    private var waiting: Job? = null

    /** Looks on the network for whoever hosts the game now. */
    private var looking: Job? = null

    /** What [looking] sees now, and what of it has been tried. Only the sealed channel tells whether it is the host. */
    private var found = emptyList<String>()
    private var tried = emptyList<String>()

    /** Attempts since there last was a connection that held. */
    private var tries = 0

    /** Looks for the host of the open game, which this device follows, when its time has come. */
    fun tryAgain(atOnce: Boolean = false) {
        val means = means ?: return
        val id = standing()?.id ?: return
        waiting?.cancel()
        if (atOnce) tries = 0
        if (looking == null) looking = means.scope.launch { means.nearby.hostsOf(id, seenOrKept, ::sighted) }
        waiting = means.scope.launch {
            if (!atOnce && tried.containsAll(found)) pause(means)
            seenOrKept.first { it }
            val member = standing()?.member ?: return@launch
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

    /** One that breaks off at once each time is not to be tried ever faster. */
    fun connected() {
        waiting = means?.scope?.launch {
            delay(means.late)
            tries = 0
        }
    }

    /** Waits until the app was out of sight and is back again, and then does [what]. */
    fun onceBack(what: () -> Unit) {
        waiting = means?.scope?.launch {
            comeBack()
            what()
        }
    }

    fun end() {
        waiting?.cancel()
        waiting = null
        stopLooking()
    }

    /** These say that they host the open game, which has no connection: whoever took over, or its host at a new address. */
    private fun sighted(hosts: List<NearbyHost>) {
        found = hosts.flatMap { it.addresses }.distinct().take(MOST_ADDRESSES)
        // One that went away and came back is news.
        tried = tried.filter { it in found }
        if (!isFollowing() && !tried.containsAll(found)) tryAgain(atOnce = true)
    }

    fun stopLooking() {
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
        val cameBack = withTimeoutOrNull(wait) { comeBack() }
        if (cameBack != null || (screens.value == 0 && !kept.value)) tries = 0
    }

    private suspend fun comeBack() {
        screens.first { it == 0 }
        screens.first { it > 0 }
    }
}
