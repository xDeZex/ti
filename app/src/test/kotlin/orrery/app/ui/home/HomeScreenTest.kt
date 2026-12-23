package orrery.app.ui.home

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import orrery.app.Device
import orrery.app.PHONE
import orrery.app.Shell
import orrery.app.update.UpdateState
import orrery.app.update.release
import orrery.testkit.BEN
import orrery.testkit.game

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class HomeScreenTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `shows the name and the version`() {
        val app = Device().start()
        compose.setContent { Shell(app) }
        compose.onNodeWithText("Orrery").assertIsDisplayed()
        compose.onNodeWithText("Version 0.56").assertIsDisplayed()
        compose.onNodeWithText("Update available", substring = true).assertDoesNotExist()
    }

    @Test
    fun `opens a saved game`() {
        val device = Device()
        device.start(game(seats = 3) { points(BEN, 4) }).navigator.home()
        val app = device.start()
        compose.setContent { Shell(app) }
        compose.onNodeWithText("Ben 4, Anna 0, Cleo 0").performClick()
        compose.onNodeWithText("End turn").assertIsDisplayed()
    }

    @Test
    fun `the update badge leads to About`() {
        val app = Device().start()
        compose.setContent { Shell(app, UpdateState.Available(release(57))) }
        compose.onNodeWithText("Update available: 0.57").performClick()
        compose.onNodeWithText("Update to 0.57").assertIsDisplayed()
    }
}
