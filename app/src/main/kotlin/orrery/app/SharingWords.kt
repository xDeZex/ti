package orrery.app

// What sharing says in the game, or in answer to who asked for it.

internal const val NOT_CONNECTED = "Not connected to the other device."
internal const val AGAIN = " The game shows as it was and takes no taps. It connects again by itself."
internal const val SHUT_OUT = "The device that shares the game is there but does not let this one in. It may have a " +
    "new code: scan its QR code again. Until then the game shows as it was and takes no taps."
internal const val DISCONNECTED = "Disconnected. The game shows as it was and takes no taps. It connects again " +
    "when Orrery is opened next."
internal const val NOT_AGAIN = " The game shows as it was and takes no taps. To go on with it on this device alone, " +
    "choose Leave under Several devices."
internal const val NO_CODE = "That is not a code: it has eight letters and digits, as in K7QM-2XRP."
internal const val NOT_HOSTED =
    "This device could not go on sharing the game, so what is done here reaches nobody yet. " +
        "It tries again by itself."
internal const val ALL_CUT_OFF =
    "The connection to all other devices is lost. If they play on, it is this device that is " +
        "cut off: look at its Wi-Fi before you go on."
internal const val KEPT =
    "This device's copy had gone another way than the game of the others, so it is kept beside it, " +
        "as this device's version under All games."
internal const val UNKNOWN = "Orrery can no longer read which games are shared, and this one may be another device's."
