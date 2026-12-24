package orrery.app

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

private val A_HOST = SharingState.Hosting("K7QM-2XRP", emptyList(), guests = 0)
private val A_FOLLOWER = SharingState.Following(connected = true)
private val A_SEARCH = SharingState.Following(connected = false)

/** What a shared game does while the app is out of sight. */
@OptIn(ExperimentalCoroutinesApi::class)
class BackgroundTest {
    private class Phone : Notices {
        var served = 0
        val running = MutableStateFlow(false)
        var call: String? = null
        var alerts = mutableListOf<String>()

        override fun serve() {
            served++
            running.value = true
        }

        override fun ring(words: String, alert: Boolean) {
            call = words
            if (alert) alerts += words
        }

        override fun hush() {
            call = null
        }
    }

    private class Evening(private val scope: TestScope) {
        val phone = Phone()
        val background = Background(phone)
        val sharing = MutableStateFlow<SharingState>(SharingState.Alone())
        val acts = MutableStateFlow(1)
        val seen = MutableStateFlow(true)
        val calls = MutableStateFlow<Call?>(null)

        init {
            scope.backgroundScope.launch { background.run(sharing, acts, seen, phone.running, calls) }
            scope.runCurrent()
        }

        fun <T> set(flow: MutableStateFlow<T>, value: T) {
            flow.value = value
            scope.runCurrent()
        }

        val keep get() = background.keep.value
    }

    @Test
    fun `a game that is not shared starts no service and calls nobody`() = runTest {
        val evening = Evening(this)
        evening.set(evening.calls, Call("1", "Anna, your turn"))
        evening.set(evening.seen, false)
        assertEquals(0, evening.phone.served)
        assertNull(evening.keep)
        assertNull(evening.phone.call)
    }

    @Test
    fun `joining keeps the app running until it has come to something, and calls nobody`() = runTest {
        val evening = Evening(this)
        evening.set(evening.calls, Call("1", "Anna, your turn"))
        evening.set(evening.sharing, SharingState.Joining)
        assertEquals(1, evening.phone.served)
        evening.set(evening.seen, false)
        assertEquals("Cancel", evening.keep?.action)
        assertNull(evening.phone.call)
        evening.set(evening.sharing, A_FOLLOWER)
        assertEquals("Disconnect", evening.keep?.action)
        assertEquals(1, evening.phone.served)
        evening.set(evening.sharing, SharingState.Alone("No answer."))
        assertNull(evening.keep)
    }

    @Test
    fun `joining by hand from a game that is no longer looked for is stayed for too`() {
        val given = SharingState.Following(connected = false, trying = false)
        assertNull(keepFor(given))
        assertEquals("Cancel", keepFor(given.copy(joining = true))?.action)
    }

    @Test
    fun `the service starts only while the app is visible, and ends with sharing`() = runTest {
        val evening = Evening(this)
        evening.set(evening.seen, false)
        evening.set(evening.sharing, A_HOST)
        assertEquals(0, evening.phone.served)
        evening.set(evening.seen, true)
        assertEquals(1, evening.phone.served)
        evening.set(evening.acts, 2)
        assertEquals(1, evening.phone.served, "not again at every act")
        evening.set(evening.sharing, SharingState.Alone())
        assertNull(evening.keep)
    }

    @Test
    fun `a service that runs is not started again, whoever comes and goes`() = runTest {
        val evening = Evening(this)
        evening.set(evening.sharing, A_HOST)
        evening.set(evening.sharing, A_HOST.copy(guests = 1))
        evening.set(evening.sharing, A_HOST.copy(guests = 2))
        evening.set(evening.seen, false)
        evening.set(evening.seen, true)
        assertEquals(1, evening.phone.served)
    }

    @Test
    fun `one that ends just as sharing begins anew is started again`() = runTest {
        val evening = Evening(this)
        evening.set(evening.sharing, A_HOST)
        evening.set(evening.sharing, SharingState.Alone())
        evening.set(evening.sharing, A_HOST)
        assertEquals(1, evening.phone.served)
        evening.set(evening.phone.running, false)
        assertEquals(2, evening.phone.served)
    }

    @Test
    fun `out of sight, a follower looks for its host for ten minutes and no longer`() = runTest {
        val evening = Evening(this)
        evening.set(evening.sharing, A_SEARCH)
        advanceTimeBy(1.hours)
        assertNotNull(evening.keep, "not while the app is visible")
        evening.set(evening.seen, false)
        advanceTimeBy(9.minutes)
        assertNotNull(evening.keep)
        advanceTimeBy(2.minutes)
        assertNull(evening.keep)
        evening.set(evening.phone.running, false)
        assertEquals(1, evening.phone.served, "not while the app is out of sight")
        evening.set(evening.seen, true)
        assertNotNull(evening.keep)
        assertEquals(2, evening.phone.served)
    }

    @Test
    fun `an act starts the time again, and a quiet game is let go after three hours`() = runTest {
        val evening = Evening(this)
        evening.set(evening.sharing, A_FOLLOWER)
        evening.set(evening.seen, false)
        advanceTimeBy(2.hours)
        evening.set(evening.acts, 2)
        advanceTimeBy(2.hours)
        assertNotNull(evening.keep)
        advanceTimeBy(2.hours)
        assertNull(evening.keep)
    }

    @Test
    fun `a host that nobody is connected to is let go after an hour`() = runTest {
        val evening = Evening(this)
        evening.set(evening.sharing, A_HOST)
        evening.set(evening.seen, false)
        advanceTimeBy(61.minutes)
        assertNull(evening.keep)
    }

    @Test
    fun `the notification says who is there, and its button what it does`() {
        assertEquals("No device is connected.", keepFor(A_HOST)?.text)
        assertEquals("2 devices are connected.", keepFor(A_HOST.copy(guests = 2))?.text)
        assertEquals("Stop sharing", keepFor(A_HOST)?.action)
        assertEquals("Disconnect", keepFor(A_FOLLOWER)?.action)
        assertEquals("Looking for the shared game", keepFor(A_SEARCH)?.title)
        assertNull(keepFor(SharingState.Following(connected = false, trying = false)))
    }

    @Test
    fun `a call rings out of sight, is replaced by the next and goes with the call or the app's return`() = runTest {
        val evening = Evening(this)
        evening.set(evening.sharing, A_FOLLOWER)
        evening.set(evening.seen, false)
        evening.set(evening.calls, Call("1", "Anna, your turn"))
        assertEquals("Anna, your turn", evening.phone.call)
        evening.set(evening.calls, Call("2", "Anna, vote"))
        assertEquals("Anna, vote", evening.phone.call)
        evening.set(evening.calls, null)
        assertNull(evening.phone.call)
        evening.set(evening.calls, Call("3", "Anna, your turn again"))
        evening.set(evening.seen, true)
        assertNull(evening.phone.call)
        assertEquals(listOf("Anna, your turn", "Anna, vote", "Anna, your turn again"), evening.phone.alerts)
    }

    @Test
    fun `a call seen in the app is there again out of sight, without being felt`() = runTest {
        val evening = Evening(this)
        evening.set(evening.sharing, A_FOLLOWER)
        evening.set(evening.calls, Call("1", "Anna, your turn"))
        assertNull(evening.phone.call)
        evening.set(evening.seen, false)
        assertEquals("Anna, your turn", evening.phone.call)
        assertEquals(emptyList(), evening.phone.alerts)
    }
}
