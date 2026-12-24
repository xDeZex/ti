package orrery.sync

import java.math.BigInteger
import java.security.GeneralSecurityException
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.PublicKey
import java.security.interfaces.ECPublicKey
import java.security.spec.ECFieldFp
import java.security.spec.ECGenParameterSpec
import java.security.spec.ECParameterSpec
import java.security.spec.ECPoint
import java.security.spec.ECPublicKeySpec
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import okio.Buffer
import okio.BufferedSink
import okio.BufferedSource
import okio.ByteString
import okio.ByteString.Companion.encodeUtf8
import okio.ByteString.Companion.toByteString
import okio.EOFException
import okio.IOException

/** The longest message a [Link] carries. */
const val MAX_MESSAGE = 1 shl 20

/**
 * PBKDF2 rounds: meant to take a mid-range phone a few hundred milliseconds. That is paid once per sharing by the host
 * and at every connection by a guest, and by whoever tries codes, for every code.
 */
private const val ITERATIONS = 200_000

/** The version of the handshake and the frames, raised when a device with the old one could not talk to the new. */
const val LINK_VERSION = 1

/**
 * Both hellos begin with this and a byte for the version: the head. It is the one part that no later version may
 * change, so that any two apps can tell which of them needs the update.
 */
private val MAGIC = "ORRY".encodeUtf8()

/** The most that any version's guest may send before it has read the host's head. */
private const val MOST_HELLO = 4096L
private val SALT_BYTES = 16..64
private const val COORDINATE_BYTES = 32
private const val POINT_BYTES = 1 + 2 * COORDINATE_BYTES
private const val UNCOMPRESSED = 4
private const val KEY_BITS = 256
private const val TAG_BYTES = 16

/** The stretched code of one sharing: made once by the host, so that a guest's connection costs it no PBKDF2. */
class HostKey(code: JoinCode, internal val salt: ByteString) {
    init {
        require(salt.size in SALT_BYTES) { "the salt has $SALT_BYTES bytes" }
    }

    internal val stretched = stretch(code, salt)
}

/**
 * The other side speaks version [theirs] of the handshake. It says so of itself and has proved nothing: it need not
 * have the code.
 */
class OtherVersion(val theirs: Int) : IOException("the other side speaks version $theirs of the handshake")

/** The host closed the connection when it had seen this device's proof: as a rule because it has another code. */
class NotLetIn(cause: Throwable) : IOException("the host did not take the code", cause)

/**
 * Blocks. Throws [IOException] and closes both ends when the other side has another code, is no Orrery, or closes, and
 * [OtherVersion] when it is an Orrery of another [version], which has then been told this one.
 *
 * @param onHello hears, on the calling thread, that the other side has said a whole hello; it has proved nothing yet
 */
fun openAsHost(
    source: BufferedSource,
    sink: BufferedSink,
    key: HostKey,
    version: Int = LINK_VERSION,
    onHello: () -> Unit = {},
): Link = handshake(source, sink) {
    val head = head(version)
    val spoken = source.readVersion()
    if (spoken != version) {
        // The head and nothing else: it says nothing about the game, not even the salt of its code.
        sink.write(head).flush()
        source.drain()
        throw OtherVersion(spoken)
    }
    val theirs = source.readByteString(POINT_BYTES.toLong())
    onHello()
    val pair = ephemeral()
    val secret = agree(pair, theirs)
    val hello = Buffer()
        .write(head)
        .writeByte(key.salt.size)
        .write(key.salt)
        .write(encode(pair.public))
        .readByteString()
    sink.write(hello).flush()
    val keys = Keys(secret, key.stretched, transcript = Buffer().write(head).write(theirs).write(hello))
    Link(source, sink, sendKey = keys.host, receiveKey = keys.guest).apply {
        // The guest proves itself first: a stranger gets nothing to test guesses against.
        expectProof()
        prove()
    }
}

