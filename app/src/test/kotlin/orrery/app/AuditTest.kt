package orrery.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import orrery.app.ui.design.OrreryTheme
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
}
