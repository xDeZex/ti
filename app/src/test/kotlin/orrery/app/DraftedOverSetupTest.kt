package orrery.app

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import kotlin.test.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import orrery.app.ui.galaxy.finishDraft
import orrery.app.ui.galaxy.openDraft

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class DraftedOverSetupTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val device = Device()
    private var app by mutableStateOf(device.start())

    private fun tap(text: String) = compose.onNodeWithText(text).performScrollTo().performClick()

    @Test
    fun `the form entered before a drafted game is there after it and a restart`() {
        compose.setContent { key(app) { Shell(app) } }
        tap("New game")
        compose.openSeat(1)
        compose.onNodeWithContentDescription("Name of player 1").performScrollTo().performTextReplacement("Zed")
        compose.onNodeWithContentDescription("Back").performClick()

        compose.openDraft()
        compose.finishDraft()
        compose.onNodeWithText("Start a game with this draft").performClick()
        compose.onNodeWithText("Zed").assertDoesNotExist()
        compose.onNodeWithText("Start").performClick()
        compose.waitForIdle()
        assertNotNull(app.session.state.value)

        app = device.start()
        compose.waitForIdle()
        compose.runOnUiThread { app.navigator.home() }
        tap("New game")
        compose.onNodeWithText("Zed").assertExists()
    }
}