/** As [openAsHost], from the joining side, which [NotLetIn] tells of another code. */
fun openAsGuest(source: BufferedSource, sink: BufferedSink, code: JoinCode, version: Int = LINK_VERSION): Link =
    handshake(source, sink) {
        val head = head(version)
        val pair = ephemeral()
        val mine = Buffer().write(head).write(encode(pair.public)).readByteString()
        sink.write(mine).flush()
        val spoken = source.readVersion()
        if (spoken != version) throw OtherVersion(spoken)
        val saltSize = source.readByte().toInt()
        if (saltSize !in SALT_BYTES) throw IOException("not an Orrery: a salt of $saltSize bytes")
        val salt = source.readByteString(saltSize.toLong())
        val theirs = source.readByteString(POINT_BYTES.toLong())
        val secret = agree(pair, theirs)
        val transcript = Buffer().write(mine).write(head).writeByte(saltSize).write(salt).write(theirs)
        val keys = Keys(secret, stretch(code, salt), transcript)
        Link(source, sink, sendKey = keys.guest, receiveKey = keys.host).apply {
            prove()
            try {
                expectProof()
            } catch (e: EOFException) {
                throw NotLetIn(e)
            }
        }
    }

/**
 * A sealed channel: each frame is its length and then AES-256-GCM, with a key per direction and the number of the
 * frame as nonce, so that a frame changed, repeated, left out or moved does not open. A link that has thrown is of no
 * further use.
 */
class Link internal constructor(
    private val source: BufferedSource,
    private val sink: BufferedSink,
    sendKey: ByteString,
    receiveKey: ByteString,
) {
    private val sealing = Direction(Cipher.ENCRYPT_MODE, sendKey)
    private val opening = Direction(Cipher.DECRYPT_MODE, receiveKey)

    /** Thread-safe, flushes. */
    fun send(message: ByteString) {
        require(message.size <= MAX_MESSAGE) { "a message of ${message.size} bytes" }
        synchronized(sealing) {
            val sealed = sealing.next(message)
            sink.writeInt(sealed.size).write(sealed).flush()
        }
    }

    /**
     * Blocks; null when the other side ended cleanly between frames. The end itself is not sealed: whoever can cut the
     * connection can also make it look clean.
     */
    fun receive(): ByteString? = synchronized(opening) {
        if (source.exhausted()) null else readFrame(TAG_BYTES..MAX_MESSAGE + TAG_BYTES)
    }

    /** An empty frame, which opens only for one who derived the same keys. */
    internal fun prove() = send(ByteString.EMPTY)

    internal fun expectProof() {
        // Exactly a tag: a longer GCM text could be made to open under many guessed keys at once.
        synchronized(opening) { readFrame(TAG_BYTES..TAG_BYTES) }
    }

    private fun readFrame(sizes: IntRange): ByteString {
        val size = source.readInt()
        if (size !in sizes) throw IOException("a frame of $size bytes")
        val sealed = source.readByteString(size.toLong())
        return try {
            opening.next(sealed)
        } catch (e: GeneralSecurityException) {
            throw IOException("a frame does not open: another code, or not what was sent", e)
        }
    }
}

/** One direction's cipher. Every call uses up a nonce, whether or not it succeeds in opening. */
private class Direction(private val mode: Int, key: ByteString) {
    private val key = SecretKeySpec(key.toByteArray(), "AES")
    private val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    private var count = 0L

    fun next(input: ByteString): ByteString {
        val nonce = Buffer().writeInt(0).writeLong(count++).readByteArray()
        cipher.init(mode, key, GCMParameterSpec(TAG_BYTES * 8, nonce))
        return cipher.doFinal(input.toByteArray()).toByteString()
    }
}

/** HKDF-SHA256: the code as salt, the ECDH secret as input, and a key per direction bound to both hellos. */
private class Keys(secret: ByteString, stretched: ByteString, transcript: Buffer) {
    private val master = secret.hmacSha256(stretched)
    private val hellos = transcript.readByteString().sha256()
    val guest = expand("orrery guest to host")
    val host = expand("orrery host to guest")

