package orrery.sync

import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import okio.Buffer
import okio.BufferedSink
import okio.ByteString
import okio.ByteString.Companion.encodeUtf8
import okio.ByteString.Companion.toByteString
import okio.IOException
import okio.Pipe
import okio.Sink
import okio.Timeout
import okio.buffer
import org.junit.Test

private val CODE = JoinCode.parse("K7QM-2XRP")!!
private val SALT = "0123456789abcdef".encodeUtf8()
private val KEY = HostKey(CODE, SALT)
private val TEXT = "end turn".encodeUtf8()

/** The preamble and the point of a guest; the preamble, the salt with its length and the point of a host. */
private const val GUEST_HELLO = 5 + 65
private const val HOST_HELLO = 5 + 1 + 16 + 65

/** What one side writes: passed on at once, or kept back in [held] for the test to tamper with. */
private class Wire(val to: BufferedSink) : Sink {
    val passed = Buffer()
    var held: Buffer? = null

    /** What the first bytes become on their way, if they are changed. */
    var forge: ((ByteString) -> ByteString)? = null

    override fun write(source: Buffer, byteCount: Long) {
        val bytes = source.readByteString(byteCount)
        val kept = held
        if (kept != null) {
            kept.write(bytes)
        } else {
            val sent = forge?.invoke(bytes) ?: bytes
            forge = null
            passed.write(sent)
            to.write(sent).flush()
        }
    }

    override fun flush() = Unit

    override fun timeout() = Timeout.NONE

    override fun close() = to.close()

    fun take(): ByteString = held!!.readByteString()

    fun deliver(bytes: ByteString) {
        to.write(bytes).flush()
    }
}

private class Ends(val host: Result<Link>, val guest: Result<Link>, val fromHost: Wire, val fromGuest: Wire)

private fun pipe() = Pipe(4L * MAX_MESSAGE).apply {
    source.timeout().timeout(20, TimeUnit.SECONDS)
    sink.timeout().timeout(20, TimeUnit.SECONDS)
}

private fun connect(
    code: JoinCode = CODE,
    hostVersion: Int = LINK_VERSION,
    guestVersion: Int = LINK_VERSION,
    tamper: (fromHost: Wire, fromGuest: Wire) -> Unit = { _, _ -> },
): Ends {
    val up = pipe()
    val down = pipe()
    val fromHost = Wire(down.sink.buffer())
    val fromGuest = Wire(up.sink.buffer())
    tamper(fromHost, fromGuest)
    var host: Result<Link>? = null
    val hosting = thread { host = runCatching { openAsHost(up.source.buffer(), fromHost.buffer(), KEY, hostVersion) } }
    val guest = runCatching { openAsGuest(down.source.buffer(), fromGuest.buffer(), code, guestVersion) }
    hosting.join()
    return Ends(host!!, guest, fromHost, fromGuest)
}

/** A connected pair whose guest's frames are held back. */
private class Held {
    private val ends = connect()
    val host = ends.host.getOrThrow()
    val guest = ends.guest.getOrThrow()
    val wire = ends.fromGuest.apply { held = Buffer() }

    fun frame(message: ByteString = TEXT): ByteString {
        guest.send(message)
        return wire.take()
    }
}

private fun ByteString.flip(index: Int): ByteString =
    toByteArray().also { it[index] = (it[index].toInt() xor 1).toByte() }.toByteString()

private fun guestHello(): ByteString {
    val sent = Buffer()
    assertFailsWith<IOException> { openAsGuest(Buffer(), sent, CODE) }
    return sent.readByteString()
}

/** What a host answers to [hello] before it gives up for want of more. */
private fun answerTo(hello: ByteString): ByteString {
    val sent = Buffer()
    assertFailsWith<IOException> { openAsHost(Buffer().write(hello), sent, KEY) }
    return sent.readByteString()
}

/** The first five bytes of a hello, which every version keeps. */
private fun head(version: Int) = Buffer().writeUtf8("ORRY").writeByte(version).readByteString()

private fun ByteString.withVersion(version: Int) = Buffer().write(head(version)).write(substring(5)).readByteString()

private fun assertOtherVersion(theirs: Int, result: Result<Link>) =
    assertEquals(theirs, assertIs<OtherVersion>(result.exceptionOrNull()).theirs)

