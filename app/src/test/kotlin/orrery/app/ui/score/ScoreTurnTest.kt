package orrery.app.ui.score

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import orrery.app.Device
import orrery.app.Screen
import orrery.app.Shell
import orrery.app.TABLET
import orrery.app.tap
import orrery.catalog.ObjectiveId
import orrery.testkit.game

/** Score has two layouts on a tablet; turning it from one to the other, and back, keeps what was open and typed. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = TABLET)
class ScoreTurnTest {
    @get:Rule
    val compose = createComposeRule()

    private var wide by mutableStateOf(true)

    private val app = Device().start(game(seats = 3) { reveal(ObjectiveId("corner")) }, Screen.Score)

    private fun show() = compose.setContent { Screen() }

    @androidx.compose.runtime.Composable
    private fun Screen() = Box(Modifier.requiredSize(if (wide) 1280.dp else 800.dp, 800.dp)) { Shell(app) }

    private fun turn() {
        wide = !wide
        compose.waitForIdle()
    }

    private fun field(label: String) = compose.onNode(hasSetTextAction() and hasText(label))

    private fun press(description: String) =
        compose.onNodeWithContentDescription(description).performScrollTo().performClick()

    private fun staysTyped(label: String) {
        field(label).performTextInput("zzz")
        turn()
        field(label).assertTextContains("zzz")
        turn()
        field(label).assertTextContains("zzz")
    }

    private fun stays(text: String) {
        turn()
        compose.onNodeWithText(text).assertExists()
        turn()
        compose.onNodeWithText(text).assertExists()
    }

    @Test
    fun `the search for an objective to reveal stays`() {
        show()
        compose.tap("Reveal an objective")
        staysTyped("Search objectives")
    }

    @Test
    fun `the search for an objective opened upright stays`() {
        wide = false
        show()
        compose.tap("Reveal an objective")
        staysTyped("Search objectives")
    }

    @Test
    fun `a seat's secret sheet stays`() {
        show()
        press("Anna: secret objective")
        staysTyped("Search secrets")
    }

    @Test
    fun `the ledger's secret sheet stays`() {
        show()
        press("1. Anna 0")
        compose.tap("Score a secret")
        staysTyped("Search secrets")
    }

    @Test
    fun `editing the public objectives stays on`() {
        show()
        compose.tap("Edit")
        stays("Done")
    }

    @Test
    fun `the question who has won stays`() {
        show()
        compose.tap("End the game now")
        stays("Who has won?")
    }

    @Test
    fun `what was open is open again after a kill`() {
        val restoration = StateRestorationTester(compose)
        restoration.setContent { Screen() }
        compose.tap("Edit")
        press("Anna: secret objective")
        restoration.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("Anna's secrets").assertIsDisplayed()
        compose.onNodeWithText("Done").assertExists()
    }
}
