package orrery.app

/** How the open game stands to other devices. */
sealed interface SharingState {
    /** Somebody has asked to join a game, and its host has not let this device in yet. */
    val joining: Boolean get() = false

    /**
     * Not shared: no socket is open. [problem] says why sharing or joining came to nothing, in words.
     *
     * @property hosts the game is one that this device goes on sharing all the same, and tries again by itself
     */
    data class Alone(val problem: String? = null, val hosts: Boolean = false) : SharingState

    /**
     * This device hosts.
     *
     * @property code what the others type, as it is shown: "K7QM-2XRP"
     * @property addresses where this device can be reached, the likeliest first: "192.168.1.20:47800"
     * @property guests how many devices are connected
     * @property notice why a device could not join just now, in words; it goes away by itself
     * @property deserted nobody is connected, though others have been or may have been: they may go on elsewhere
     * @property lostAt when this device took over: the time of the game from which on it had no host, until the table
     *   has been asked about it
     */
    data class Hosting(
        val code: String,
        val addresses: List<String>,
        val guests: Int,
        val notice: String? = null,
        val deserted: Boolean = false,
        val lostAt: Long? = null,
    ) : SharingState

    /** Looking for the host of a game that is not open yet. */
    data object Joining : SharingState {
        override val joining get() = true
    }

    /**
     * This device follows a host. While it is not [connected] the game is shown and takes no acts.
     *
     * @property trying whether it connects again by itself; it does not when that can come to nothing
     * @property problem why joining by hand came to nothing meanwhile, in words
     * @property canTakeOver the game has lost its host, and this device can take its place: not when it can no longer be
     *   read whose game it is, nor when somebody disconnected this device, for then the host may well be there
     * @property unknown it can no longer be read whose game it is
     * @property waiting a tap has had no answer for longer than it takes, though the connection seems to be there
     * @property joining of another game, or of this one by hand; until that has worked, this one is followed as before
     */
    data class Following(
        val connected: Boolean,
        val trying: Boolean = true,
        val problem: String? = null,
        val canTakeOver: Boolean = !connected,
        val unknown: Boolean = false,
        /**
         * The host has said that it shares on under another code, which only the players can bring. It holds until this
         * device has joined again, also after a restart.
         */
        val newCode: Boolean = false,
        val waiting: Boolean = false,
        override val joining: Boolean = false,
    ) : SharingState
}