private fun assertGuestRefuses(answer: ByteString) {
    assertFailsWith<IOException> { openAsGuest(Buffer().write(answer), Buffer(), CODE) }
}

class LinkTest {
    @Test
    fun `what one side sends the other receives, both ways and in order`() {
        val ends = connect()
        val host = ends.host.getOrThrow()
        val guest = ends.guest.getOrThrow()
        val messages = listOf(TEXT, ByteString.EMPTY, ByteArray(MAX_MESSAGE) { it.toByte() }.toByteString())
        messages.forEach {
            guest.send(it)
            assertEquals(it, host.receive())
            host.send(it)
            assertEquals(it, guest.receive())
        }
    }

    @Test
    fun `frames sent from several threads all arrive whole`() {
        val ends = connect()
        val messages = (0 until 50).map { "message $it".encodeUtf8() }
        messages.map { thread { ends.guest.getOrThrow().send(it) } }.forEach { it.join() }
        val received = messages.map { ends.host.getOrThrow().receive() }
        assertEquals(messages.toSet(), received.toSet())
    }

    @Test
    fun `an end between frames is null`() {
        val held = Held()
        held.wire.deliver(held.frame())
        held.wire.close()
        assertEquals(TEXT, held.host.receive())
        assertNull(held.host.receive())
    }

    @Test
    fun `another code is noticed on both sides and the host proves nothing`() {
        val ends = connect(JoinCode.parse("K7QM-2XRQ")!!)
        assertTrue(ends.host.exceptionOrNull() is IOException)
        assertTrue(ends.guest.exceptionOrNull() is IOException)
        assertEquals(HOST_HELLO.toLong(), ends.fromHost.passed.size)
    }

    @Test
    fun `the message is not to be read on the wire`() {
        val frame = Held().frame()
        assertEquals(-1, frame.indexOf(TEXT))
    }

    @Test
    fun `a flipped bit anywhere in a frame is refused`() {
        val size = Held().frame().size
        listOf(3, 4, size - 1).forEach { index ->
            val held = Held()
            held.wire.deliver(held.frame().flip(index))
            held.wire.close()
            assertFailsWith<IOException> { held.host.receive() }
        }
    }

    @Test
    fun `a replayed frame is refused`() {
        val held = Held()
        val frame = held.frame()
        held.wire.deliver(frame)
        held.wire.deliver(frame)
        assertEquals(TEXT, held.host.receive())
        assertFailsWith<IOException> { held.host.receive() }
    }

    @Test
    fun `a frame that overtakes another is refused`() {
        val held = Held()
        held.frame()
        held.wire.deliver(held.frame())
        assertFailsWith<IOException> { held.host.receive() }
    }

    @Test
    fun `a frame sent back to its sender is refused`() {
        val ends = connect()
        ends.fromGuest.held = Buffer()
        ends.guest.getOrThrow().send(TEXT)
        ends.fromHost.deliver(ends.fromGuest.take())
        assertFailsWith<IOException> { ends.guest.getOrThrow().receive() }
    }

    @Test
    fun `a truncated frame is no clean end`() {
        val size = Held().frame().size
        listOf(2, 4, size - 1).forEach { length ->
            val held = Held()
            held.wire.deliver(held.frame().substring(0, length))
            held.wire.close()
            assertFailsWith<IOException> { held.host.receive() }
        }
    }

    @Test
    fun `a length that is too long or too short is refused before the frame is read`() {
        listOf(MAX_MESSAGE + 17, Int.MAX_VALUE, -1, 15).forEach { length ->
            val held = Held()
            held.wire.deliver(Buffer().writeInt(length).readByteString())
            assertFailsWith<IOException> { held.host.receive() }
        }
    }

    @Test
    fun `a message too long to be received is not sent`() {
        val held = Held()
        assertFailsWith<IllegalArgumentException> { held.guest.send(ByteArray(MAX_MESSAGE + 1).toByteString()) }
    }

    @Test
    fun `a good hello is answered`() {
        val hello = guestHello()
        assertEquals(GUEST_HELLO, hello.size)
        assertEquals(HOST_HELLO, answerTo(hello).size)
    }

