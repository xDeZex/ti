package orrery.app

import java.util.concurrent.atomic.AtomicLong
import java.util.logging.Level
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okio.ByteString
import okio.Closeable
import okio.IOException
import orrery.sync.Link
import orrery.sync.Message
import orrery.sync.encode

/** More than any joining or playing leaves unsent; a device this far behind is cut off and has to join again. */
private const val UNSENT = 1024
private const val UNSENT_BYTES = 4L * 1024 * 1024
private val GOODBYE = 2.seconds

/**
 * A sealed connection, used from the main thread, which it never blocks.
 *
 * @param catchUp how many bytes are sent at once when the other side joins
 */
internal class Talk(
    private val wire: Wire,
    private val link: Link,
    private val means: SharingMeans,
    catchUp: Long = 0,
) {
    private val unsent = Channel<ByteString>(UNSENT)
    private val unsentBytes = AtomicLong()
    private val mostBytes = catchUp + UNSENT_BYTES

    /** Nothing is sent or listened to any more; what was sent before still goes out. */
    var finished = false
        private set

    init {
        means.scope.launch(means.io) {
            try {
                for (message in unsent) {
                    link.send(message)
                    unsentBytes.addAndGet(-message.size.toLong())
                }
                wire.finish()
            } catch (e: CancellationException) {
                wire.close()
                throw e
            } catch (e: Exception) { // Whatever breaks a connection, the game goes on.
                logger.log(Level.FINE, "A connection broke", e)
                wire.close()
            }
        }
    }

    fun send(message: Message) {
        if (finished) return
        val bytes = message.encode()
        if (unsentBytes.addAndGet(bytes.size.toLong()) > mostBytes || unsent.trySend(bytes).isFailure) wire.close()
    }

    /** What [read] makes of the next message; [Received.end] when the other side has closed. */
    suspend fun <T> receive(read: (ByteString) -> T): Received<T> = withContext(means.io) {
        val message = link.receive()
        Received(end = message == null, message?.let(read))
    }

    class Received<T>(val end: Boolean, val message: T?)

    fun finish() {
        if (finished) return
        finished = true
        unsent.close()
        means.scope.launch {
            delay(GOODBYE)
            wire.close()
        }
    }
}

/** The connections of one sharing, so that one made at the moment it ends is closed too. */
internal class Wires : Closeable {
    private val open = mutableSetOf<Closeable>()
    private var closed = false

    fun <T : Closeable> add(wire: T): T {
        val late = synchronized(this) {
            if (!closed) open += wire
            closed
        }
        if (late) {
            wire.close()
            throw IOException("sharing has ended")
        }
        return wire
    }

    /** Whoever takes a connection out closes it. */
    fun remove(wire: Closeable) {
        synchronized(this) { open -= wire }
    }

    override fun close() {
        val left = synchronized(this) {
            closed = true
            open.toList().also { open.clear() }
        }
        left.forEach(Closeable::close)
    }
}
