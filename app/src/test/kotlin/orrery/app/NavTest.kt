package orrery.app

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class NavTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun `the back gesture and the back button both return home`() {
        compose.setContent { Shell() }

        compose.onNodeWithText("About").performClick()
        compose.onNodeWithText("Check for updates").assertIsDisplayed()
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithText("Trade").assertIsDisplayed()

        compose.onNodeWithText("About").performClick()
        compose.onNodeWithText("Back").performClick()
        compose.onNodeWithText("Trade").assertIsDisplayed()
    }
}