    @Test
    fun `a hello that is garbage or cut short gets no answer`() {
        val hello = guestHello()
        val garbage = "GET / HTTP/1.1\r\nHost: tablet\r\nUser-Agent: somebody else entirely\r\n\r\n".encodeUtf8()
        listOf(garbage, hello.flip(0), hello.substring(0, 40), ByteString.EMPTY).forEach {
            assertEquals(ByteString.EMPTY, answerTo(it))
        }
    }

    @Test
    fun `a key that is not on the curve gets no answer`() {
        val hello = guestHello()
        val zero = hello.substring(0, 6).toByteArray().copyOf(GUEST_HELLO).toByteString()
        val huge = ByteArray(GUEST_HELLO) { if (it < 6) hello[it] else -1 }.toByteString()
        listOf(hello.flip(5), hello.flip(GUEST_HELLO - 1), zero, huge).forEach {
            assertEquals(ByteString.EMPTY, answerTo(it))
        }
    }

    @Test
    fun `a guest refuses an answer that is none`() {
        val answer = answerTo(guestHello())
        val longSalt = Buffer().write(answer.substring(0, 5)).writeByte(255).write(ByteArray(255)).readByteString()
        assertGuestRefuses("SSH-2.0-OpenSSH_9.6\r\n".encodeUtf8())
        assertGuestRefuses(answer.flip(4))
        assertGuestRefuses(longSalt)
        assertGuestRefuses(answer.flip(HOST_HELLO - 1))
    }

    @Test
    fun `a newer guest and an older host both learn the other's version, and the host says only its head`() {
        val ends = connect(hostVersion = 1, guestVersion = 2)
        assertOtherVersion(2, ends.host)
        assertOtherVersion(1, ends.guest)
        assertEquals(head(1), ends.fromHost.passed.readByteString())
    }

    @Test
    fun `an older guest and a newer host both learn the other's version`() {
        val ends = connect(hostVersion = 200, guestVersion = 1)
        assertOtherVersion(1, ends.host)
        assertOtherVersion(200, ends.guest)
        assertEquals(head(200), ends.fromHost.passed.readByteString())
    }

    @Test
    fun `a host knows another version from the head alone, whatever follows it`() {
        val tails = listOf(ByteString.EMPTY, "something else".encodeUtf8(), ByteArray(100_000).toByteString())
        tails.forEach { tail ->
            val sent = Buffer()
            val hello = Buffer().write(head(7)).write(tail)
            val failure = assertFailsWith<OtherVersion> { openAsHost(hello, sent, KEY) }
            assertEquals(7, failure.theirs)
            assertEquals(head(LINK_VERSION), sent.readByteString())
            assertTrue(hello.size >= tail.size - 16 * 1024, "only so much of it is read")
        }
    }

    @Test
    fun `a guest knows another version from the head alone`() {
        val failure = assertFailsWith<OtherVersion> { openAsGuest(Buffer().write(head(255)), Buffer(), CODE) }
        assertEquals(255, failure.theirs)
    }

    @Test
    fun `the version is bound into the keys, so a forged one opens nothing`() {
        val ends = connect(hostVersion = 2, guestVersion = 1) { fromHost, fromGuest ->
            fromGuest.forge = { it.withVersion(2) }
            fromHost.forge = { it.withVersion(1) }
        }
        listOf(ends.host, ends.guest).forEach {
            val failure = it.exceptionOrNull()
            assertTrue(failure is IOException && failure !is OtherVersion, "$failure")
        }
    }

    @Test
    fun `a failed handshake closes the connection`() {
        val up = pipe()
        val down = pipe()
        up.sink.buffer().apply { writeUtf8("no hello of ours") }.close()
        assertFailsWith<IOException> { openAsHost(up.source.buffer(), down.sink.buffer(), KEY) }
        assertTrue(down.source.buffer().exhausted())
    }

    @Test
    fun `two sessions with the same code and message send different bytes`() {
        val first = Held()
        val second = Held()
        assertNotEquals(first.frame(), second.frame())
        assertNotEquals(guestHello(), guestHello())
    }

    @Test
    fun `the same message twice is sealed differently`() {
        val held = Held()
        assertNotEquals(held.frame(), held.frame())
    }

    @Test
    fun `a salt of the wrong size makes no host key`() {
        listOf(0, 15, 65).forEach {
            assertFailsWith<IllegalArgumentException> { HostKey(CODE, ByteArray(it).toByteString()) }
        }
    }
}
