package orrery.app

import android.view.View
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** As high as a phone's keyboard is on its side. */
private val KEYBOARD = 190.dp
private val SMALL_KEYBOARD = 160.dp

/** A sheet with a field, on a phone on its side with the keyboard up: what is typed and what it finds are both there. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CrowdedSheetTest {
    @get:Rule
    val compose = createComposeRule()

    private fun sheet() = (compose.onNode(isDialog()).fetchSemanticsNode().root as ViewRootForTest).view

    private fun findsWith(screen: Screen.InGame, open: () -> Unit, field: String, typed: String, match: String) {
        val app = Device().start(longNamed { pick(1, 2, 3) }, screen)
        compose.setContent { Shell(app) }
        open()
        val box = compose.onNode(hasText(field) and hasSetTextAction())
        box.performScrollTo().performClick()
        lateinit var view: View
        var keyboard = 0
        compose.runOnIdle {
            view = sheet()
            val height = if (view.resources.configuration.screenHeightDp < 340) SMALL_KEYBOARD else KEYBOARD
            keyboard = (height.value * view.resources.displayMetrics.density).toInt()
            view.cover(keyboard = keyboard)
        }
        box.performTextInput(typed)
        compose.waitForIdle()
        val left = view.height - keyboard
        box.assertAbove(left, "the field")
        compose.onAllNodes(hasText(match, substring = true) or hasContentDescription(match, substring = true))
            .onFirst().assertAbove(left, match)
        compose.assertReads(
            "typing-${typed.lowercase()}-${screen::class.simpleName}-${typed.lowercase()}-${view.height}",
        )
    }

    private fun SemanticsNodeInteraction.assertAbove(keyboard: Int, what: String) {
        assertWhole()
        val bottom = fetchSemanticsNode().boundsInRoot.bottom
        assertTrue(bottom <= keyboard, "$what ends at $bottom, the keyboard begins at $keyboard")
    }

    private fun player(add: String, field: String, typed: String, match: String) = findsWith(
        Screen.Players,
        {
            compose.tap(LONG_NAMES[4])
            compose.onNodeWithContentDescription("Add $add to ${LONG_NAMES[4]}").performScrollTo().performClick()
        },
        field,
        typed,
        match,
    )

    private fun planet() = player("planet", "Planet name", "Mecatol", "Add Mecatol Rex")

    private fun technology() = player("technology", "Technology name", "Sarween", "Sarween Tools")

    private fun objective() = findsWith(
        Screen.Score,
        { compose.tap("Reveal an objective") },
        "Search objectives",
        "Corn",
        "Corner the Market",
    )

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS_INSET)
    fun planetSideways() = planet()

    @Test
    @Config(qualifiers = SMALL_PHONE_SIDEWAYS)
    fun planetSidewaysSmall() = planet()

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS_INSET)
    fun technologySideways() = technology()

    @Test
    @Config(qualifiers = SMALL_PHONE_SIDEWAYS)
    fun technologySidewaysSmall() = technology()

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS_INSET)
    fun objectiveSideways() = objective()

    @Test
    @Config(qualifiers = SMALL_PHONE_SIDEWAYS)
    fun objectiveSidewaysSmall() = objective()
}
