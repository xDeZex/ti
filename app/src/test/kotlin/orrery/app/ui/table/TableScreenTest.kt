package orrery.app.ui.table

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
import orrery.app.Screen
import orrery.app.Shell
import orrery.testkit.game

/** The table view has no frame around it, so it shows the undo bar and the file's problem itself. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class TableScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val device = Device()

    @Test
    fun `an act is undone and redone from the table view`() {
        val app = device.start(game(seats = 3) { endTurn() }, Screen.Table)
        compose.setContent { Shell(app) }

        compose.onNodeWithText("Undo: Anna ended turn").performClick()
        compose.onNodeWithText("Redo: Anna ended turn").performClick()
        compose.onNodeWithText("Undo: Anna ended turn").assertIsDisplayed()
    }

    @Test
    fun `a game that cannot be changed says why on the table view`() {
        device.start(game(seats = 3), Screen.Table)
        device.damageOpenGame()
        val app = device.start()
        compose.setContent { Shell(app) }

        compose.onNodeWithText("cannot be changed", substring = true).assertIsDisplayed()
    }
}
