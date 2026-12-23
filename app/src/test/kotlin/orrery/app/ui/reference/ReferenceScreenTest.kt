package orrery.app.ui.reference

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import orrery.app.AppState
import orrery.app.Device
import orrery.app.PHONE
import orrery.app.Screen
import orrery.app.Shell
import orrery.app.TABLET
import orrery.app.assertGrouped
import orrery.app.assertOneBrass
import orrery.app.ui.design.OrreryTheme
import orrery.catalog.Catalog
import orrery.catalog.Ruleset
import orrery.catalog.RulesetConfig
import orrery.testkit.game

private val facts = Catalog.load()

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class ReferenceScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun search(text: String) = compose.onNode(hasSetTextAction()).performTextInput(text)

    private fun back() = compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }

    @Test
    fun `home leads to the search, a result to its page, and back again`() {
        compose.setContent { Shell(Device().start()) }

        compose.onNodeWithText("Reference").performClick()
        search("leadership")
        compose.onNodeWithText("Leadership").performClick()
        compose.onNodeWithText("Primary").assertIsDisplayed()

        back()
        compose.onNodeWithText("Leadership").assertIsDisplayed()
        back()
        compose.onNodeWithText("Version 0.56").assertIsDisplayed()
    }

    @Test
    fun `the top bar's arrow closes an entry and then leaves`() {
        compose.setContent { Shell(Device().start()) }
        compose.onNodeWithText("Reference").performClick()
        search("leadership")
        compose.onNodeWithText("Leadership").performClick()

        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNode(hasSetTextAction()).assertIsDisplayed()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("Version 0.56").assertIsDisplayed()
    }

    @Test
    fun `in a game a cross closes an entry`() {
        val app = Device().start(game(seats = 3) {}, Screen.Reference)
        compose.setContent { Shell(app) }
        search("leadership")
        compose.onNodeWithText("Leadership").performClick()

        compose.onNodeWithContentDescription("Close").performClick()
        compose.onNode(hasSetTextAction()).assertIsDisplayed()
        compose.onNodeWithContentDescription("Close").assertDoesNotExist()
    }

    @Test
    fun `outside a game nothing is brass or loose on a phone`() = audit { Device().start() to true }

    @Test
    fun `in a game nothing is brass or loose on a phone`() = audit { inGame() to false }

    @Test
    @Config(qualifiers = TABLET)
    fun `outside a game nothing is brass or loose on a tablet`() = audit { Device().start() to true }

    @Test
    @Config(qualifiers = TABLET)
    fun `in a game nothing is brass or loose on a tablet`() = audit { inGame() to false }

    private fun inGame() = Device().start(game(seats = 3) {}, Screen.Reference)

    /** The list and then an entry; [start] also says whether the way there leads through Home. */
    private fun audit(start: () -> Pair<AppState, Boolean>) {
        val (app, fromHome) = start()
        compose.setContent { Shell(app) }
        if (fromHome) compose.onNodeWithText("Reference").performClick()
        compose.assertOneBrass()
        compose.assertGrouped()

        search("leadership")
        compose.onNodeWithText("Leadership").performClick()
        compose.assertOneBrass()
        compose.assertGrouped()
    }

    @Test
    fun `the tools of a game lead to it, with that game's rules`() {
        val app = Device().start(game(seats = 3) {}, Screen.Tools)
        compose.setContent { Shell(app) }
        compose.onNodeWithText("Reference").performClick()
        compose.onNodeWithText("Leadership").assertIsDisplayed()
        // A base game plays the earlier printing, so the newer one is marked.
        search("warfare")
        compose.onNodeWithText("Strategy card 6, earlier printing").assertIsDisplayed()
        compose.onAllNodesWithText("Not in this game").onFirst().assertIsDisplayed()
    }

    @Test
    fun `an entry outside the game is marked, not removed`() {
        val base = Ruleset(RulesetConfig(pok = false, thundersEdge = false, 10, emptySet()), facts)
        compose.setContent { OrreryTheme { ReferenceScreen(facts, ruleset = base) } }

        search("warfare")
        compose.onNodeWithText("Strategy card 6, earlier printing").assertIsDisplayed()
        compose.onAllNodesWithText("Not in this game").onFirst().assertIsDisplayed()
    }

    @Test
    fun `the facts of every kind are searched from one box`() {
        compose.setContent { Shell(Device().start()) }
        compose.onNodeWithText("Reference").performClick()

        search("sard")
        compose.onNodeWithText("Sardakk Norr").assertIsDisplayed()
        compose.onNode(hasSetTextAction()).performTextReplacement("x-89")
        compose.onAllNodesWithText("X-89 Bacterial Weapon", substring = true).onFirst().assertIsDisplayed()
        compose.onNode(hasSetTextAction()).performTextReplacement("mecatol")
        compose.onAllNodesWithText("Mecatol Rex").onFirst().assertIsDisplayed()
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE) // Measures the text for real.
    fun `on a phone the filters beyond the edge are shown to be there, and reached`() = pageThroughFilters()

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = PHONE, fontScale = 1.3f)
    fun `so they are with large text`() = pageThroughFilters()

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = TABLET)
    fun `so they are beside the page on a tablet`() = pageThroughFilters()

    private fun pageThroughFilters() {
        compose.setContent { OrreryTheme { ReferenceScreen(facts) } }
        val last = compose.onNodeWithText("Galactic events")
        last.assertIsNotDisplayed()

        var pages = 0
        while (compose.onAllNodesWithContentDescription("More filters").fetchSemanticsNodes().isNotEmpty()) {
            check(++pages <= 10) { "the row never ends" }
            compose.onAllNodesWithContentDescription("More filters").onFirst().performClick()
        }
        last.assertIsDisplayed()
        // The kinds stand above the boxes, whose row may go on as well.
        compose.onAllNodesWithContentDescription("First filters").onFirst().performClick()
        compose.onNodeWithText("Strategy cards").assertIsDisplayed()
    }

    @Test
    fun `a search without a match says so`() {
        compose.setContent { Shell(Device().start()) }
        compose.onNodeWithText("Reference").performClick()
        search("zzzz")
        compose.onNodeWithText("Nothing found.").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = TABLET)
    fun `on a wide screen the list stays beside the page`() {
        compose.setContent { Shell(Device().start()) }
        compose.onNodeWithText("Reference").performClick()
        search("leadership")
        compose.onNodeWithText("Leadership").performClick()

        compose.onNodeWithText("Primary").assertIsDisplayed()
        compose.onNode(hasSetTextAction()).assertIsDisplayed()
    }
}
