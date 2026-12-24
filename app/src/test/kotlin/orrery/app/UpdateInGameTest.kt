package orrery.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import orrery.app.update.UpdateState
import orrery.app.update.release
import orrery.testkit.game

/** An update closes the app, so it must stay away from an open game. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class UpdateInGameTest {
    @get:Rule
    val compose = createComposeRule()

    private var update by mutableStateOf<UpdateState>(UpdateState.Available(release(57)))

    @Test
    fun `no screen of a game offers the update`() {
        val app = Device().start(game(seats = 3) {})
        compose.setContent { Shell(app, update) }
        val inGame = listOf(
            Screen.Now, Screen.Score, Screen.Players, Screen.Tools, Screen.Table, Screen.Combat,
            Screen.Reference, Screen.Laws, Screen.Frontier, Screen.Timeline,
            Screen.Devices,
        )
        for (screen in inGame) {
            compose.runOnIdle { app.navigator.switchTo(screen) }
            compose.onNodeWithText("Update", substring = true).assertDoesNotExist()
        }
        compose.runOnIdle { app.navigator.home() }
        compose.onNodeWithText("Update available: 0.57").assertIsDisplayed()
    }

    @Test
    fun `the app may close only when nothing is open`() {
        val app = Device().start(game(seats = 3) {})
        compose.setContent { Shell(app, update) }
        compose.onNodeWithText("Score").performClick()
        compose.runOnIdle { assertFalse(app.nothingOpen) }
        compose.runOnIdle { assertFalse(app.nothingOnScreen) }

        compose.runOnIdle { app.navigator.home() }
        compose.runOnIdle { assertTrue(app.nothingOpen) }
    }

    @Test
    fun `no game can be opened while the update installs`() {
        val device = Device()
        device.start(game(seats = 3) {}).navigator.home()
        val app = device.start()
        compose.setContent { Shell(app, update) }
        update = UpdateState.Installing(release(57))
        compose.onNodeWithText("Installing").assertIsDisplayed()
        compose.onNodeWithText("New game").assertDoesNotExist()
        compose.onNodeWithText("Anna 0", substring = true).assertDoesNotExist()
    }
}