    /** The first block of HKDF-Expand, which is a whole key. */
    private fun expand(label: String) =
        Buffer().writeUtf8(label).write(hellos).writeByte(1).readByteString().hmacSha256(master)
}

private fun handshake(source: BufferedSource, sink: BufferedSink, open: () -> Link): Link {
    var done = false
    try {
        return open().also { done = true }
    } catch (e: GeneralSecurityException) {
        throw IOException("the handshake failed", e)
    } finally {
        // The other side waits for an answer: it has to learn that none comes.
        if (!done) {
            runCatching { sink.close() }
            runCatching { source.close() }
        }
    }
}

private fun head(version: Int): ByteString {
    require(version in 0..UByte.MAX_VALUE.toInt()) { "the version is one byte" }
    return Buffer().write(MAGIC).writeByte(version).readByteString()
}

/** Reads the other side's head, which every version begins with. */
private fun BufferedSource.readVersion(): Int {
    if (readByteString(MAGIC.size.toLong()) != MAGIC) throw IOException("not an Orrery")
    return readByte().toUByte().toInt()
}

/**
 * Takes what the other side has still to say until it closes: a connection closed with bytes unread is reset, and the
 * answer could be lost with it. The caller's time limit holds.
 */
private fun BufferedSource.drain() {
    val unread = Buffer()
    // Whatever goes wrong now, the answer has been given.
    runCatching {
        do {
            val got = read(unread, MOST_HELLO - unread.size)
        } while (got >= 0 && unread.size < MOST_HELLO)
    }
}

private fun stretch(code: JoinCode, salt: ByteString): ByteString {
    val spec = PBEKeySpec(code.characters.toCharArray(), salt.toByteArray(), ITERATIONS, KEY_BITS)
    return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded.toByteString()
}

private fun ephemeral(): KeyPair =
    KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()

/** The uncompressed point: 4, x, y. */
private fun encode(key: PublicKey): ByteString {
    val point = (key as ECPublicKey).w
    return Buffer()
        .writeByte(UNCOMPRESSED)
        .write(coordinate(point.affineX))
        .write(coordinate(point.affineY))
        .readByteString()
}

/** [value] in exactly [COORDINATE_BYTES]: BigInteger gives a sign byte too many or leading zeros too few. */
private fun coordinate(value: BigInteger): ByteArray {
    val bytes = value.toByteArray()
    val from = maxOf(0, bytes.size - COORDINATE_BYTES)
    val result = ByteArray(COORDINATE_BYTES)
    bytes.copyInto(result, COORDINATE_BYTES - (bytes.size - from), from)
    return result
}

/** The ECDH secret of [mine] and the other side's encoded point, which must lie on the curve. */
private fun agree(mine: KeyPair, theirs: ByteString): ByteString {
    val curve = (mine.public as ECPublicKey).params
    val key = KeyFactory.getInstance("EC").generatePublic(ECPublicKeySpec(decode(theirs, curve), curve))
    val agreement = KeyAgreement.getInstance("ECDH")
    agreement.init(mine.private)
    agreement.doPhase(key, true)
    return agreement.generateSecret().toByteString()
}

/** Checked here because not every provider does. P-256 has cofactor 1, so on the curve is enough. */
private fun decode(point: ByteString, params: ECParameterSpec): ECPoint {
    val p = (params.curve.field as ECFieldFp).p
    val x = BigInteger(1, point.substring(1, 1 + COORDINATE_BYTES).toByteArray())
    val y = BigInteger(1, point.substring(1 + COORDINATE_BYTES, POINT_BYTES).toByteArray())
    val right = (x * x * x + params.curve.a * x + params.curve.b).mod(p)
    if (point[0].toInt() != UNCOMPRESSED || x >= p || y >= p || (y * y).mod(p) != right) {
        throw IOException("not a point on the curve")
    }
    return ECPoint(x, y)
}
