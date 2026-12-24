package orrery.app

import okio.BufferedSink
import okio.BufferedSource
import okio.Closeable
import okio.IOException

/** How devices reach each other. What blocks is ended by closing it from another thread; it then throws. */
interface Network {
    /** Blocks. On [port] if that is free; 0 is any. @throws okio.IOException when this device cannot be reached */
    fun listen(port: Int): Door

    /**
     * Blocks. @param address as [Door.addresses] has it. @throws okio.IOException when nobody answers there; [NoAddress]
     * and [NobodyListens] say more
     */
    fun connect(address: String): Wire
}

/** What was given is not where a device can be. */
class NoAddress(why: String) : IOException(why)

/** A device is there, and says that nobody listens at this port. */
class NobodyListens(cause: Throwable) : IOException("nobody listens there", cause)

/** Where others can connect. */
interface Door : Closeable {
    val port: Int

    /** As "192.168.1.20:47800", the likeliest first; as it is now. Blocks. @throws okio.IOException when that fails */
    val addresses: List<String>

    /** Nobody can connect any more. */
    val closed: Boolean

    /** Blocks. @throws okio.IOException when this one connection failed, or the door is [closed] */
    fun accept(): Wire
}

/** One connection, not sealed yet. */
interface Wire : Closeable {
    /** The address of the other side, without its port. */
    val from: String
    val source: BufferedSource
    val sink: BufferedSink

    /** From the next read on, one that gets nothing for so many milliseconds throws. */
    fun patience(milliseconds: Int)

    /** Tells the other side that nothing more comes; what was sent still arrives. Reading goes on. */
    fun finish()
}
