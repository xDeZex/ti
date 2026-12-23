package orrery.app

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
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
    fun `setup entered anew starts fresh`() {
        val app = Device().start()
        compose.setContent { Shell(app) }

        compose.onNodeWithText("New game").performClick()
        compose.onNodeWithContentDescription("Name of player 1").performScrollTo().performTextReplacement("Ada")
        compose.onNodeWithText("Back").performScrollTo().performClick()
        compose.onNodeWithText("New game").performClick()
        compose.onNodeWithText("Ada").assertDoesNotExist()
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
