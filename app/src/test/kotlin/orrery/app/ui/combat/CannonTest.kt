package orrery.app.ui.combat

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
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
import orrery.app.assertScreenRules
import orrery.app.tapAsShown
import orrery.app.tapDescribed
import orrery.app.tapDescribedAsShown
import orrery.catalog.CombatModifierId
import orrery.catalog.FactionId
import orrery.catalog.RollType
import orrery.catalog.UnitType
import orrery.catalog.UnitType.Carrier
import orrery.catalog.UnitType.Cruiser
import orrery.catalog.UnitType.Fighter
import orrery.catalog.UnitType.Pds
import orrery.combat.Cargo
import orrery.combat.Ending
import orrery.combat.Fight
import orrery.combat.FightStep
import orrery.combat.Matchup
import orrery.combat.Party
import orrery.combat.Side
import orrery.combat.fight
import orrery.testkit.CATALOG

/** Space cannon fire before the first round. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class CannonTest {
    @get:Rule
    val compose = createComposeRule()

    private var course by mutableStateOf<Course?>(null)

    private val now get() = compose.runOnIdle { checkNotNull(course).now }

    private fun party(vararg units: Pair<UnitType, Int>) = Party(counts = mapOf(*units))

    private fun show(attacker: Party, defender: Party, fast: Boolean = false, wanted: (Fight) -> Boolean = { true }) {
        val matchup = Matchup(attacker = attacker, defender = defender)
        val fight = (0L..5_000L).firstNotNullOf { seed -> matchup.fight(CATALOG, seed)?.takeIf(wanted) }
        course = Course(fight).copy(fast = fast)
        compose.setContent {
            StillTheme {
                FightScreen(CATALOG, checkNotNull(course), { course = it }, seed = { 99 }, onDone = {}, onBack = {})
            }
        }
    }

    private fun Fight.hits(count: Int) = roll().salvos.single().hits == count

    private fun shown(text: String) = compose.onNodeWithText(text).assertIsDisplayed()

    private fun gone(text: String) = compose.onAllNodesWithText(text, substring = true).assertCountEquals(0)

    private val battery = party(Cruiser to 1, Pds to 1)

    @Test
    fun `cannon fire is a step of its own, one side after the other`() {
        show(party(Cruiser to 1, Pds to 2), party(Cruiser to 2, Pds to 1)) { it.hits(1) }
        shown("Space cannon")
        shown("Before round 1")
        gone("Retreat")
        compose.onNodeWithContentDescription("To roll: 2 PDS 6+").assertIsDisplayed()
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        compose.tapAsShown("Attacker rolls 2 cannon dice")
        compose.mainClock.advanceTimeBy(500)
        shown("Show all")
        gone("make 1 hit")

        compose.mainClock.autoAdvance = true
        shown("The attacker's space cannon make 1 hit.")
        shown("Defender: 1 hit to place")
        shown("1 die")
        compose.assertScreenRules()
        compose.tapDescribed("Defender Cruiser I #1")
        compose.tapAsShown("Take 1 hit")
        shown("Defender loses 1 Cruiser I to the space cannon.")
        shown("Space cannon")
        compose.tapAsShown("Hold fire")
        shown("Defender holds its fire.")
        shown("Round 1")
        shown("from the space cannon")
        compose.onNodeWithText("Attacker rolls 1 die").assertIsDisplayed()
    }

    @Test
    fun `what fires beside the ships is no ship to tap`() {
        show(battery, battery) { it.hits(1) }
        compose.onAllNodesWithText("1 PDS I").assertCountEquals(2)
        compose.tapAsShown("Attacker rolls 1 cannon die")
        compose.onAllNodes(hasText("1 PDS I") and hasText("6+ · cannot be hit here")).assertCountEquals(2)[0]
            .assertHasNoClickAction()
        compose.onAllNodesWithContentDescription("PDS", substring = true).assertCountEquals(1)
        compose.tapAsShown("Take 1 hit")
        compose.tapAsShown("Hold fire")
        gone("PDS")
    }

    @Test
    fun `each side fires or holds its fire, in Fast too`() {
        show(battery, battery, fast = true)
        shown("Space cannon")
        compose.tapAsShown("Hold fire")
        compose.onNodeWithContentDescription("Attacker: holds its fire").assertIsDisplayed()
        compose.onNodeWithContentDescription("Defender: not rolled yet").assertIsDisplayed()
        compose.tapAsShown("Defender rolls 1 cannon die")
        assertEquals(listOf(Side.Defender to RollType.SpaceCannon), now.salvos.map { it.side to it.roll })
        val hits = now.salvos.single().hits
        compose.onNodeWithContentDescription("Defender: $hits ${if (hits == 1) "hit" else "hits"} of the cannon")
            .assertIsDisplayed()
        gone("Hold fire")
    }

    @Test
    fun `an ambush can be left out, in Fast too`() {
        show(party(Cruiser to 1).copy(faction = FactionId("mentak")), party(Cruiser to 1), fast = true)
        compose.onNodeWithText("Attacker rolls 1 ambush die").assertExists()
        compose.tapAsShown("Hold fire")
        shown("Fight round 1")
        assertEquals(emptyList(), now.salvos)
    }

    @Test
    fun `a side without cannon says so`() {
        show(battery, party(Cruiser to 2)) { it.hits(0) }
        shown("no cannon")
        compose.tapAsShown("Attacker rolls 1 cannon die")
        shown("The attacker's space cannon do not hit.")
        shown("Round 1")
    }

    @Test
    fun `hits that a card chosen beforehand cancels are counted, also once the other side fires`() {
        val jets = party(Cruiser to 2, Pds to 1).copy(modifiers = setOf(CombatModifierId("mjets")))
        show(party(Cruiser to 1, Pds to 2), jets) { it.hits(2) }
        compose.tapAsShown("Attacker rolls 2 cannon dice")
        shown("The attacker's space cannon make 2 hits, 1 cancelled.")
        shown("Defender: 1 hit to place")
        compose.tapDescribed("Defender Cruiser I #2")
        compose.tapAsShown("Take 1 hit")
        val dice = compose.onNodeWithContentDescription("2 hits, 1 cancelled", substring = true)
        dice.assertIsDisplayed()
        compose.tapAsShown("Defender rolls 1 cannon die")
        // The attacker's dice are one line now.
        compose.onNodeWithText("1 cancelled", substring = true).assertIsDisplayed()
        compose.onNodeWithText("2 hits").assertIsDisplayed()
    }

    @Test
    fun `what loses its room is chosen before the first round`() {
        val fleet = party(Carrier to 1, Cruiser to 1, UnitType.Dreadnought to 1, Fighter to 2)
        show(battery, fleet.copy(cargo = Cargo(infantry = 1))) { it.hits(1) }
        compose.tapAsShown("Attacker rolls 1 cannon die")
        gone("Infantry")
        compose.tapDescribed("Defender Carrier I")
        compose.tapAsShown("Take 1 hit")
        shown("Space cannon")
        shown("Defender: 2 units without room to remove")
        compose.assertScreenRules()
        compose.tapDescribed("Defender Infantry I")
        compose.tapDescribed("Defender Fighter I #1")
        compose.tapAsShown("Remove 2 units without room")
        shown("Defender has no room for 1 Fighter I, 1 Infantry I.")
        shown("Round 1")
    }

    @Test
    fun `where nobody said what a side carries, it is asked to look`() {
        show(battery, party(Carrier to 1, Cruiser to 1)) { it.hits(1) }
        compose.tapAsShown("Attacker rolls 1 cannon die")
        compose.tapDescribed("Defender Carrier I")
        compose.tapAsShown("Take 1 hit")
        shown("Defender loses 1 Carrier I to the space cannon. Defender: see what the ships left can carry.")
    }

    @Test
    fun `when cannon leave nobody to fight, the ending says so`() {
        show(battery, party(Cruiser to 1)) { it.hits(1) }
        compose.tapAsShown("Attacker rolls 1 cannon die")
        compose.tapAsShown("Take 1 hit")
        assertEquals(Ending.NoCombat(Side.Attacker), now.ending)
        shown("No combat took place")
        compose.onNodeWithText("Only the attacker has ships left", substring = true).assertIsDisplayed()
        gone("Attacker wins")
        gone("Over in round")
    }

    @Test
    fun `when both have lost every ship to cannon, nobody has any left`() {
        show(battery, battery) { it.hits(1) && it.roll().run { take(suggestion()) }.roll().step is FightStep.TakeHits }
        compose.tapAsShown("Attacker rolls 1 cannon die")
        compose.tapAsShown("Take 1 hit")
        compose.tapAsShown("Defender rolls 1 cannon die")
        compose.tapAsShown("Take 1 hit")
        assertEquals(Ending.NoCombat(null), now.ending)
        compose.onNodeWithText("Nobody has ships left", substring = true).assertIsDisplayed()
    }

    @Test
    fun `a card names the space cannon while they are in question, and after it`() {
        show(party(Cruiser to 1, Pds to 1), party(Cruiser to 2)) { it.hits(1) }
        compose.tapAsShown("Play a card")
        shown("Cannon rolls")
        compose.onNodeWithText("Hits of the space cannon").performScrollTo().assertIsDisplayed()
        gone("In every later round too")
        compose.tapDescribedAsShown("On the attacker's cannon rolls: +1")
        shown("+1 on the attacker's cannon rolls.")

        compose.tapAsShown("Attacker rolls 1 cannon die")
        compose.tapDescribed("Defender Cruiser I #1")
        compose.tapAsShown("Take 1 hit")
        compose.tapAsShown("Play a card")
        shown("Rolls in round 1")
        compose.onNodeWithText("Attacker: dice of the space cannon to change").performScrollTo().assertIsDisplayed()
        compose.onNode(hasText("Defender") and isSelectable() and hasAnyAncestor(isDialog()))
            .performScrollTo().performClick()
        compose.onNodeWithText("Cancel hits of the space cannon on the defender").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `a side without cannon plays on its rolls of the round`() {
        show(battery, party(Cruiser to 1))
        compose.tapAsShown("Play a card")
        compose.onNode(hasText("Defender") and isSelectable() and hasAnyAncestor(isDialog())).performClick()
        compose.tapDescribedAsShown("On the defender's rolls: +1")
        shown("+1 on the defender's rolls in round 1.")
    }

    @Test
    fun `holding fire is no card, and the cards before round 1 stand apart`() {
        show(battery, battery)
        compose.tapAsShown("Hold fire")
        compose.onAllNodesWithText("Cards played").assertCountEquals(0)
        course =
            checkNotNull(course).run { act(now.playing(Side.Defender, orrery.combat.Play.AddHits(Side.Attacker, 1))) }
        val logged = checkNotNull(course).logged().single()
        assertEquals(1, logged.place)
        assertEquals("Space cannon", logged.stage)
    }
}
