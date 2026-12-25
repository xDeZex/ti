package orrery.app

import kotlinx.coroutines.flow.StateFlow
import orrery.game.SeatId

/** What the screens ask of the machinery that shares a game, and what it tells them. */
interface SharingActs {
    val state: StateFlow<SharingState>

    /** Who plays where in the open game. */
    val claims: StateFlow<Claims>

    /** Shares the open game. */
    fun host()

    fun stop()

    fun join(address: String, code: String) = join(listOf(address), code)

    /** As [join] with one address, at the first of [addresses] that lets this device in. */
    fun join(addresses: List<String>, code: String)

    /** Gives up the joining that is under way. What this device followed before, it still does. */
    fun cancelJoin()

    fun leave()

    /** "Host from here": goes on as the host of the game that has lost its own, for all who have the code. */
    fun takeOver() = Unit

    /** Which game goes on while [SharingState.Hosting.parted]: the one [here], or that of the device that is back. */
    fun settle(here: Boolean) = Unit

    /** Shuts out every device that does not get the new code. */
    fun newCode() = Unit

    /** The table has been asked about the time since [SharingState.Hosting.lostAt]. */
    fun askedForLost() = Unit

    /** The players of [seats] play on this device; none makes it the shared table. Nothing while it is not shared. */
    fun claim(seats: Set<SeatId>)

    /** Looks again where this device can be reached, which the screen that shows it asks for. */
    fun refresh() = Unit
}
