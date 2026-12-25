package orrery.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import orrery.app.ui.design.IconAction
import orrery.app.ui.design.OrreryIcons
import orrery.app.ui.design.OrreryTheme
import orrery.app.ui.design.PrimaryButton
import orrery.app.ui.design.Section
import orrery.app.ui.design.TextAction
import orrery.app.ui.design.Window

/** The audit of the screens finds what it is there to find. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AuditTest {
    @get:Rule
    val compose = createComposeRule()

    private fun show(content: @Composable () -> Unit) = compose.setContent { OrreryTheme { Window(content) } }

    @Test
    @Config(qualifiers = PHONE)
    fun `a target below 48 dp on a phone`() {
        show { Targets() }
        assertEquals(listOf("target \"small\" is 40 x 48 dp"), compose.onRoot().smallTargets())
    }

    @Test
    @Config(qualifiers = TABLET)
    fun `a target below 64 dp on a tablet`() {
        show { Targets() }
        assertEquals(
            listOf("target \"small\" is 40 x 48 dp", "target \"middling\" is 48 x 48 dp"),
            compose.onRoot().smallTargets(),
        )
    }

    @Composable
    private fun Targets() = Column {
        Text("small", Modifier.size(40.dp, 48.dp).clickable {})
        Text("middling", Modifier.size(48.dp).clickable {})
        Text("large", Modifier.size(64.dp).clickable {})
    }

    @Test
    @Config(qualifiers = PHONE)
    fun `a faint text, also beside a clear one in the same tile, but not one that cannot be used`() {
        show {
            Column(Modifier.clickable {}) {
                Text("clear")
                Text("faint", color = Color.DarkGray)
                Text("off", Modifier.semantics { disabled() }, color = Color.DarkGray)
            }
        }
        assertEquals(listOf("faint"), compose.onRoot().faintTexts().map { it.split('"')[1] })
        assertEquals(emptyList(), compose.onRoot().faintTexts(covered = "faint"))
    }

    @Test
    @Config(qualifiers = PHONE)
    fun `no text that was measured and not shown`() {
        var large by mutableStateOf(true)
        show {
            Layout(
                content = {
                    Text("large", Modifier.size(200.dp), color = Color.DarkGray)
                    Text("small", color = Color.DarkGray)
                },
            ) { texts, constraints ->
                val (first, second) = texts.map { it.measure(constraints.copy(minWidth = 0, minHeight = 0)) }
                val shown = if (large) first else second
                layout(constraints.maxWidth, constraints.maxHeight) { shown.place(0, 0) }
            }
        }
        assertEquals(listOf("large"), compose.onRoot().faintTexts().map { it.split('"')[1] })
        compose.runOnIdle { large = false }
        compose.waitForIdle()
        assertEquals(listOf("small"), compose.onRoot().faintTexts().map { it.split('"')[1] })
    }

    @Test
    @Config(qualifiers = PHONE)
    fun `a text that is faint by day only, also in a picture without the shell`() {
        compose.setContent { StillTheme { Window { Text("white", color = Color.White) } } }
        assertEquals(emptyList(), compose.onRoot().faintTexts())
        compose.runOnIdle { auditDay = true }
        try {
            assertEquals(listOf("white"), compose.onRoot().faintTexts().map { it.split('"')[1] })
        } finally {
            auditDay = false
        }
    }

    @Test
    @Config(qualifiers = PHONE)
    fun `a second brass button in a window, but not one that cannot be used or one in a dialog`() {
        show {
            Column {
                PrimaryButton("first", {})
                PrimaryButton("second", {})
                PrimaryButton("off", {}, enabled = false)
                Dialog(onDismissRequest = {}) { PrimaryButton("asked", {}) }
            }
        }
        val windows = compose.onAllNodes(isRoot())
        val faults = List(windows.fetchSemanticsNodes().size) { windows[it].extraBrass() }.flatten()
        assertEquals(listOf("2 brass buttons: \"first\", \"second\""), faults)
        assertFailsWith<AssertionError> { compose.assertOneBrass() }
    }

    @Test
    @Config(qualifiers = PHONE)
    fun `something to tap outside every group`() {
        show {
            Column {
                Section(null) { Text("inside", Modifier.clickable {}) }
                Text("loose", Modifier.clickable {})
            }
        }
        assertEquals(listOf("\"loose\" stands in no group"), compose.onRoot().ungrouped())
        assertFailsWith<AssertionError> { compose.assertGrouped() }
    }

    @Test
    @Config(qualifiers = PHONE)
    fun `an icon that says nothing, and a way back that is written`() {
        show {
            Column {
                IconAction(OrreryIcons.Back, "Back", {})
                IconAction(OrreryIcons.Undo, "Undo", {})
                TextAction("Back", {})
                TextAction("Undo", {}, icon = OrreryIcons.Undo)
            }
        }
        val faults = listOf("\"Undo\" is an icon without a label", "\"Back\" is written on a button")
        assertEquals(faults, compose.onRoot().unlabelledIcons())
        assertFailsWith<AssertionError> { compose.assertIconsLabelled() }
    }

    @Test
    @Config(qualifiers = PHONE)
    fun `brass that scrolls with the screen, and brass where nothing is to be done, but not in a dialog`() {
        var scrolls by mutableStateOf(true)
        show {
            if (scrolls) {
                Column(Modifier.verticalScroll(rememberScrollState())) { PrimaryButton("moves", {}) }
            } else {
                Dialog(onDismissRequest = {}) {
                    Column(Modifier.verticalScroll(rememberScrollState())) { PrimaryButton("asked", {}) }
                }
            }
        }
        assertFailsWith<AssertionError> { compose.assertBrassStandsStill() }
        assertFailsWith<AssertionError> { compose.assertNoBrass() }
        scrolls = false
        compose.assertBrassStandsStill()
        compose.assertNoBrass()
    }
}
