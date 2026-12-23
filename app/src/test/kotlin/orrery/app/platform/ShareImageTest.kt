package orrery.app.platform

import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.core.content.IntentCompat
import androidx.test.core.app.ApplicationProvider
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class ShareImageTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `a picture goes to the share sheet as a readable png`() {
        lateinit var share: (Bitmap) -> Unit
        compose.setContent { share = rememberImageShare() }
        val shadow = shadowOf(ApplicationProvider.getApplicationContext<Application>())

        compose.runOnIdle { share(Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)) }
        var chooser: Intent? = null
        compose.waitUntil(5_000) {
            chooser = chooser ?: shadow.nextStartedActivity
            chooser != null
        }

        val send = assertNotNull(IntentCompat.getParcelableExtra(chooser!!, Intent.EXTRA_INTENT, Intent::class.java))
        assertEquals("image/png", send.type)
        val uri = assertNotNull(IntentCompat.getParcelableExtra(send, Intent.EXTRA_STREAM, Uri::class.java))
        assertEquals("content", uri.scheme)
    }
}
