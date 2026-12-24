package orrery.app

import orrery.game.SeatId

/**
 * Who plays where in the open game. A claim decides what a device puts forward and when it calls its player, and never
 * what can be done on it (rule 8 of docs/SYNC.md).
 *
 * @property mine the seats whose players play on this device; none on the shared table, and in a game that is not shared
 * @property elsewhere the seats that some other connected device has claimed
 * @property asked false while a joined device does not know yet who plays on it
 */
data class Claims(
    val mine: Set<SeatId> = emptySet(),
    val elsewhere: Set<SeatId> = emptySet(),
    val asked: Boolean = true,
) {
    /** Whether what [seat] has to do is for this device to put forward or signal. The shared table does it for all. */
    fun concerns(seat: SeatId): Boolean = mine.isEmpty() || seat in mine
}
