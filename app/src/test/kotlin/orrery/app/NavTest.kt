package orrery.app

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import kotlin.test.assertEquals
import okio.Path.Companion.toPath
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import orrery.store.Theme
import orrery.testkit.BEN
import orrery.testkit.game

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class NavTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val device = Device()
    private var app by mutableStateOf(device.start())

    /** The process is killed, and the app started again. */
    private fun restart() {
        compose.waitForIdle()
        app = device.start()
        compose.waitForIdle()
    }

    private fun show() = compose.setContent { key(app) { Shell(app) } }

    private fun tap(text: String) = compose.onNodeWithText(text).performScrollTo().performClick()

    private fun typeName(name: String) =
        compose.onNodeWithContentDescription("Name of player 1").performScrollTo().performTextReplacement(name)

    private fun seesName(name: String) = compose.onNodeWithText(name).assertExists()

    @Test
    fun `what was entered in setup is there after leaving it and after a restart`() {
        show()
        tap("New game")
        typeName("Ada")
        tap("Back")
        tap("New game")
        seesName("Ada")

        tap("Back")
        restart()
        tap("New game")
        seesName("Ada")

        // Killed while setup is on the screen.
        restart()
        seesName("Ada")
    }

    @Test
    fun `starting the game clears the setup draft`() {
        show()
        tap("New game")
        typeName("Ada")
        compose.onNodeWithText("Start").performClick()
        compose.runOnUiThread { app.navigator.home() }
        tap("New game")
        compose.onNodeWithText("Ada").assertDoesNotExist()
    }

    @Test
    fun `setup can be started over, and that can be taken back`() {
        show()
        tap("New game")
        compose.onNodeWithText("Start over").assertDoesNotExist()
        typeName("Ada")
        tap("Start over")
        compose.onNodeWithText("Ada").assertDoesNotExist()
        tap("Undo start over")
        seesName("Ada")

        tap("Start over")
        restart()
        compose.onNodeWithText("Ada").assertDoesNotExist()
    }

    @Test
    fun `a setup draft that cannot be read gives a new one`() {
        device.fileSystem.createDirectories("/files".toPath())
        listOf("{nonsense", """{"count":99}""", """{"seats":[]}""").forEach { damaged ->
            device.fileSystem.write("/files/settings.json".toPath()) {
                val quoted = damaged.replace("\"", "\\\"")
                writeUtf8("""{"setupDraft":"$quoted","theme":"day"}""")
            }
            assertEquals(Theme.Day, device.start().theme)
        }
        app = device.start()
        show()
        tap("New game")
        compose.onNodeWithText("6 players").assertIsSelected()
    }

    @Test
    fun `a game that is over leads from Now to its summary, and back returns`() = summaryFromNow()

    @Test
    @Config(qualifiers = TABLET)
    fun `so it does on a tablet`() = summaryFromNow()

    private fun summaryFromNow() {
        app = device.start(
            game(seats = 3) {
                points(BEN, 10)
                endGame(BEN)
            },
        )
        show()

        compose.onNodeWithText("Game summary").assertInReach().performClick()
        compose.onNodeWithText("Summary").assertIsSelected()
        compose.onNodeWithText("Share as image").assertIsDisplayed()

        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithText("Game summary").assertIsDisplayed()
    }

    @Test
    fun `a game that is still running has no way to a summary on Now`() {
        app = device.start(game(seats = 3))
        show()
        compose.onNodeWithText("Game summary").assertDoesNotExist()
    }

    @Test
    fun `the back gesture and the back button both return home`() {
        val app = Device().start()
        compose.setContent { Shell(app) }

        compose.onNodeWithText("About").performClick()
        compose.onNodeWithText("Check for updates").assertIsDisplayed()
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithText("New game").assertIsDisplayed()

        compose.onNodeWithText("About").performClick()
        compose.onNodeWithText("Back").performClick()
        compose.onNodeWithText("New game").assertIsDisplayed()
    }
}
