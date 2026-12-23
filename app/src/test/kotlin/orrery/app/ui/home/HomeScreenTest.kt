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
import orrery.app.PHONE
import orrery.app.Shell
import orrery.app.update.UpdateState
import orrery.app.update.release

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class HomeScreenTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `shows the name, the version and the current strategy cards`() {
        compose.setContent { Shell() }
        compose.onNodeWithText("Orrery").assertIsDisplayed()
        compose.onNodeWithText("Version 0.56").assertIsDisplayed()
        compose.onNodeWithText("Trade").assertIsDisplayed()
        compose.onNodeWithText("Warfare").assertIsDisplayed()
        compose.onNodeWithText("Old Warfare").assertDoesNotExist()
        compose.onNodeWithText("Update available", substring = true).assertDoesNotExist()
    }

    @Test
    fun `is usable before the catalog has loaded`() {
        compose.setContent { Shell(catalog = null) }
        compose.onNodeWithText("About").assertIsDisplayed()
    }

    @Test
    fun `the update badge leads to About`() {
        compose.setContent { Shell(UpdateState.Available(release(57))) }
        compose.onNodeWithText("Update available: 0.57").performClick()
        compose.onNodeWithText("Update to 0.57").assertIsDisplayed()
    }
}
