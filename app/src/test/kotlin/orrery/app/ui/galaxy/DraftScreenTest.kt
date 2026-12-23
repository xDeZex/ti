package orrery.app.ui.galaxy

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import kotlin.test.assertEquals
import kotlin.test.assertNull
import okio.Path.Companion.toPath
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import orrery.app.Device
import orrery.app.PHONE
import orrery.app.Shell
import orrery.app.ui.design.OrreryTheme
import orrery.game.SeatId
import orrery.testkit.CATALOG

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class DraftScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val app = Device().start()

    private fun tap(text: String) = compose.onNodeWithText(text).performScrollTo().performClick()

    private fun shows(text: String) = compose.onNodeWithText(text).assertExists()

    @Test
    fun `a typed name is the one whose turn it is called`() {
        compose.setContent { Shell(app) }
        compose.openDraft()
        repeat(6) { player ->
            compose.onNode(hasSetTextAction() and hasText("Player ${player + 1}"))
                .performScrollTo()
                .performTextInput("Name$player")
        }
        tap("Start draft")
        compose.onNode(hasText("Name", substring = true) and hasText("'s turn", substring = true)).assertExists()
    }

    @Test
    fun `the draft is there after leaving the screen and after a restart`() {
        val device = Device()
        var app by mutableStateOf(device.start())
        compose.setContent { key(app) { Shell(app) } }
        compose.openDraft()
        tap("Start draft")
        tap("Take slice 3")

        fun resume() {
            compose.waitUntil(timeoutMillis = 10_000) { compose.hasNode("Draft") }
            compose.onNodeWithText("Draft").performClick()
            compose.waitUntil(timeoutMillis = 10_000) { compose.hasNode("Pick 2 of 18 · round 1 of 3") }
        }
        // Back to the map, then home.
        tap("Back")
        tap("Back")
        tap("Galaxy")
        resume()

        compose.waitForIdle()
        app = device.start()
        compose.waitForIdle()
        resume()
    }

    @Test
    fun `a draft that cannot be read gives a new one`() {
        val device = Device()
        device.fileSystem.createDirectories("/files".toPath())
        device.fileSystem.write("/files/settings.json".toPath()) { writeUtf8("{\"galaxyDraft\":\"{nonsense\"}") }
        compose.setContent { Shell(device.start()) }
        compose.openDraft()
        shows("Start draft")
    }

    @Test
    fun `a pick is taken, passes the turn on and can be undone`() {
        compose.setContent { Shell(app) }
        compose.openDraft()
        tap("Start draft")
        compose.onNodeWithText("Undo").assertIsNotEnabled()

        tap("Take slice 1")

        shows("Pick 2 of 18 · round 1 of 3")
        compose.onNodeWithText("Take slice 1", substring = true).assertIsNotEnabled()
        compose.onNodeWithText("Undo").performClick()
        shows("Pick 1 of 18 · round 1 of 3")
        compose.onNodeWithText("Take slice 1").assertIsEnabled()
    }

    @Test
    fun `Keleres is picked with one of the free homes, which undo gives back`() {
        compose.setContent { Shell(app) }
        compose.openDraft()
        repeat(21) { compose.onNodeWithContentDescription("plus 1", substring = true).performScrollTo().performClick() }
        tap("Start draft")
        val xxcha = "The Council Keleres, home of The Xxcha Kingdom"

        tap(xxcha)

        compose.onNodeWithText("The Xxcha Kingdom").assertIsNotEnabled()
        compose.onNodeWithText("The Council Keleres · ", substring = true).assertIsNotEnabled()
        compose.onNode(hasText(xxcha) and hasClickAction()).assertDoesNotExist()
        compose.onNodeWithText("Undo").performClick()
        compose.onNodeWithText(xxcha).assertIsEnabled()
        compose.onNodeWithText("The Xxcha Kingdom").assertIsEnabled()
    }

    @Test
    fun `the pool cannot go below six and bans are counted`() {
        compose.setContent { Shell(app) }
        compose.openDraft()
        repeat(3) { compose.onNodeWithContentDescription("minus 1", substring = true).performScrollTo().performClick() }
        shows("Offered of 30")
        shows("6")
        compose.onNodeWithContentDescription("minus 1", substring = true).assertIsNotEnabled()

        tap("Ban factions (0 banned)")
        tap("The Winnu")
        shows("Offered of 29")
        shows("Banned: The Winnu")
    }

    @Test
    fun `after the last pick the board and its map string are shown, and undo reopens the draft`() {
        compose.setContent { Shell(app) }
        compose.openDraft()
        compose.finishDraft()

        shows("Draft complete")
        shows("Copy map string")
        compose.onNodeWithContentDescription("Centre: tile 112", substring = true).assertExists()
        compose.onNodeWithText("Also put beside the map: tile 82a", substring = true).assertExists()
        compose.onNodeWithText("Tiles to take out:", substring = true).assertExists()

        compose.onNodeWithText("Undo").performClick()
        shows("Pick 18 of 18 · round 3 of 3")
    }

    @Test
    fun `only a finished draft starts a game, and back from setup returns to it`() {
        compose.setContent { Shell(app) }
        compose.openDraft()
        val start = "Start a game with this draft"
        compose.onNodeWithText(start).assertDoesNotExist()
        compose.finishDraft()

        tap(start)
        shows("New game")
        assertNull(app.session.state.value)
        tap("Back")
        shows("Draft complete")

        tap(start)
        compose.onNodeWithText("Start").performClick()
        compose.waitForIdle()
        val setup = checkNotNull(app.session.state.value).game.setup
        assertEquals(6, setup.seats.mapNotNull { it.faction }.toSet().size)
        assertEquals(SeatId(0), setup.firstSpeaker)
    }

    @Test
    fun `the draft survives being restored`() {
        val restoration = StateRestorationTester(compose)
        restoration.setContent { OrreryTheme { GalaxyScreen(CATALOG, onBack = {}) } }
        tap("Draft")
        compose.waitUntil(timeoutMillis = 10_000) { compose.hasNode("Start draft") }
        tap("Start draft")
        tap("Take slice 3")

        restoration.emulateSavedInstanceStateRestore()

        compose.waitUntil(timeoutMillis = 10_000) { compose.hasNode("Pick 2 of 18 · round 1 of 3") }
    }
}
