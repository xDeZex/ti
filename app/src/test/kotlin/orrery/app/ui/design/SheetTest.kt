package orrery.app.ui.design

import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performTextInput
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import orrery.app.Device
import orrery.app.PHONE
import orrery.app.Screen
import orrery.app.Shell
import orrery.app.tap
import orrery.testkit.game

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class SheetTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun `what was typed stays when the system's text size changes, and grows with it`() {
        val app = Device().start(game(seats = 3), Screen.Score)
        compose.setContent { Shell(app) }
        compose.tap("Reveal an objective")
        compose.onNode(hasSetTextAction()).performTextInput("zzz")
        val before = titleHeight()

        textSize(1.5f)

        compose.onNode(hasSetTextAction()).assertTextContains("zzz")
        assertTrue(titleHeight() > before)
    }

    private fun titleHeight() = compose.onNode(hasText("Reveal an objective") and hasAnyAncestor(isDialog()))
        .fetchSemanticsNode().size.height

    /** As Android does with a change the activity handles itself: its resources change and every window is told. */
    @Suppress("DEPRECATION")
    private fun textSize(scale: Float) {
        compose.runOnUiThread {
            val resources = compose.activity.resources
            val config = Configuration(resources.configuration).apply { fontScale = scale }
            resources.updateConfiguration(config, resources.displayMetrics)
            listOfNotNull(compose.activity.window, ShadowDialog.getLatestDialog().window)
                .forEach { it.decorView.dispatchConfigurationChanged(config) }
        }
        compose.waitForIdle()
    }
}
