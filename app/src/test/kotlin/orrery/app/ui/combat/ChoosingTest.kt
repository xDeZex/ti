package orrery.app.ui.combat

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import orrery.app.PHONE
import orrery.app.StillTheme
import orrery.catalog.CombatModifierId
import orrery.catalog.UnitType
import orrery.combat.Cargo
import orrery.combat.Matchup
import orrery.combat.Party
import orrery.combat.ShipState
import orrery.combat.fight
import orrery.testkit.CATALOG

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class ChoosingTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `the owner says which damaged ship is repaired`() {
        val fleets = Matchup(
            attacker = Party(
                counts = mapOf(UnitType.Dreadnought to 3),
                modifiers = setOf(CombatModifierId("da")),
                bonus = -10,
                damaged = mapOf(UnitType.Dreadnought to 2),
            ),
            defender = Party(counts = mapOf(UnitType.Cruiser to 1), bonus = 10),
        )
        val rolled = checkNotNull(fleets.fight(CATALOG, seed = 1)).roll().roll()
        var course by mutableStateOf(Course(rolled.take(rolled.suggestion())))
        compose.setContent {
            StillTheme { FightScreen(CATALOG, course, { course = it }, seed = { 99 }, onDone = {}, onBack = {}) }
        }
        compose.onNodeWithText("Attacker: 1 ship to repair").assertExists()
        compose.onNode(isRepairButton()).assertIsNotEnabled()
        compose.onNodeWithContentDescription("Attacker Dreadnought I #1").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Attacker Dreadnought I #2").performScrollTo().performClick()
        compose.onNode(isRepairButton()).performClick()
        val now = compose.runOnIdle { course.now }
        assertEquals(2, now.round)
        assertEquals(
            listOf(ShipState.Damaged, ShipState.Whole, ShipState.Damaged),
            now.attacker.single().ships.map { it.state },
        )
    }

    @Test
    fun `after the end the owner says what is left without room`() {
        showWon(Party(counts = mapOf(UnitType.Dreadnought to 1, UnitType.Fighter to 1), cargo = Cargo(infantry = 1)))
        compose.onNodeWithText("Attacker: 1 unit without room to remove").assertExists()
        compose.onNodeWithText("Attacker wins").assertExists()
        compose.onNodeWithText("Round 1").assertDoesNotExist()
        // Nobody rolls any more.
        compose.onNodeWithText("2 dice").assertDoesNotExist()
        compose.onNodeWithContentDescription("Attacker Infantry I").performScrollTo().performClick()
        compose.onNode(hasText("Remove 1 unit without room") and hasClickAction()).performClick()
        compose.onNodeWithText("Attacker wins").assertExists()
        compose.onNodeWithText("Attacker has no room for 1 Infantry I", substring = true).assertExists()
    }

    @Test
    fun `what a space dock does not help has to be among them`() {
        showWon(crowded)
        (1..3).forEach {
            compose.onNodeWithContentDescription("Attacker Fighter I #$it").performScrollTo().performClick()
        }
        compose.onNodeWithText("Attacker: 2 or more of them have to be ground forces").assertExists()
        compose.onNode(hasText("Remove 3 units without room") and hasClickAction()).assertIsNotEnabled()
    }

    @Test
    fun `where nobody said what a side carries, the end asks it to look`() {
        showWon(crowded.copy(cargo = null))
        compose.onNodeWithText("Attacker: see what the ships left can carry", substring = true).assertExists()
    }

    private fun showWon(attacker: Party) {
        var course by mutableStateOf(Course(attacker.won()))
        compose.setContent {
            StillTheme { FightScreen(CATALOG, course, { course = it }, seed = { 99 }, onDone = {}, onBack = {}) }
        }
    }

    private fun isRepairButton() = hasText("Repair 1 ship") and hasClickAction()
}
