package orrery.app

import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import orrery.sync.Invitation

private const val LINK = "orrery://join/1/K7QM2XRP/192.168.1.20:47800"

/** How a link reaches the app. The activity is only created, never started: starting it looks for updates. */
@RunWith(RobolectricTestRunner::class)
@Config(application = App::class)
class InvitationIntentTest {
    private val context = ApplicationProvider.getApplicationContext<App>()

    private fun view(link: String = LINK) =
        Intent(Intent.ACTION_VIEW, Uri.parse(link)).setClass(context, MainActivity::class.java)

    private fun invited(): String? {
        val app = runBlocking { context.graph.app.await() }
        shadowOf(Looper.getMainLooper()).idle()
        return (app.invitation as Invitation?)?.link.also { app.answerInvitation() }
    }

    private fun start(intent: Intent, saved: Bundle? = null) =
        Robolectric.buildActivity(MainActivity::class.java, intent).create(saved)

    @Test
    fun `a browser's link finds the app`() {
        val asked = Intent(Intent.ACTION_VIEW, Uri.parse(LINK))
            .addCategory(Intent.CATEGORY_BROWSABLE)
            .setPackage(context.packageName)
        val found = context.packageManager.resolveActivity(asked, PackageManager.MATCH_DEFAULT_ONLY)
        assertEquals(MainActivity::class.java.name, found?.activityInfo?.name)
    }

    @Test
    fun `a link starts the app with its invitation`() {
        start(view())
        assertEquals(LINK, invited())
    }

    @Test
    fun `a running app is given the next one`() {
        val activity = start(Intent(context, MainActivity::class.java))
        assertNull(invited())
        activity.newIntent(view())
        assertEquals(LINK, invited())
    }

    @Test
    fun `an intent is not answered twice`() {
        start(view(), saved = Bundle())
        assertNull(invited())
        start(view().addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY))
        assertNull(invited())
    }
}
