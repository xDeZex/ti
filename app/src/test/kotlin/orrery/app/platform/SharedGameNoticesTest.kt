package orrery.app.platform

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import orrery.app.App
import orrery.app.MainActivity

@RunWith(RobolectricTestRunner::class)
class SharedGameNoticesTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val manager = context.getSystemService(NotificationManager::class.java)
    private val notices = AndroidNotices(context)

    @Test
    fun `the call is felt and not heard, shows on the lock screen and opens the game`() {
        assertEquals(emptyList(), manager.notificationChannels, "no channel before the first call")
        notices.ring("Anna, your turn", alert = true)

        val channel = manager.notificationChannels.single()
        assertEquals("Your turn", channel.name)
        assertEquals(NotificationManager.IMPORTANCE_HIGH, channel.importance)
        assertNull(channel.sound)
        assertTrue(channel.shouldVibrate())
        val call = shadowOf(manager).allNotifications.single()
        assertEquals("Anna, your turn", call.extras.getString(Notification.EXTRA_TITLE))
        assertEquals(Notification.VISIBILITY_PUBLIC, call.visibility)
        assertEquals(30 * 60_000L, call.timeoutAfter, "for an app that is killed and cannot take it away")
        val opened = assertNotNull(shadowOf(call.contentIntent).savedIntent)
        assertEquals(MainActivity.OPEN_GAME, opened.action)

        notices.hush()
        assertEquals(emptyList(), shadowOf(manager).allNotifications)
    }

    /** The first has nothing to run for by now; the second is still on its way, and Android wants it answered. */
    @Test
    @Config(application = App::class)
    fun `a service that ends stops no start that has not come yet`() {
        val service = Robolectric.buildService(SharedGameService::class.java).create().startCommand(0, 1)
        runBlocking { (context as App).graph.app.await() }
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(shadowOf(service.get()).isStoppedBySelf)
        assertEquals(1, shadowOf(service.get()).stopSelfResultId)
        service.startCommand(0, 2)
        assertEquals(2, shadowOf(service.get()).stopSelfResultId)
    }

    /** As the launcher icon does: what was on the screen stays there, and nothing is started on top. */
    @Test
    @Config(application = App::class)
    fun `a tap on the ongoing notification brings the app back as it was`() {
        val service = Robolectric.buildService(SharedGameService::class.java).create().startCommand(0, 1).get()
        notices.ring("Anna, your turn", alert = true)

        val ongoing = assertNotNull(shadowOf(service).lastForegroundNotification).contentIntent
        val tapped = assertNotNull(shadowOf(ongoing).savedIntent)
        assertEquals(Intent.ACTION_MAIN, tapped.action)
        assertEquals(setOf(Intent.CATEGORY_LAUNCHER), tapped.categories)
        assertEquals(MainActivity::class.java.name, tapped.component?.className)
        assertTrue(tapped.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
        // Android takes two that differ only in their extras for one, and the call would lose where it leads.
        val call = shadowOf(manager).getNotification(2).contentIntent
        assertEquals(MainActivity.OPEN_GAME, shadowOf(call).savedIntent.action)
    }

    @Test
    @Config(application = App::class)
    fun `the service shows one quiet notification with one button`() {
        val service = Robolectric.buildService(SharedGameService::class.java).create().startCommand(0, 1).get()

        val shown = assertNotNull(shadowOf(service).lastForegroundNotification)
        assertEquals(1, shown.actions.size)
        assertEquals(NotificationManager.IMPORTANCE_LOW, manager.getNotificationChannel(shown.channelId).importance)
    }
}
