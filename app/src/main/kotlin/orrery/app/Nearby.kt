package orrery.app

import java.net.Inet4Address
import java.net.InetAddress
import java.util.logging.Level
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import okio.Buffer
import okio.ByteString
import okio.ByteString.Companion.decodeHex
import okio.ByteString.Companion.encodeUtf8
import okio.Closeable
import orrery.game.GameId

/**
 * Finds hosts on the local network (docs/SYNC.md, "Found on the network"). A convenience beside [Network]: nothing here
 * throws, and what cannot be done is logged and finds nothing.
 */
interface Nearby {
    /** Says that a host listens on [port], with its [tag], until closed. Returns at once. */
    fun announce(port: Int, tag: String): Closeable

    /** The hosts that can be seen now, the first seen first. It looks only while it is collected. */
    fun find(): Flow<List<NearbyHost>>

    /** Where nothing can be found. */
    object None : Nearby {
        override fun announce(port: Int, tag: String) = Closeable {}

        override fun find(): Flow<List<NearbyHost>> = flowOf(emptyList())
    }
}

/**
 * A host as it was announced. Anybody on the network can announce anything: only the sealed channel tells whether it is
 * one.
 *
 * @property key the same for as long as this announcement lasts
 * @property addresses where to reach it, the likeliest first: "192.168.1.20:47800"; never empty
 * @property tag tells those who know a game whether this is its host, see [NearbyTag]
 */
data class NearbyHost(val key: String, val addresses: List<String>, val tag: String)

/**
 * What a host says about its game: a random number, and the HMAC of it under the game's id. Who has the game recognises
 * it, also from another host that took over; everybody else sees random bytes, different at every announcement. It is
 * not made from the join code, which has 40 bits: any tag under it could be tried against all of them in minutes.
 */
object NearbyTag {
    private const val NONCE_BYTES = 8
    private const val MAC_BYTES = 8
    private const val LABEL = "orrery nearby"
    private const val HEX = "0123456789abcdef"

    /** [nonce] is eight random bytes. */
    fun of(game: GameId, nonce: ByteString): String {
        require(nonce.size == NONCE_BYTES)
        val mac = Buffer().writeUtf8(LABEL).write(nonce).readByteString().hmacSha256(game.value.encodeUtf8())
        return nonce.hex() + mac.substring(0, MAC_BYTES).hex()
    }

    /** Whether [tag], as it came from the network, is one of [game]. */
    fun isOf(tag: String, game: GameId): Boolean = tag.length == 2 * (NONCE_BYTES + MAC_BYTES) &&
        tag.all { it in HEX } &&
        of(game, tag.take(2 * NONCE_BYTES).decodeHex()) == tag
}

/**
 * Tells [onHosts] which of the hosts that can be seen say they are of [game], whenever that changes, while the app is
 * [seen]. What it does with one answer ends when the next one comes.
 */
internal suspend fun Nearby.hostsOf(game: GameId, seen: Flow<Boolean>, onHosts: suspend (List<NearbyHost>) -> Unit) =
    seen.distinctUntilChanged().collectLatest { looking ->
        if (looking) {
            find().map { hosts -> hosts.filter { NearbyTag.isOf(it.tag, game) } }
                .distinctUntilChanged()
                .collectLatest(onHosts)
        }
    }

/** The same door, announced on [nearby] until it is closed. */
internal fun Door.announced(nearby: Nearby, tag: String): Door {
    val door = this
    val announcement = nearby.announce(port, tag)
    return object : Door by door {
        override fun close() {
            announcement.close()
            door.close()
        }
    }
}

/**
 * What a search reports, as it happens. One service can be seen on several networks: [on] says which.
 */
internal sealed interface Sighting {
    val name: String

    data class Found(override val name: String, val on: String) : Sighting

    data class Resolved(override val name: String, val addresses: List<InetAddress>, val port: Int, val tag: String?) :
        Sighting

    data class Lost(override val name: String, val on: String) : Sighting
}

/** More than the games of one place: what comes after is not listed, so that nobody can fill the memory. */
private const val MOST_HOSTS = 32

private class Instance {
    val on = mutableSetOf<String>()
    var host: NearbyHost? = null
}

/** The hosts that can be seen after each of these. */
internal fun Flow<Sighting>.visible(): Flow<List<NearbyHost>> {
    val sightings = this
    return flow {
        val seen = LinkedHashMap<String, Instance>()
        emit(emptyList())
        sightings.collect { sighting ->
            val name = sighting.name
            when (sighting) {
                is Sighting.Found -> if (name in seen || seen.size < MOST_HOSTS) {
                    seen.getOrPut(name, ::Instance).on += sighting.on
                }

                // One that is resolved after it was lost stays lost.
                is Sighting.Resolved -> seen[name]?.let { it.host = sighting.host() ?: it.host }

                is Sighting.Lost -> seen[name]?.let {
                    it.on -= sighting.on
                    if (it.on.isEmpty()) seen -= name
                }
            }
            emit(seen.values.mapNotNull { it.host })
        }
    }.distinctUntilChanged().catch {
        logger.log(Level.WARNING, "The network cannot be searched", it)
        emit(emptyList())
    }
}

/** Null when it cannot be connected to: without a tag, or without an IPv4 address, which [Network] takes alone. */
private fun Sighting.Resolved.host(): NearbyHost? {
    val reachable = addresses.filterIsInstance<Inet4Address>()
        .filterNot { it.isLoopbackAddress || it.isAnyLocalAddress || it.isMulticastAddress }
        .sortedByDescending { it.isSiteLocalAddress }
        .mapNotNull { address -> address.hostAddress?.let { "$it:$port" } }
    return if (tag == null || reachable.isEmpty() || port !in 1..65_535) null else NearbyHost(name, reachable, tag)
}
