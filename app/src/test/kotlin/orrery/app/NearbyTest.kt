package orrery.app

import java.net.InetAddress
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import okio.ByteString.Companion.decodeHex
import okio.Closeable
import org.junit.Test
import orrery.game.GameId

class NearbyTest {
    private val game = GameId("0abcdefgh-xyz")
    private val nonce = "0001020304050607".decodeHex()

    private fun address(text: String) = InetAddress.getByName(text)

    private fun resolved(name: String, address: String = "192.168.1.20", tag: String? = "t") =
        Sighting.Resolved(name, listOf(address(address)), 47800, tag)

    private fun seen(vararg sightings: Sighting): List<List<NearbyHost>> =
        runBlocking { sightings.asList().asFlow().visible().toList() }

    private fun host(name: String, vararg addresses: String) =
        NearbyHost(name, addresses.map { "$it:47800" }.ifEmpty { listOf("192.168.1.20:47800") }, "t")

    @Test
    fun `a tag is recognised by who knows the game, and by nobody else`() {
        val tag = NearbyTag.of(game, nonce)
        assertTrue(NearbyTag.isOf(tag, game))
        assertFalse(NearbyTag.isOf(tag, GameId("0abcdefgh-xyy")))
        assertFalse(game.value in tag)
        assertNotEquals(tag, NearbyTag.of(game, "1001020304050607".decodeHex()))
    }

    @Test
    fun `what is no tag is nobody's`() {
        val tag = NearbyTag.of(game, nonce)
        listOf("", "zz", tag.dropLast(1), tag + "0", tag.uppercase(), "g".repeat(32)).forEach {
            assertFalse(NearbyTag.isOf(it, game), it)
        }
    }

    @Test
    fun `a host is listed once it is resolved, and gone once it is lost everywhere`() {
        val lists = seen(
            Sighting.Found("a", "wifi"),
            Sighting.Found("a", "hotspot"),
            resolved("a"),
            Sighting.Lost("a", "wifi"),
            Sighting.Lost("a", "hotspot"),
        )
        assertEquals(listOf(emptyList(), listOf(host("a")), emptyList()), lists)
    }

    @Test
    fun `hosts stay in the order they were seen, and a new address replaces the old`() {
        val lists = seen(
            Sighting.Found("a", ""),
            Sighting.Found("b", ""),
            resolved("b", "192.168.1.21"),
            resolved("a"),
            resolved("a", "192.168.1.22"),
        )
        assertEquals(listOf(host("a", "192.168.1.22"), host("b", "192.168.1.21")), lists.last())
    }

    @Test
    fun `an answer that comes after the loss lists nothing`() {
        val lists = seen(Sighting.Found("a", ""), Sighting.Lost("a", ""), resolved("a"))
        assertEquals(listOf(emptyList<NearbyHost>()), lists)
    }

    @Test
    fun `only IPv4 addresses are listed, the local ones first`() {
        val all = listOf("fe80::1", "127.0.0.1", "169.254.1.1", "10.0.0.2").map(::address)
        val lists = seen(Sighting.Found("a", ""), Sighting.Resolved("a", all, 47800, "t"))
        assertEquals(listOf(host("a", "10.0.0.2", "169.254.1.1")), lists.last())
    }

    @Test
    fun `what cannot be connected to is not listed`() {
        val lists = seen(
            Sighting.Found("a", ""),
            resolved("a", "fe80::1"),
            resolved("a", tag = null),
            Sighting.Resolved("a", listOf(address("10.0.0.2")), 0, "t"),
        )
        assertEquals(listOf(emptyList<NearbyHost>()), lists)
    }

    @Test
    fun `a search that fails leaves an empty list`() {
        val failing: Flow<Sighting> = flow {
            emit(Sighting.Found("a", ""))
            emit(resolved("a"))
            error("no search")
        }
        val lists = runBlocking { failing.visible().toList() }
        assertEquals(listOf(emptyList(), listOf(host("a")), emptyList()), lists)
    }

    @Test
    fun `an announced door is announced until it is closed`() {
        val did = mutableListOf<String>()
        val nearby = object : Nearby by Nearby.None {
            override fun announce(port: Int, tag: String): Closeable {
                did += "announce $port $tag"
                return Closeable { did += "withdraw" }
            }
        }
        val door = object : Door {
            override val port = 47800
            override val addresses = emptyList<String>()
            override val closed = false

            override fun accept(): Wire = error("nobody comes")

            override fun close() {
                did += "close"
            }
        }
        door.announced(nearby, "t").close()
        assertEquals(listOf("announce 47800 t", "withdraw", "close"), did)
    }
}
