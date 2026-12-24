package orrery.sync

import kotlin.test.Test
import kotlin.test.assertTrue
import orrery.game.GameId
import orrery.store.hashOf

/** What devices with the code can make the host hold on to. */
class HostFaultMemoryTest {
    @Test
    fun `unfinished offers of all guests together stay within one game's limit or so`() {
        val host = Host(GameId("one"), Reign(1, "me"), listOf("header", "a"), ::hashOf)
        val line = "x".repeat(MAX_LINE - 16)
        // Thirty of these are just under what one game may take.
        val offered = List(30) { line }
        var held = 0L
        for (guest in 1..16) {
            host.receive(guest, Hello(PROTOCOL), now = 0)
            var from = 2
            for (one in offered) {
                host.receive(guest, Rest(from, listOf(one), of = 2 + offered.size + 1), now = 0)
                if (!host.knows(guest)) break
                from++
                held += one.length
            }
        }
        assertTrue(held <= 2 * MOST_CHARACTERS, "the host holds ${held shr 20} M characters of unfinished offers")
    }
}
