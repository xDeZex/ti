package orrery.app

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsSelected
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
import orrery.app.ui.galaxy.hasNode
import orrery.app.ui.galaxy.openDraft

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class DraftedOverSetupTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val device = Device()
    private var app by mutableStateOf(device.start())

    @Test
    fun `the form entered before a drafted game is there after it and a restart`() {
        compose.setContent { key(app) { Shell(app) } }
        compose.tap("New game")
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
        compose.tap("New game")
        compose.onNodeWithText("Zed").assertExists()
    }

    @Test
    fun `back from a drafted setup and back again keeps what was changed since`() {
        compose.setContent { key(app) { Shell(app) } }
        compose.tap("New game")
        compose.tap("Draft map, factions and seats")
        compose.waitUntil(timeoutMillis = 10_000) { compose.hasNode("Start draft") }
        compose.finishDraft()
        compose.onNodeWithText("Start a game with this draft").performClick()
        compose.onNodeWithContentDescription("14 points").performScrollTo().performClick()

        // Back to the draft, and back to the form the draft was asked for from.
        repeat(2) { back() }
        compose.onNodeWithContentDescription("14 points").performScrollTo().assertIsSelected()
    }

    private fun back() {
        compose.waitForIdle()
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }
}
