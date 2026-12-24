package orrery.sync

import kotlin.test.Test
import kotlin.test.assertNull
import okio.ByteString.Companion.encodeUtf8
import orrery.store.readRecord

/** What a broken or hostile device sends must be "cannot be read", never an Error that ends the app. */
class HostFaultNestingTest {
    /** 120 kB: below what a proposal may take. */
    private val small = "[".repeat(120_000)
    private val large = "[".repeat(MAX_MESSAGE - 1)

    @Test
    fun `a deeply nested message to the host is unreadable`() {
        assertNull(readToHost(small.encodeUtf8()))
    }

    @Test
    fun `a message of nothing but brackets to the host is unreadable`() {
        assertNull(readToHost(large.encodeUtf8()))
    }

    @Test
    fun `a deeply nested message to a joined device is unreadable`() {
        assertNull(readToGuest(small.encodeUtf8()))
    }

    @Test
    fun `a deeply nested line of a game is unreadable`() {
        assertNull(readRecord(small))
    }
}
