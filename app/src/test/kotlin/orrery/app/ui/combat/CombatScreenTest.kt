package orrery.app.ui.combat

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import kotlin.math.roundToInt
import kotlin.test.assertEquals
import kotlin.test.assertTrue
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
import orrery.app.assertScreenRules
import orrery.app.assertWhole
import orrery.app.fromMore
import orrery.app.tapDescribed
import orrery.app.tapDescribedAsShown
import orrery.catalog.Catalog
import orrery.catalog.UnitType
import orrery.combat.Battlefield
import orrery.combat.Matchup
import orrery.combat.Party
import orrery.combat.Side
import orrery.testkit.game

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class CombatScreenTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `from home, one fighter against one`() {
        compose.setContent { Shell(Device().start()) }
        compose.onNodeWithText("Combat odds").performClick()
        compose.onNodeWithText("Add units to both sides").assertIsDisplayed()

        compose.tapDescribed("More: Attacker Fighter")
        compose.tapDescribed("More: Defender Fighter")
        expect("Attacker wins 44 %", "Defender wins 44 %", "Both gone 11 %")
    }

    @Test
    fun `from the tools of a game, and the fleets are still there afterwards`() {
        val app = Device().start(game(seats = 3) {}, Screen.Tools)
        compose.setContent { Shell(app) }
        compose.onNodeWithText("Combat odds").performClick()
        compose.tapDescribed("More: Attacker Fighter")
        compose.tapDescribed("More: Defender Fighter")
        expect("Attacker wins 44 %")

        compose.onNodeWithText("Tools").performClick()
        compose.onNodeWithText("Combat odds").performClick()
        expect("Attacker wins 44 %")
    }

    @Test
    fun `the screen shows the engine's numbers`() {
        val catalog = Catalog.load()
        val fleets = Matchup(
            attacker = Party(counts = mapOf(UnitType.Dreadnought to 2, UnitType.Fighter to 3)),
            defender = Party(counts = mapOf(UnitType.Cruiser to 3, UnitType.Destroyer to 1)),
        )
        var matchup by mutableStateOf(fleets)
        compose.setContent { CombatScreen(catalog, matchup, onChange = { matchup = it }, onBack = {}) }

        listOf(fleets, fleets.swapped(), fleets.copy(rounds = 1)).forEach { case ->
            compose.runOnUiThread { matchup = case }
            val odds = checkNotNull(case.odds(catalog))
            expect("Attacker wins ${percent(odds.win)}", "Defender wins ${percent(odds.lose)}")
        }
    }

    @Test
    fun `sides swap, and the field, faction, upgrades and rounds are chosen`() {
        var matchup by mutableStateOf(Matchup())
        val catalog = Catalog.load()
        compose.setContent { CombatScreen(catalog, matchup, onChange = { matchup = it }, onBack = {}) }

        compose.tapDescribed("More: Attacker Cruiser")
        compose.fromMore("Swap sides")
        assertEquals(1, matchup.defender.count(UnitType.Cruiser))

        compose.tapDescribed("Attacker faction")
        compose.onNodeWithText("Yin", substring = true).performScrollTo().performClick()
        assertEquals("yin", matchup.attacker.faction?.value)
        compose.onNode(hasText("Cruiser II") and hasAnyAncestor(hasTestTag("Attacker modifiers")))
            .performScrollTo()
            .performClick()
        assertEquals(setOf(UnitType.Cruiser), matchup.attacker.upgraded)
        compose.tapDescribed("More: Rounds")
        assertEquals(1, matchup.rounds)
        compose.tapDescribed("Fewer: Rounds")
        assertEquals(null, matchup.rounds)

        compose.onNodeWithContentDescription("Ground").performClick()
        compose.tapDescribed("More: Attacker Infantry")
        assertEquals(Battlefield.Ground, matchup.field)
        assertEquals(1, matchup.attacker.count(UnitType.Infantry))
    }

    @Test
    fun `clear empties both fleets, keeps the battlefield, and can be undone until the next change`() {
        val fleets = Matchup(
            field = Battlefield.Ground,
            attacker = Party(counts = mapOf(UnitType.Infantry to 2)),
            defender = Party(counts = mapOf(UnitType.Infantry to 3), bonus = 1),
        )
        var matchup by mutableStateOf(fleets)
        compose.setContent { CombatScreen(Catalog.load(), matchup, onChange = { matchup = it }, onBack = {}) }

        compose.fromMore("Clear")
        assertEquals(Matchup(field = Battlefield.Ground), matchup)
        compose.fromMore("Undo clear")
        assertEquals(fleets, matchup)

        compose.fromMore("Clear")
        compose.tapDescribed("More: Attacker Infantry")
        compose.tapDescribedAsShown("More")
        compose.onNodeWithText("Undo clear").assertDoesNotExist()
        compose.onNodeWithText("Clear").assertIsDisplayed()
    }

    @Test
    fun `clear is not offered when there is nothing to clear`() {
        compose.setContent { CombatScreen(Catalog.load(), Matchup(), onChange = {}, onBack = {}) }

        compose.tapDescribedAsShown("More")
        compose.onNodeWithText("Swap sides").assertIsDisplayed()
        compose.onNodeWithText("Clear").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "w411dp-h2400dp-port-420dpi")
    fun `the sides stand above the units`() {
        compose.setContent { CombatScreen(Catalog.load(), Matchup(), onChange = {}, onBack = {}) }

        fun top(description: String) = compose.onNodeWithContentDescription(description).getUnclippedBoundsInRoot().top
        val units = top("More: Attacker Fighter")
        Side.entries.forEach { assertTrue(top("${it.label} faction") < units, "${it.label} stands below the units") }
    }

    @Test
    fun `the result stays in view at the bottom`() {
        val fleets = Matchup(
            attacker = Party(counts = mapOf(UnitType.Fighter to 1)),
            defender = Party(counts = mapOf(UnitType.Fighter to 1)),
        )
        compose.setContent { CombatScreen(Catalog.load(), fleets, onChange = {}, onBack = {}) }
        expect("Attacker wins 44 %")

        compose.onNodeWithText("Not counted", substring = true).performScrollTo()
        compose.onNodeWithContentDescription("Attacker wins 44 %").assertWhole()
    }

    @Test
    fun `from Now in a game, and back lands on Now`() {
        val app = Device().start(game(seats = 3) {})
        compose.setContent { Shell(app) }

        compose.tapDescribedAsShown("More")
        compose.onNodeWithText("Combat odds").performClick()
        compose.tapDescribedAsShown("More")
        compose.onNodeWithText("Swap sides").assertIsDisplayed()
        compose.onNodeWithText("Swap sides").performClick()
        compose.tapDescribedAsShown("Back")

        compose.runOnIdle { assertEquals(Screen.Now, app.navigator.current) }
    }

    @Test
    fun `one brass at most and everything in a group, outside a game on a phone`() = audit()

    @Test
    @Config(qualifiers = TABLET)
    fun `one brass at most and everything in a group, outside a game on a tablet`() = audit()

    @Test
    fun `one brass at most and everything in a group, in a game on a phone`() = auditInGame("More")

    @Test
    @Config(qualifiers = TABLET)
    fun `one brass at most and everything in a group, in a game on a tablet`() = auditInGame(null)

    /** With something to clear, and the menu that a phone holds the acts in opened as well. */
    private fun audit() {
        val fleets = Matchup(attacker = Party(counts = mapOf(UnitType.Fighter to 1)))
        compose.setContent { CombatScreen(Catalog.load(), fleets, onChange = {}, onBack = {}) }
        compose.assertScreenRules()

        if (compose.onAllNodesWithContentDescription("More").fetchSemanticsNodes().isNotEmpty()) {
            compose.tapDescribedAsShown("More")
            compose.assertScreenRules()
        }
    }

    private fun auditInGame(menu: String?) {
        compose.setContent { Shell(Device().start(game(seats = 3) {}, Screen.Combat)) }
        compose.assertScreenRules()

        if (menu != null) {
            compose.tapDescribedAsShown(menu)
            compose.assertScreenRules()
        }
    }

    private fun percent(chance: Double) = "${(chance * 100).roundToInt()} %"

    private fun expect(vararg descriptions: String) = descriptions.forEach {
        compose.waitUntilAtLeastOneExists(hasContentDescription(it), 10_000)
    }
}
