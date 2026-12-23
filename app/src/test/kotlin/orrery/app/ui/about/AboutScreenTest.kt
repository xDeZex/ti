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
import orrery.app.PHONE
import orrery.app.Shell
import orrery.app.assertGrouped
import orrery.app.assertOneBrass
import orrery.app.update.UpdateState
import orrery.app.update.release

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class AboutScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private var update by mutableStateOf<UpdateState>(UpdateState.Idle)
    private val taps = mutableListOf<String>()

    @Before
    fun openAbout() {
        val app = Device().start()
        compose.setContent { Shell(app, update, onCheck = { taps += "check" }, onUpdate = { taps += "update" }) }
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
    fun `every state has one brass button at most and every control in a group`() {
        val states = listOf(
            UpdateState.Idle,
            UpdateState.Checking,
            UpdateState.UpToDate,
            UpdateState.Available(release(57, notes = "Faster start")),
            UpdateState.Downloading(release(57), 42),
            UpdateState.ReadyToInstall(release(57)),
            UpdateState.Installing(release(57)),
            UpdateState.Failed("No luck.", release = null),
            UpdateState.Failed("No luck.", release(57)),
        )
        for (state in states) {
            update = state
            compose.assertOneBrass()
            compose.assertGrouped()
        }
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
}
