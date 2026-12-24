package orrery.app.ui.galaxy

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import orrery.app.Device
import orrery.app.PHONE
import orrery.app.Shell
import orrery.app.TABLET
import orrery.app.ui.design.OrreryTheme
import orrery.testkit.CATALOG

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class GalaxyScreenTest {
    /** A hex that is not marked says nothing of it: "not selected" on every one would be noise. */
    private val unmarked = SemanticsMatcher.keyNotDefined(SemanticsProperties.Selected)

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val app = Device().start()

    @Test
    fun `a pasted map string draws with Mecatol Rex in the centre`() {
        compose.setContent { Shell(app) }
        compose.openGalaxy(MAP_STRING)
        compose.onNodeWithContentDescription("Centre: tile 18, Mecatol Rex").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `a tile the catalog does not know is named, not fatal`() {
        compose.setContent { Shell(app) }
        compose.openGalaxy("18,999")
        compose.onNodeWithText("Unknown tiles: 999").assertIsDisplayed()
        compose.onNodeWithContentDescription("tile 999, not in the catalog", substring = true).assertExists()
    }

    @Test
    fun `the pull list counts the tiles of each box and can be put away`() {
        compose.setContent { Shell(app) }
        compose.openGalaxy("18,101,46,0,999")
        compose.onNodeWithText("Pull list").performScrollTo().performClick()

        compose.onNodeWithText("Tiles to take out: 3").assertExists()
        compose.onNodeWithText("Base game (2)").assertExists()
        compose.onNodeWithText("18, 46").assertExists()
        compose.onNodeWithText("Thunder's Edge (1)").assertExists()
        compose.onNodeWithText("Not in the catalog (1)").assertExists()
        compose.onNodeWithText("Prophecy of Kings", substring = true).assertDoesNotExist()

        compose.onNodeWithText("Hide pull list").performScrollTo().performClick()
        compose.onNodeWithText("Tiles to take out: 3").assertDoesNotExist()
    }

    @Test
    fun `a hex says its back, its anomaly and its wormhole`() {
        compose.setContent { Shell(app) }
        compose.openGalaxy("18,39,42")

        hex("tile 39").assert(hasContentDescription("Red back, alpha wormhole", substring = true))
        hex("tile 42").assert(hasContentDescription("Red back, Nebula", substring = true))
    }

    @Test
    fun `tapping a hex shows its system and marks it, and Close hides it`() {
        compose.setContent { Shell(app) }
        compose.openGalaxy("18,92")
        hex("tile 92").assertHasClickAction().assert(unmarked).performClick()

        hex("tile 92").assertIsSelected().assertIsDisplayed()
        compose.onNodeWithText("Tile 92").assertIsDisplayed()
        compose.onNodeWithText("Green back · Thunder's Edge").assertExists()
        compose.onNodeWithText("Anomalies: Nebula").assertExists()
        compose.onNodeWithText("Planets").assertExists()
        compose.onNodeWithText("Ordinian").assertExists()
        compose.onNodeWithText("Legendary: ", substring = true).assertExists()
        compose.onNodeWithText("Space stations").assertExists()
        compose.onNodeWithText("Revelation").assertExists()

        compose.onNodeWithContentDescription("Close").performClick()
        compose.onNodeWithText("Tile 92").assertDoesNotExist()
        hex("tile 92").assert(unmarked)
    }

    @Test
    fun `details give values, traits, tech specialties, wormholes and whose home it is`() {
        compose.setContent { Shell(app) }
        compose.openGalaxy("18,101,79,05")

        hex("tile 101").performClick()
        compose.onNodeWithText("Resources 2 · Influence 1").assertExists()
        compose.onNodeWithText("Traits: Hazardous, Cultural").assertExists()
        compose.onNodeWithText("Tech specialty: Red, Yellow").assertExists()

        hex("tile 79").performScrollTo().performClick()
        compose.onNodeWithText("Wormholes: Alpha").assertExists()
        compose.onNodeWithText("Anomalies: Asteroid field").assertExists()
        compose.onNodeWithText("No planets").assertExists()

        hex("tile 05").performScrollTo().performClick()
        compose.onNodeWithText("Home system of The Arborec").assertExists()
    }

    @Test
    fun `only a known tile can be tapped`() {
        compose.setContent { Shell(app) }
        compose.openGalaxy("18,0,999")
        compose.onAllNodesWithContentDescription("empty or home place", substring = true)
            .onFirst()
            .assertHasNoClickAction()
        hex("tile 999").assertHasNoClickAction()
    }

    @Test
    fun `a preset shows all six home places`() {
        compose.setContent { Shell(app) }
        compose.openGalaxy(MAP_STRING)
        listOf(19, 22, 25, 28, 31, 34).forEachIndexed { seat, index ->
            compose.onNodeWithContentDescription("Ring 3, space $index: Home ${seat + 1}").assertHasNoClickAction()
        }
    }

    @Test
    fun `a home system placed on a home place keeps its tile and shows the seat`() {
        compose.setContent { Shell(app) }
        compose.openGalaxy("18,${"0,".repeat(18)}05")
        compose.onNodeWithContentDescription("Ring 3, space 19: Home 1, tile 05", substring = true)
            .assertHasClickAction()
    }

    @Test
    fun `the back gesture closes the details before it leaves the map`() {
        compose.setContent { Shell(app) }
        compose.openGalaxy("18")
        hex("tile 18").performClick()
        compose.onNodeWithText("Tile 18").assertIsDisplayed()

        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }

        compose.onNodeWithText("Tile 18").assertDoesNotExist()
        hex("tile 18").assertExists()
    }

    @Test
    @Config(qualifiers = TABLET)
    fun `a wide screen shows the details beside the map`() {
        compose.setContent { Shell(app) }
        compose.openGalaxy("18")
        hex("tile 18").performClick()

        val details = compose.onNodeWithText("Tile 18").assertIsDisplayed().getBoundsInRoot()
        assertTrue(details.right < hex("tile 18").getBoundsInRoot().left)
    }

    @Test
    fun `the selection survives being restored`() {
        val restoration = StateRestorationTester(compose)
        restoration.setContent { OrreryTheme { GalaxyScreen(CATALOG, onBack = {}) } }
        compose.onNode(hasSetTextAction()).performTextInput("18")
        hex("tile 18").performClick()

        restoration.emulateSavedInstanceStateRestore()

        compose.onNodeWithText("Tile 18").assertExists()
        hex("tile 18").assertIsSelected()
    }

    @Test
    fun `the segments go to the draft and back, keeping the map and its selection`() {
        compose.setContent { Shell(app) }
        compose.openGalaxy("18,92")
        hex("tile 92").performClick()
        compose.onNodeWithText("Map").assertIsSelected()

        openDraftSegment()
        compose.onNodeWithText("Draft").assertIsSelected()
        compose.onNodeWithText("Map").performClick()

        compose.onNode(hasSetTextAction()).assert(hasText("18,92"))
        hex("tile 92").assertIsSelected()
    }

    @Test
    fun `the arrow and the back gesture go from the draft to the map`() {
        compose.setContent { Shell(app) }
        compose.openGalaxy("18")

        openDraftSegment()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("Map").assertIsSelected()

        openDraftSegment()
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithText("Map").assertIsSelected()
        compose.onNode(hasSetTextAction()).assert(hasText("18"))
    }

    @Test
    fun `a tile of the full map opens its details beside the pull list`() = openTileAndPullList()

    @Test
    @Config(qualifiers = TABLET)
    fun `a tile of the wide full map opens its details beside the pull list`() = openTileAndPullList()

    private fun openTileAndPullList() {
        compose.setContent { Shell(app) }
        compose.openGalaxy(MAP_STRING)
        compose.onNodeWithText("Pull list").performScrollTo().performClick()
        hex("tile 18").performScrollTo().performClick()
        compose.onNodeWithText("Tile 18").assertExists()
    }

    private fun openDraftSegment() {
        compose.onNodeWithText("Draft").performClick()
        compose.waitUntil(timeoutMillis = 10_000) { compose.hasNode("Start draft") }
    }

    @Test
    fun `text far longer than a map string is cut off`() {
        compose.setContent { Shell(app) }
        compose.openGalaxy("18,".repeat(2000))
        val field = compose.onNode(hasSetTextAction()).fetchSemanticsNode()
        assertEquals(2000, field.config[SemanticsProperties.EditableText].length)
    }

    private fun hex(content: String) = compose.onNodeWithContentDescription(content, substring = true)

    @Test
    fun `back returns home`() {
        compose.setContent { Shell(app) }
        compose.onNodeWithText("Galaxy and draft").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("New game").assertIsDisplayed()
    }
}
