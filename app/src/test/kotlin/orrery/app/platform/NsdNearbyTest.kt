package orrery.app.platform

import android.net.nsd.NsdManager
import android.net.wifi.WifiManager
import kotlin.test.assertEquals
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okio.ByteString.Companion.toByteString
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class NsdNearbyTest {
    private val context = RuntimeEnvironment.getApplication()
    private val wifi = shadowOf(context.getSystemService(WifiManager::class.java))
    private val nearby = NsdNearby(context) { ByteArray(it).toByteString() }

    @Test
    fun `the multicast lock is held while announcing`() {
        val announcement = nearby.announce(47800, "t")
        assertEquals(1, wifi.getActiveLockCount())
        announcement.close()
        assertEquals(0, wifi.getActiveLockCount())
    }

    @Test
    fun `the multicast lock is held while searching`(): Unit = runBlocking {
        val search = launch(Dispatchers.Unconfined) { nearby.find().collect() }
        assertEquals(1, wifi.getActiveLockCount())
        search.cancelAndJoin()
        assertEquals(0, wifi.getActiveLockCount())
    }

    // On Android 12, where a lookup cannot be ended.
    @Test
    @Config(sdk = [31])
    fun `after a lookup that is given up the next is asked through another client`() {
        val lookups = Lookups(context)
        val first = lookups.client
        assertSame(context.getSystemService(NsdManager::class.java), first)
        lookups.abandon()
        assertNotSame(first, lookups.client)
    }
}
