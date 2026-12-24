package orrery.app.ui.design

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import orrery.app.LARGEST_TEXT
import orrery.app.LONG_NAMES
import orrery.app.PHONE
import orrery.app.SMALL_PHONE
import orrery.app.assertReads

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

    @Test
    fun `a name that cannot be shortened gives way to what was done`() {
        val names = List(4) { "Maximiliana Featherstonehaugh of House ${it + 1}" }
        val act = "${names[1]} used Leadership"
        compose.setContent { OrreryTheme { Window { UndoBar(act, null, {}, {}, names = names) } } }

        val results = mutableListOf<TextLayoutResult>()
        compose.onNodeWithContentDescription("Undo: $act", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        val shown = results.single().layoutInput.text.text

        assertTrue(shown.startsWith("Undo: Max") && shown.endsWith("used Leadership"), shown)
    }

    @Test
    fun `of an act and what followed from it, what was done stays whole`() {
        val act = "Anna is eliminated, Ben is speaker"
        compose.setContent {
            OrreryTheme { Window { UndoBar(act, null, {}, {}, Modifier.width(300.dp), listOf("Anna", "Ben")) } }
        }

        val results = mutableListOf<TextLayoutResult>()
        compose.onNodeWithContentDescription("Undo: $act", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        assertEquals("Undo: Anna is eliminated, …", results.single().layoutInput.text.text)
        assertFalse(results.single().hasVisualOverflow)
    }

    @Test
    @Config(qualifiers = SMALL_PHONE)
    fun `a long name is shortened before the act or whose it was is lost`() {
        val passed = "Bartholomew Oyelaran-Smythe passed"
        val voted = "Maximiliana Featherstone voted 9 for Maximilian Featherington"
        compose.setContent {
            val screen = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(screen.density, LARGEST_TEXT)) {
                OrreryTheme {
                    Window {
                        // One with an act to bring back as well, and one alone.
                        Column {
                            UndoBar(passed, "Ben ended turn", {}, {}, names = LONG_NAMES)
                            UndoBar(voted, null, {}, {}, names = LONG_NAMES)
                        }
                    }
                }
            }
        }

        fun shown(description: String): String {
            val results = mutableListOf<TextLayoutResult>()
            compose.onNodeWithContentDescription(description, useUnmergedTree = true)
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
            assertFalse(results.single().hasVisualOverflow)
            return results.single().layoutInput.text.text
        }

        val undo = shown("Undo: $passed")
        assertTrue("Bartholomew" in undo && undo.endsWith("passed"), undo)
        val vote = shown("Undo: $voted")
        assertTrue(vote.startsWith("Undo: Maximiliana") && "Maximilian" in vote.substringAfter("Maximiliana"), vote)
        compose.onNodeWithContentDescription("Redo: Ben ended turn").assertExists()
        compose.assertReads("undo-long-names-largest-text")
    }
}
