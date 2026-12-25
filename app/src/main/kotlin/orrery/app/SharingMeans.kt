package orrery.app

import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import okio.ByteString
import orrery.sync.LINK_VERSION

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
