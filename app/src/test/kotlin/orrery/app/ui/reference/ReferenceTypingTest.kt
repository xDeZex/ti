package orrery.app.ui.reference

import android.view.View
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import orrery.app.Device
import orrery.app.Screen
import orrery.app.Shell
import orrery.app.TABLET
import orrery.app.assertWhole
import orrery.app.cover
import orrery.catalog.reference.ReferenceIndex
import orrery.catalog.reference.referenceEntries
import orrery.game.clock.TimerRules
import orrery.testkit.CATALOG
import orrery.testkit.game

/** The tablet's keyboard as the tester had it, 368 dp of its 800, at 1.5 pixels to the dp. */
private const val KEYBOARD = 552

/** With the keyboard up what is found is in sight: the filters make room for it, and come back. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = TABLET)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ReferenceTypingTest {
    @get:Rule
    val compose = createComposeRule()

    private lateinit var view: View

    private fun open() {
        val app = Device().start(game(seats = 3) {}, Screen.Reference, TimerRules.Default)
        compose.setContent {
            view = LocalView.current
            Shell(app)
        }
    }

    private fun filter(name: String) = compose.onNode(hasText(name) and isSelectable())

    private fun type(text: String) {
        compose.onNode(hasSetTextAction()).performClick()
        compose.runOnIdle { view.cover(keyboard = KEYBOARD) }
        compose.onNode(hasSetTextAction()).performTextInput(text)
    }

    @Test
    fun `the first match is above the keyboard, and the filters come back after it`() {
        open()
        type("retreat")

        filter("Factions").assertDoesNotExist()
        filter("Base game").assertDoesNotExist()
        val first = ReferenceIndex(CATALOG.referenceEntries()).search("retreat").first()
        val row = compose.onAllNodes(hasText(first.title) and hasText(first.subtitle)).onFirst().assertWhole()
        assertTrue(row.fetchSemanticsNode().boundsInRoot.bottom <= view.height - KEYBOARD)

        compose.runOnIdle { view.cover() }
        filter("Factions").assertWhole()
    }

    @Test
    fun `a filter that is on stays in sight while typing`() {
        open()
        filter("Factions").performClick()
        type("a")

        filter("Factions").assertWhole()
    }
}
