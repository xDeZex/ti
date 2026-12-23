package orrery.app.ui.combat

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import kotlin.math.roundToInt
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import orrery.app.Device
import orrery.app.PHONE
import orrery.app.Screen
import orrery.app.Shell
import orrery.catalog.Catalog
import orrery.catalog.UnitType
import orrery.combat.Battlefield
import orrery.combat.Matchup
import orrery.combat.Party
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

        tap("More: Attacker Fighter")
        tap("More: Defender Fighter")
        expect("Attacker wins 44 %", "Defender wins 44 %", "Both gone 11 %")
    }

    @Test
    fun `from the tools of a game, and the fleets are still there afterwards`() {
        val app = Device().start(game(seats = 3) {}, Screen.Tools)
        compose.setContent { Shell(app) }
        compose.onNodeWithText("Combat odds").performClick()
        tap("More: Attacker Fighter")
        tap("More: Defender Fighter")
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

        tap("More: Attacker Cruiser")
        compose.onNodeWithText("Swap sides").performClick()
        assertEquals(1, matchup.defender.count(UnitType.Cruiser))

        scrollTo("Attacker faction")
        compose.onNodeWithText("Yin", substring = true).performScrollTo().performClick()
        assertEquals("yin", matchup.attacker.faction?.value)
        scrollTo("Attacker: Cruiser II")
        assertEquals(setOf(UnitType.Cruiser), matchup.attacker.upgraded)
        scrollTo("More: Rounds")
        assertEquals(1, matchup.rounds)
        scrollTo("Fewer: Rounds")
        assertEquals(null, matchup.rounds)

        compose.onNodeWithContentDescription("Ground").performClick()
        scrollTo("More: Attacker Infantry")
        assertEquals(Battlefield.Ground, matchup.field)
        assertEquals(1, matchup.attacker.count(UnitType.Infantry))
    }

    private fun percent(chance: Double) = "${(chance * 100).roundToInt()} %"

    private fun tap(description: String) = compose.onNodeWithContentDescription(description).performClick()

    private fun scrollTo(description: String) =
        compose.onNodeWithContentDescription(description).performScrollTo().performClick()

    private fun expect(vararg descriptions: String) = descriptions.forEach {
        compose.waitUntilAtLeastOneExists(hasContentDescription(it), 10_000)
    }
}
