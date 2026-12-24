package orrery.app.ui.combat

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import orrery.app.PHONE
import orrery.catalog.FactionId
import orrery.combat.Battlefield
import orrery.combat.Matchup
import orrery.combat.Party
import orrery.testkit.CATALOG

/** The dice under a unit where the sides are entered are those that are rolled. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class SetupDiceTest {
    @get:Rule
    val compose = createComposeRule()

    private fun show(matchup: Matchup) = compose.setContent { CombatScreen(CATALOG, matchup, onChange = {}) }

    private fun dice(text: String, count: Int) = compose.onAllNodesWithText(text).assertCountEquals(count)

    @Test
    fun `what a faction always adds is in the number`() {
        show(Matchup(attacker = Party(FactionId("sardakk")), defender = Party()))
        // Their war sun hits on 2 and another on 3.
        dice("3×2+ each", 1)
        dice("3×3+ each", 1)
    }

    @Test
    fun `what a faction always takes away is in it too, on the ground`() {
        show(Matchup(Battlefield.Ground, Party(FactionId("jolnar")), Party()))
        // Infantry hits on 8, and theirs on 9.
        dice("9+", 1)
        dice("8+", 1)
    }
}
