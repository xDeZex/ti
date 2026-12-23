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

    private fun isRepairButton() = hasText("Repair 1 ship") and hasClickAction()
}
