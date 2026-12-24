package orrery.app.ui.galaxy

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasImeAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.text.input.ImeAction
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import okio.Path.Companion.toPath
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import orrery.app.Device
import orrery.app.PHONE
import orrery.app.Screen
import orrery.app.Shell
import orrery.app.TABLET
import orrery.app.assertInReach
import orrery.app.assertScreenRules
import orrery.app.assertWhole
import orrery.app.back
import orrery.app.ui.design.Brass
import orrery.app.ui.design.OrreryTheme
import orrery.game.SeatId
import orrery.testkit.CATALOG

private const val START_GAME = "Start a game with this draft"
private const val XXCHA_KELERES = "The Council Keleres, home of The Xxcha Kingdom"

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class DraftScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val app = Device().start()

    private fun tap(text: String) = compose.onNodeWithText(text).tapped()

    private fun shows(text: String) = compose.onNodeWithText(text).assertExists()

    private fun gone(text: String) = compose.onNodeWithText(text).assertDoesNotExist()

    /** The draft's Undo, which names the pick it takes back. */
    private fun undoPick() = compose.onNode(hasText("Undo: ", substring = true)).tapped()

    private fun pickNumber(number: Int) = shows("Pick $number of 18 · round ${(number - 1) / 6 + 1} of 3")

    private fun systemBack() {
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }

    private fun typeSeed(seed: String) =
        compose.onNode(hasSetTextAction() and hasText("Seed")).performScrollTo().performTextReplacement(seed)

    private fun open() {
        compose.setContent { Shell(app) }
        compose.openDraft()
    }

    private fun startWithPicks(count: Int = 5) {
        tap("Start draft")
        compose.pickFirst(count)
        pickNumber(count + 1)
    }

    private fun typeNames() = repeat(6) { player ->
        compose.onNode(hasSetTextAction() and hasText("Player ${player + 1}"))
            .performScrollTo()
            .performTextInput("Name$player")
    }

    /** How many of the typed names head the screen as the picker. */
    private fun pickers(): Int = (0 until 6).sumOf {
        compose.onAllNodes(hasText("Name$it picks")).fetchSemanticsNodes().size
    }

    @Test
    fun `whose turn it is and which pick stay on top, however far the page is scrolled`() {
        open()
        typeNames()
        tap("Start draft")
        assertEquals(1, pickers())
        val name = compose.onNode(
            SemanticsMatcher("is the picker") { node ->
                (0 until 6).any { hasText("Name$it picks").matches(node) }
            },
        )
        val number = compose.onNodeWithText("Pick 1 of 18 · round 1 of 3")
        val firstRow = compose.onAllNodes(hasTestTag("pick"))[0].fetchSemanticsNode().positionInRoot.y
        listOf(name, number).forEach {
            it.assertWhole()
            assertTrue(it.fetchSemanticsNode().boundsInRoot.bottom <= firstRow)
        }

        compose.onNodeWithText("Change setup").performScrollTo()

        name.assertWhole()
        number.assertWhole()
    }

    @Test
    fun `the draft is there after leaving the screen and after a restart`() {
        val device = Device()
        var app by mutableStateOf(device.start())
        compose.setContent { key(app) { Shell(app) } }
        compose.openDraft()
        startWithPicks(1)

        fun resume() {
            compose.waitUntil(timeoutMillis = 10_000) { compose.hasNode("Draft") }
            compose.onNodeWithText("Draft").performClick()
            compose.waitUntil(timeoutMillis = 10_000) { compose.hasNode("Pick 2 of 18 · round 1 of 3") }
        }
        // Back to the map, then home.
        compose.back()
        compose.back()
        tap("Galaxy and draft")
        resume()

        compose.waitForIdle()
        app = device.start()
        compose.waitForIdle()
        resume()
    }

    @Test
    fun `a draft that cannot be read gives a new one`() {
        compose.setContent { Shell(saved("{nonsense").start()) }
        compose.openDraft()
        shows("Start draft")
    }

    @Test
    fun `a draft saved before there were setups over it still reads`() {
        val old = """{"settings":{"seed":7},""" +
            """"picks":[{"type":"orrery.galaxy.PositionPick","position":1}],"started":true}"""
        compose.setContent { Shell(saved(old).start()) }
        compose.onNodeWithText("Galaxy and draft").tapped()
        compose.waitUntil(timeoutMillis = 10_000) { compose.hasNode("Draft") }
        compose.onNodeWithText("Draft").performClick()
        compose.waitUntil(timeoutMillis = 10_000) { compose.hasNode("Pick 2 of 18 · round 1 of 3") }
        gone("Undo new draft")
    }

    private fun saved(draft: String) = Device().also {
        val escaped = draft.replace("\"", "\\\"")
        it.fileSystem.createDirectories("/files".toPath())
        it.fileSystem.write("/files/settings.json".toPath()) { writeUtf8("{\"galaxyDraft\":\"$escaped\"}") }
    }

    @Test
    fun `a pick is taken, passes the turn on and can be undone`() {
        open()
        tap("Start draft")
        compose.onNodeWithText("Undo").assertIsNotEnabled()

        compose.choose("Slice", "Slice 1")

        pickNumber(2)
        val row = compose.onNode(hasTestTag("pick") and hasText("Slice 1"))
        row.assertHasNoClickAction()
        compose.onNode(hasTestTag("pick") and hasText("Taken by", substring = true)).assertExists()
        undoPick()
        pickNumber(1)
        row.assertIsEnabled()
    }

    @Test
    fun `the keyboard's Next walks the draft's names`() {
        open()
        compose.onNode(hasSetTextAction() and hasText("Player 1")).assert(hasImeAction(ImeAction.Next))
        compose.onNode(hasSetTextAction() and hasText("Player 6")).assert(hasImeAction(ImeAction.Done))
    }

    @Test
    fun `each pick starts at the top of its list`() {
        open()
        tap("Start draft")
        compose.onNodeWithText("Faction").performClick()
        compose.onAllNodes(openPick).onLast().tapped()

        val scrolled = compose.onNode(hasScrollAction()).fetchSemanticsNode()
            .config[SemanticsProperties.VerticalScrollAxisRange]
        compose.runOnIdle { assertEquals(0f, scrolled.value()) }
    }

    @Test
    fun `factions are rows, one under the other`() {
        open()
        tap("Start draft")
        compose.onNodeWithText("Faction").performClick()

        val rows = compose.onAllNodes(hasTestTag("pick")).fetchSemanticsNodes()

        assertTrue(rows.size >= 9, "${rows.size} rows")
        assertEquals(1, rows.map { it.positionInRoot.x }.distinct().size)
        assertEquals(1, rows.map { it.size.width }.distinct().size)
        assertEquals(rows.size, rows.map { it.positionInRoot.y }.distinct().size)
    }

    @Test
    fun `Keleres is picked with one of the free homes, which undo gives back`() {
        open()
        repeat(21) { compose.onNodeWithContentDescription("plus 1", substring = true).tapped() }
        tap("Start draft")
        val xxchaRow = hasTestTag("pick") and hasText("The Xxcha Kingdom")

        compose.choose("Faction", XXCHA_KELERES)

        compose.onNodeWithText("Faction").performClick()
        compose.onNode(xxchaRow).assertIsNotEnabled()
        compose.onAllNodes(hasTestTag("pick") and hasText("The Council Keleres", substring = true) and hasClickAction())
            .assertCountEquals(0)
        undoPick()
        compose.onNodeWithText("Faction").performClick()
        compose.onNode(hasTestTag("pick") and hasText(XXCHA_KELERES)).assertIsEnabled()
        compose.onNode(xxchaRow).assertIsEnabled()
    }

    @Test
    fun `the pool cannot go below six, bans are counted and back closes them`() {
        open()
        repeat(3) { compose.onNodeWithContentDescription("minus 1", substring = true).tapped() }
        shows("Offered of 30")
        shows("6")
        compose.onNodeWithContentDescription("minus 1", substring = true).assertIsNotEnabled()
        shows("None")

        tap("Banned factions")
        tap("The Winnu")
        shows("Offered of 29")
        shows("1 banned")
        compose.onNodeWithText("The Winnu").assertIsSelected()

        systemBack()
        gone("The Winnu")
        shows("Start draft")
    }

    @Test
    fun `change setup keeps the picks, also when the screen is made again`() {
        var saved = ""
        val restoration = StateRestorationTester(compose)
        restoration.setContent { OrreryTheme { GalaxyScreen(CATALOG, onBack = {}, onDraft = { saved = it }) } }
        tap("Draft")
        compose.waitUntil(timeoutMillis = 10_000) { compose.hasNode("Seed") }
        startWithPicks()
        val picks = checkNotNull(DraftState.read(saved)).picks

        tap("Change setup")
        gone("Start draft")
        restoration.emulateSavedInstanceStateRestore()
        compose.waitUntil(timeoutMillis = 10_000) { compose.hasNode("Back to the draft") }
        gone("Start draft")
        tap("Back to the draft")

        pickNumber(6)
        assertEquals(picks, checkNotNull(DraftState.read(saved)).picks)
    }

    @Test
    fun `system back from the setup returns to the draft`() {
        open()
        startWithPicks()
        tap("Change setup")

        systemBack()

        pickNumber(6)
    }

    @Test
    fun `changed names alone keep the picks`() {
        open()
        startWithPicks()
        tap("Change setup")

        typeNames()
        gone("Start draft")
        tap("Back to the draft")

        pickNumber(6)
        assertEquals(1, pickers())
    }

    @Test
    fun `a changed setting and start draft drops the picks, which undo brings back`() {
        open()
        startWithPicks()
        tap("Change setup")
        typeSeed("8")
        shows("Back to the draft")

        tap("Start draft")
        pickNumber(1)
        tap("Undo new draft")

        pickNumber(6)
        gone("Undo new draft")
        // The old deal is back with its picks.
        tap("Change setup")
        compose.onNode(hasSetTextAction() and hasText("7")).assertExists()
        gone("Start draft")
    }

    @Test
    fun `the replaced draft is offered only until the first pick`() {
        open()
        startWithPicks()
        tap("Change setup")
        typeSeed("8")
        tap("Start draft")
        shows("Undo new draft")

        compose.pickFirst(1)

        gone("Undo new draft")
        undoPick()
        pickNumber(1)
        gone("Undo new draft")
        compose.onNodeWithText("Undo").assertIsNotEnabled()
    }

    @Test
    fun `back to the draft after a changed setting keeps the old deal`() {
        open()
        startWithPicks()
        tap("Change setup")
        typeSeed("8")

        tap("Back to the draft")

        pickNumber(6)
        tap("Change setup")
        compose.onNode(hasSetTextAction() and hasText("7")).assertExists()
    }

    @Test
    fun `after the last pick the board and its map string are shown, and undo reopens the draft`() {
        open()
        compose.finishDraft()

        shows("Draft complete")
        shows("Copy map string")
        compose.onAllNodesWithContentDescription("Home 1, Player", substring = true).assertCountEquals(1)
        compose.onNodeWithContentDescription("Centre: tile 112", substring = true).assertExists()
        compose.onNodeWithText("Also put beside the map: tile 82a", substring = true).assertExists()
        compose.onNodeWithText("Tiles to take out:", substring = true).assertExists()

        tap("Undo")
        pickNumber(18)
    }

    @Test
    fun `back closes an open tile on the finished draft and stays on it`() {
        open()
        compose.finishDraft()
        compose.onNodeWithContentDescription("Centre: tile 112", substring = true).tapped()
        compose.onNodeWithContentDescription("Close").assertExists()

        systemBack()

        compose.onAllNodesWithContentDescription("Close").assertCountEquals(0)
        shows("Draft complete")
    }

    @Test
    fun `only a finished draft starts a game, and back from setup returns to it`() {
        open()
        gone(START_GAME)
        compose.finishDraft()

        tap(START_GAME)
        shows("New game")
        assertNull(app.session.state.value)
        systemBack()
        shows("Draft complete")

        tap(START_GAME)
        compose.onNodeWithText("Start").performClick()
        compose.waitForIdle()
        val setup = checkNotNull(app.session.state.value).game.setup
        assertEquals(6, setup.seats.mapNotNull { it.faction }.toSet().size)
        assertEquals(SeatId(0), setup.firstSpeaker)
    }

    @Test
    fun `on a phone the acts are in reach, and every screen holds together`() = reachAndAudit()

    @Test
    @Config(qualifiers = TABLET)
    fun `on a tablet the acts are in reach, and every screen holds together`() = reachAndAudit()

    /** Nothing is scrolled before an act is looked for. */
    private fun reachAndAudit() {
        open()
        compose.onNodeWithText("Start draft").assertInReach()
        compose.assertScreenRules()

        compose.onNodeWithText("Start draft").performClick()
        compose.assertScreenRules()
        compose.onAllNodes(SemanticsMatcher.keyIsDefined(Brass)).assertCountEquals(0)

        compose.pickFirst(18)
        compose.onNodeWithText(START_GAME).assertInReach()
        compose.assertScreenRules()
    }

    @Test
    fun `the galaxy opens on a draft that is running, and back leaves it for home`() {
        open()
        startWithPicks(1)
        systemBack()
        systemBack()
        tap("Galaxy and draft")
        compose.waitUntil(timeoutMillis = 10_000) { compose.hasNode("Pick 2 of 18 · round 1 of 3") }
        systemBack()
        shows("Galaxy and draft")
        compose.onNodeWithText("Pick 2 of 18 · round 1 of 3").assertDoesNotExist()
        compose.runOnIdle { assertEquals(Screen.Home, app.navigator.current) }
    }

    @Test
    fun `the draft's Undo says what it takes back`() {
        open()
        tap("Start draft")
        compose.onNodeWithText("Undo").assertIsNotEnabled()
        compose.choose("Position", "Position 3")
        compose.onNode(hasText("Undo: ", substring = true))
            .assert(hasText("took position 3", substring = true))
            .performClick()
        pickNumber(1)
    }
}
