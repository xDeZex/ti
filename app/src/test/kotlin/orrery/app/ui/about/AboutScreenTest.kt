package orrery.app.ui.about

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import kotlin.test.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import orrery.app.Device
import orrery.app.FakeSharing
import orrery.app.PHONE
import orrery.app.SharingState
import orrery.app.Shell
import orrery.app.update.UpdateState
import orrery.app.update.release

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class AboutScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private var update by mutableStateOf<UpdateState>(UpdateState.Idle)
    private val taps = mutableListOf<String>()

    private val sharing = FakeSharing()

    @Before
    fun openAbout() {
        val app = Device().start()
        compose.setContent {
            Shell(app, update, onCheck = { taps += "check" }, onUpdate = { taps += "update" }, sharing = sharing)
        }
        compose.onNodeWithText("About").performClick()
    }

    @Test
    fun `carries the legal notice`() {
        compose.onNodeWithText(
            "Orrery is an unofficial, fan-made, free tool. It is not affiliated with, endorsed or sponsored by " +
                "Fantasy Flight Games or Asmodee. Twilight Imperium is a trademark of Fantasy Flight Games.",
        ).assertIsDisplayed()
    }

    @Test
    fun `checks and updates on request`() {
        compose.onNodeWithText("Check for updates").performClick()
        update = UpdateState.Available(release(57))
        compose.onNodeWithText("Update to 0.57").performClick()
        assertEquals(listOf("check", "update"), taps)
    }

    @Test
    fun `an offer does not stand in the way of looking for a newer one`() {
        update = UpdateState.Available(release(57))
        compose.onNodeWithText("Check for updates").performClick()
        update = UpdateState.Failed("No luck.", release(57))
        compose.onNodeWithText("Check for updates").performClick()
        assertEquals(listOf("check", "check"), taps)
    }

    @Test
    fun `tells how the update is going`() {
        update = UpdateState.UpToDate
        compose.onNodeWithText("Up to date").assertIsDisplayed()
        update = UpdateState.Downloading(release(57), 42)
        compose.onNodeWithText("Downloading 42 %").assertIsDisplayed()
        update = UpdateState.Installing(release(57))
        compose.onNodeWithText("Installing").assertIsDisplayed()
    }

    @Test
    fun `a downloaded update is installed by a tap`() {
        update = UpdateState.ReadyToInstall(release(57))
        compose.onNodeWithText("Ready to install").assertIsDisplayed()
        compose.onNodeWithText("Install 0.57").performClick()
        assertEquals(listOf("update"), taps)
    }

    @Test
    fun `says what installing does to a shared game, and installs by the same tap`() {
        val ready = UpdateState.ReadyToInstall(release(57))
        val hosting = "This device shares a game. Installing disconnects the others until you open Orrery here again."
        update = ready
        compose.onNodeWithText("Installing ", substring = true).assertDoesNotExist()

        sharing.state.value = SharingState.Hosting("K7QM-2XRP", listOf("192.168.1.2:4711"), guests = 1)
        compose.onNodeWithText(hosting).assertIsDisplayed()
        update = UpdateState.Failed("No luck.", release(57), still = ready)
        compose.onNodeWithText(hosting).assertIsDisplayed()

        sharing.state.value = SharingState.Following(connected = true)
        compose.onNodeWithText(
            "This device is in a shared game. Installing disconnects it until you open Orrery again.",
        ).assertIsDisplayed()
        sharing.state.value = SharingState.Following(connected = false)
        compose.onNodeWithText("Installing ", substring = true).assertDoesNotExist()
        sharing.state.value = SharingState.Joining
        compose.onNodeWithText("This device is joining a game. Installing stops that.").assertIsDisplayed()

        compose.onNodeWithText("Install 0.57").performClick()
        assertEquals(listOf("update"), taps)
    }

    @Test
    fun `try again repeats the step that failed`() {
        update = UpdateState.Failed("No luck.", release = null)
        compose.onNodeWithText("No luck.").assertIsDisplayed()
        compose.onNodeWithText("Try again").performClick()
        update = UpdateState.Failed("No luck.", release(57))
        compose.onNodeWithText("Try again").performClick()
        assertEquals(listOf("check", "update"), taps)
    }

    @Test
    fun `after a failed check the download can still be installed`() {
        update = UpdateState.Failed("No luck.", release(57), still = UpdateState.ReadyToInstall(release(57)))
        compose.onNodeWithText("No luck.").assertIsDisplayed()
        compose.onNodeWithText("Install 0.57").performClick()
        compose.onNodeWithText("Check for updates").performClick()
        assertEquals(listOf("update", "check"), taps)
    }
}
