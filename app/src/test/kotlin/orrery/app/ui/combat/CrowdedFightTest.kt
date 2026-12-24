package orrery.app.ui.combat

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextLayoutResult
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
import orrery.app.PHONE_INSET
import orrery.app.SMALL_PHONE
import orrery.app.StillTheme
import orrery.app.assertInReach
import orrery.app.assertReads
import orrery.catalog.FactionId
import orrery.catalog.UnitType
import orrery.catalog.label
import orrery.combat.FightStep
import orrery.combat.Matchup
import orrery.combat.Party
import orrery.combat.fight
import orrery.testkit.CATALOG

/** The battle and the units of the odds with little room and large text. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CrowdedFightTest {
    @get:Rule
    val compose = createComposeRule()

    private val fleets = Matchup(
        attacker = Party(
            faction = FactionId("l1z1x"),
            counts = mapOf(UnitType.Flagship to 1, UnitType.Dreadnought to 2, UnitType.Fighter to 4),
        ),
        defender = Party(
            faction = FactionId("sol"),
            counts = mapOf(UnitType.Dreadnought to 1, UnitType.Cruiser to 3, UnitType.Fighter to 5),
        ),
    )

    private var course by mutableStateOf(Course(checkNotNull(fleets.fight(CATALOG, seed = 3))))

    private fun battle(name: String) {
        compose.setContent {
            StillTheme { FightScreen(CATALOG, course, { course = it }, seed = { 4 }, onDone = {}, onBack = {}) }
        }
        compose.assertReads(name)
        compose.onNode(hasText("Attacker rolls", substring = true) and hasClickAction()).assertInReach()
        listOf("Retreat", "Play a card").forEach { compose.onNodeWithText(it).assertInReach() }
        val hint = compose.onNodeWithText("Hold the button", substring = true).layout()
        assertTrue(hint.lineCount <= 2, "the hint takes ${hint.lineCount} lines")
    }

    @Test
    @Config(qualifiers = PHONE_INSET, fontScale = LARGEST_TEXT)
    fun dockLargestText() = battle("fight-dock-largest-text")

    @Test
    @Config(qualifiers = SMALL_PHONE, fontScale = 1.3f)
    fun dockSmallPhoneLargeText() = battle("fight-dock-small-large-text")

    @Test
    @Config(qualifiers = SMALL_PHONE, fontScale = LARGEST_TEXT)
    fun dockSmallPhoneLargestText() = battle("fight-dock-small-largest-text")

    /** Above them stand the dice, which must leave them some height. */
    @Test
    @Config(qualifiers = SMALL_PHONE, fontScale = LARGEST_TEXT)
    fun `the ships that take the hits can be reached with the largest text`() {
        while (course.now.step is FightStep.Roll) {
            course =
                course.act(course.now.rolling(course.now.step as FightStep.Roll))
        }
        val side = (course.now.step as FightStep.TakeHits).side
        compose.setContent {
            StillTheme { FightScreen(CATALOG, course, { course = it }, seed = { 4 }, onDone = {}, onBack = {}) }
        }
        compose.assertReads("fight-hits-small-largest-text")
        compose.onAllNodes(hasContentDescription("${side.label} ", substring = true) and hasClickAction()).onFirst()
            .performScrollTo().assertInReach()
    }

    /** With this text the dice scroll with the ships, and "Retreat" leads to its row below them. */
    @Test
    @Config(qualifiers = SMALL_PHONE, fontScale = LARGEST_TEXT)
    fun `dice that are rolled come into sight when the ships were scrolled to`() {
        battle("fight-dock-small-largest-text")
        val lane = compose.onNode(hasContentDescription("Attacker.", substring = true))
        compose.onNodeWithText("Retreat").performClick()
        compose.waitForIdle()
        lane.assertIsNotDisplayed()

        compose.mainClock.autoAdvance = false
        compose.runOnUiThread { course = course.act(course.now.rolling(course.now.step as FightStep.Roll)) }
        // In steps, as the scroll begins on the main thread, which has no turn while the clock goes on.
        repeat(4) {
            compose.mainClock.advanceTimeBy(300)
            compose.waitForIdle()
        }
        lane.assertIsDisplayed()
    }

    /** A lane is one thing to a screen reader, so it has to say by itself whose dice it holds. */
    @Test
    @Config(qualifiers = PHONE_INSET)
    fun `the dice are read out with their side`() {
        battle("fight-dock")
        compose.onNode(hasContentDescription("Attacker. To roll:", substring = true)).assertExists()
    }

    @Test
    @Config(qualifiers = SMALL_PHONE)
    fun unitsSmallPhone() = units("odds-units-small")

    @Test
    @Config(qualifiers = SMALL_PHONE, fontScale = LARGEST_TEXT)
    fun unitsSmallPhoneLargestText() = units("odds-units-small-largest-text")

    /** Every unit's name whole, in words that are not broken. */
    private fun units(name: String) {
        compose.setContent {
            StillTheme {
                Surface { Column(Modifier.verticalScroll(rememberScrollState())) { Fleets(CATALOG, fleets) {} } }
            }
        }
        compose.assertReads(name)
        UNIT_ROWS.takeWhile { it != UnitType.Mech }.forEach {
            val layout = compose.onNodeWithText(it.label).layout()
            assertFalse(layout.hasVisualOverflow, "${it.label} is cut")
            assertEquals(it.label.length, layout.getLineEnd(layout.lineCount - 1), "${it.label} is not all there")
        }
    }

    private fun SemanticsNodeInteraction.layout(): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action!!.invoke(results)
        return results.single()
    }
}
