package orrery.app.ui.design

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import orrery.app.PHONE

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE) // Measures the text for real.
@Config(qualifiers = PHONE)
class UndoBarTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `an act too long for two lines loses its middle and keeps what was done`() {
        val act = "Maximiliana Featherstonehaugh of House Number Two used Leadership"
        compose.setContent { OrreryTheme { Window { UndoBar(act, null, {}, {}) } } }

        val results = mutableListOf<TextLayoutResult>()
        compose.onNodeWithContentDescription("Undo: $act", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        val shown = results.single().layoutInput.text.text

        assertTrue(shown.startsWith("Undo: Max"), shown)
        assertTrue("…" in shown && shown.endsWith("used Leadership"), shown)
        // Half a word reads like a fault.
        val words = "Undo: $act".split(' ')
        assertTrue(shown.split(' ', '…').all { it in words }, shown)
        assertFalse(results.single().hasVisualOverflow)
    }
}
