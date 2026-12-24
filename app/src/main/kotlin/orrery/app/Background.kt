package orrery.app

import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** How long a follower out of sight looks for a host that is gone. */
private val LOOKING = 10.minutes

/** How long a host out of sight waits with nobody there. */
private val DESERTED = 1.hours

/** How long a shared game out of sight goes without an act before it is taken for over. */
private val QUIET = 3.hours

/** How long joining a game out of sight may take. The attempt itself gives up long before. */
private val JOINING = 1.minutes

/**
 * What the ongoing notification says while the app stays in a shared game.
 *
 * @property action the one thing its button does, which [quit] carries out
 * @property limit how long this lasts without a change while the app is out of sight
 */
data class Keep(val title: String, val text: String, val action: String, val limit: Duration)

/** Null where there is nothing to stay for. */
fun keepFor(sharing: SharingState): Keep? = keepForGame(sharing)
    ?: Keep("Joining a shared game", "Waiting to be let in.", "Cancel", JOINING).takeIf { sharing.joining }

/** As [keepFor], for the open game alone: whether it is shared, and so whether its calls ring. */
private fun keepForGame(sharing: SharingState): Keep? = when (sharing) {
    is SharingState.Alone, SharingState.Joining -> null

    is SharingState.Hosting -> Keep(
        title = "Sharing the game",
        text = when (sharing.guests) {
            0 -> "No device is connected."
            1 -> "1 device is connected."
            else -> "${sharing.guests} devices are connected."
        },
        action = "Stop sharing",
        limit = if (sharing.guests == 0) DESERTED else QUIET,
    )

    is SharingState.Following -> when {
        sharing.connected -> Keep("In a shared game", "Connected to the host.", DISCONNECT, QUIET)
        sharing.trying -> Keep("Looking for the shared game", "Not connected. Trying again.", DISCONNECT, LOOKING)
        else -> null
    }
}

private const val DISCONNECT = "Disconnect"

/**
 * What the notification's button does. A host stops sharing. A follower only disconnects: leaving could not be taken
 * back without the code, and this is a single tap, also on a locked phone. Where there is only a joining to stay for,
 * that is given up.
 */
fun Sharing.quit() {
    when (val now = state.value) {
        is SharingState.Hosting -> stop()
        is SharingState.Following -> if (now.trying) disconnect() else cancelJoin()
        SharingState.Joining -> cancelJoin()
        is SharingState.Alone -> Unit
    }
}

/** What the platform does for [Background]. */
interface Notices {
    /** Starts the service that keeps the app running, or does nothing where Android refuses. */
    fun serve()

    /** Shows the call in place of any other; [alert] is whether the phone is to be felt. */
    fun ring(words: String, alert: Boolean)

    /** Takes the call away. */
    fun hush()
}

/** Decides what a shared game does while the app is out of sight (docs/SYNC.md). Lives on the main thread. */
class Background(private val notices: Notices) {
    private val _keep = MutableStateFlow<Keep?>(null)

    /** What the service shows while it runs; null ends it. */
    val keep: StateFlow<Keep?> = _keep.asStateFlow()

    /**
     * Runs for as long as the process does.
     *
     * @param acts how long the open game's log is
     * @param seen whether the app is visible
     * @param running whether the service runs
     */
    suspend fun run(
        sharing: Flow<SharingState>,
        acts: Flow<Int>,
        seen: Flow<Boolean>,
        running: Flow<Boolean>,
        calls: Flow<Call?>,
    ): Unit = coroutineScope {
        val kept = sharing.map(::keepFor)
        // Android starts such a service only for an app that is visible.
        launch {
            combine(kept, seen, running) { keep, seen, running -> keep != null && seen && !running }
                .distinctUntilChanged()
                .collect { missing -> if (missing) notices.serve() }
        }
        launch {
            combine(kept, seen, acts, ::Triple).distinctUntilChanged().collectLatest { (keep, seen) ->
                _keep.value = keep
                if (!seen && keep != null) {
                    delay(keep.limit)
                    _keep.value = null
                }
            }
        }
        launch { ring(sharing, seen, calls) }
    }

    private suspend fun ring(sharing: Flow<SharingState>, seen: Flow<Boolean>, calls: Flow<Call?>) {
        // The call that has been felt or seen; it is not felt again when the app goes out of sight.
        var known: String? = null
        val shared = sharing.map { keepForGame(it) != null }
        combine(calls, seen, shared, ::Triple).distinctUntilChanged().collect { (call, seen, shared) ->
            if (call == null || !shared || seen) {
                notices.hush()
            } else {
                notices.ring(call.words, alert = call.key != known)
            }
            known = call?.key?.takeIf { shared }
        }
    }
}
