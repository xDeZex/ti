package orrery.app.ui.combat

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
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
import orrery.app.fromMore
import orrery.app.tap
import orrery.app.tapAsShown
import orrery.app.tapDescribed
import orrery.app.tapDescribedAsShown
import orrery.catalog.CombatModifierId
import orrery.catalog.FactionId
import orrery.catalog.RollType
import orrery.catalog.UnitType
import orrery.catalog.UnitType.Carrier
import orrery.catalog.UnitType.Cruiser
import orrery.catalog.UnitType.Dreadnought
import orrery.catalog.UnitType.Fighter
import orrery.catalog.UnitType.Pds
import orrery.combat.Ending
import orrery.combat.Fight
import orrery.combat.FightStep
import orrery.combat.Matchup
import orrery.combat.Party
import orrery.combat.Side
import orrery.combat.fight
import orrery.combat.freeRoll
import orrery.combat.standing
import orrery.testkit.CATALOG

/** The start of combat, and what is played by hand there and between two rounds. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class OpeningTest {
    @get:Rule
    val compose = createComposeRule()

    private var course by mutableStateOf<Course?>(null)

    private val now get() = compose.runOnIdle { checkNotNull(course).now }

    private fun party(vararg units: Pair<UnitType, Int>, faction: String? = null, bonus: Int = 0) =
        Party(counts = mapOf(*units), faction = faction?.let(::FactionId), bonus = bonus)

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

    private fun card() = compose.tapAsShown("Play a card")

    private fun choose(name: String) =
        compose.onNode(hasContentDescription(name, substring = true) and hasAnyAncestor(isDialog())).performScrollTo()
            .performClick()

    private val raiders = party(Cruiser to 2, faction = "mentak")

    private val cannoneers = party(Cruiser to 3).copy(modifiers = setOf(CombatModifierId("asc")))

    @Test
    fun `an ambush is a step of its own, with what it hit and what was lost`() {
        show(raiders, party(Cruiser to 3)) { it.hits(1) }
        shown("Round 1")
        shown("Ambush")
        gone("Hold fire")
        gone("Retreat")
        shown("no ambush")
        compose.assertScreenRules()
        compose.tapAsShown("Attacker rolls 2 ambush dice")
        shown("The attacker's ambush makes 1 hit.")
        shown("Defender: 1 hit to place")
        shown("Ambush")
        compose.tapDescribed("Defender Cruiser I #1")
        compose.tapAsShown("Take 1 hit")
        shown("Defender loses 1 Cruiser I to the ambush.")
        shown("from the ambush")
        gone("Ambush")
        compose.onNodeWithText("Attacker rolls 2 dice").assertIsDisplayed()
    }

    @Test
    fun `an ambush can be left out, in Fast too`() {
        show(raiders, party(Cruiser to 1), fast = true)
        compose.onNodeWithContentDescription("Defender: no ambush").assertIsDisplayed()
        compose.onNodeWithContentDescription("Attacker: not rolled yet").assertIsDisplayed()
        compose.tapAsShown("No ambush")
        shown("Attacker makes no ambush.")
        shown("Fight round 1")
        assertEquals(emptyList(), now.salvos)
        // It was no card.
        compose.tapDescribedAsShown("More")
        gone("Cards played")
    }

    @Test
    fun `an ambush in Fast says its hits, and not those of the round`() {
        show(raiders, party(Cruiser to 3), fast = true) { it.hits(0) }
        compose.tapAsShown("Attacker rolls 2 ambush dice")
        shown("The attacker's ambush does not hit.")
        compose.onNodeWithContentDescription("Attacker: 0 hits of the ambush").assertIsDisplayed()
        compose.onNodeWithContentDescription("Defender: no ambush").assertIsDisplayed()
        compose.tapAsShown("Fight round 1")
        assertEquals(3, now.salvos.size)
        gone("of the ambush")
    }

    @Test
    fun `cannon that held their fire are told from an ambush that was left out`() {
        show(party(Cruiser to 2, faction = "mentak"), party(Cruiser to 3, Pds to 1), fast = true) { it.hits(0) }
        compose.tapAsShown("Defender rolls 1 cannon die")
        compose.tapAsShown("No ambush")
        compose.onNodeWithContentDescription("Attacker: no cannon").assertIsDisplayed()
    }

    @Test
    fun `cards at an ambush are for the round, since nothing modifies it`() {
        show(raiders, party(Cruiser to 3)) { it.hits(1) }
        compose.tapAsShown("Attacker rolls 2 ambush dice")
        card()
        compose.onNodeWithText("Hits of the ambush").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Rolls in round 1").performScrollTo().assertIsDisplayed()
        choose("Attacker Cruiser I #1")
        compose.tapAsShown("One die more")
        assertEquals(3, now.toRoll(Side.Attacker).size)
        assertEquals(2, now.salvos.single().dice.size)
    }

    @Test
    fun `Assault Cannon says who loses a ship to what, before any dice`() {
        show(cannoneers, party(Dreadnought to 1, Carrier to 1, Fighter to 2))
        shown("Round 1")
        shown("Assault Cannon")
        shown("The attacker's Assault Cannon takes one ship of the defender, but no fighter.")
        shown("Defender: 1 ship to lose to Assault Cannon")
        compose.onNodeWithText("Lose 1 ship").assertIsNotEnabled()
        compose.assertScreenRules()
        compose.tapDescribed("Defender Carrier I")
        compose.tapAsShown("Lose 1 ship")
        shown("Defender loses Carrier I to Assault Cannon.")
        gone("but no fighter")
        compose.onNodeWithText("Attacker rolls 3 dice").assertIsDisplayed()
        compose.fromMore("Step back")
        shown("Defender: 1 ship to lose to Assault Cannon")
    }

    @Test
    fun `Assault Cannon after space cannon is no part of them`() {
        show(cannoneers, party(Dreadnought to 1, Carrier to 1, Pds to 1)) { it.hits(0) }
        compose.tapAsShown("Defender rolls 1 cannon die")
        assertEquals(FightStep.Choose::class, now.step?.let { it::class })
        shown("Round 1")
        gone("Before round 1")
        shown("from the space cannon")
        shown(
            "The defender's space cannon do not hit. " +
                "The attacker's Assault Cannon takes one ship of the defender, but no fighter.",
        )
    }

    @Test
    fun `what Assault Cannon took without a question is said at once`() {
        show(cannoneers, party(Cruiser to 2))
        compose.onNodeWithText("to Assault Cannon.", substring = true).assertIsDisplayed()
        shown("Attacker rolls 3 dice")
    }

    @Test
    fun `a battle that is over before any dice says so`() {
        show(cannoneers, party(Cruiser to 1))
        assertEquals(Ending.Won(Side.Attacker), now.ending)
        shown("Attacker wins")
        shown("Defender loses Cruiser I to Assault Cannon.")
        compose.onNodeWithText("Over before anyone rolled", substring = true).assertIsDisplayed()
        shown("Done")
        // Other dice would change nothing.
        gone("Fight again")
        compose.assertScreenRules()
    }

    @Test
    fun `dice of a card are rolled, shown and kept, and disturb nothing`() {
        show(party(Cruiser to 2, bonus = 10), party(Cruiser to 3, bonus = -10))
        compose.tapAsShown("Attacker rolls 2 dice")
        compose.tapAsShown("Defender rolls 3 dice")
        compose.tapDescribed("Defender Cruiser I #1")
        shown("Defender: 1 hit to place")
        card()
        compose.tapDescribed("How many dice plus 1")
        compose.tapDescribed("They hit from minus 1")
        compose.assertScreenRules()
        compose.tap("Roll 2 dice for the defender")
        val faces = checkNotNull(now.freeRoll(0))
        assertEquals(2, faces.size)
        val hits = faces.count { it >= 5 }
        val result = (if (hits == 0) "no hit" else hitsText(hits)) + " with 5 or more"
        shown("Defender rolls 2 dice for a card: $result.")
        compose.onNodeWithContentDescription("Dice of the card: ${faces.joinToString()}").assertIsDisplayed()
        shown("Defender: 1 hit to place")
        gone("Show all")

        compose.fromMore("Cards played")
        shown(
            "Defender rolls 2 dice for a card: ${faces.joinToString()}. ${result.replaceFirstChar {
                it.uppercase()
            }}",
        )
        shown("Defender · card not named")
        compose.tapDescribedAsShown("Close")
        compose.fromMore("Step back")
        assertEquals(emptyList(), now.plays)
    }

    @Test
    fun `between two rounds a ship is given up for a hit`() {
        val yin = party(Cruiser to 2, faction = "yin", bonus = -3)
        show(yin, party(Cruiser to 2, bonus = -3)) { it.rollAll().round == 2 }
        gone("Not rolled yet")
        compose.tapAsShown("Attacker rolls 2 dice")
        compose.tapAsShown("Defender rolls 2 dice")
        shown("Round 2")
        shown("Not rolled yet")
        card()
        compose.onNodeWithText("Cards for the end of round 1 and for the start of round 2 both count now.", true)
            .assertIsDisplayed()
        compose.onNodeWithText("one after the other", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Attacker: ships to destroy or change").performScrollTo().assertIsDisplayed()
        choose("Attacker Cruiser I #1")
        compose.tapAsShown("Destroy")
        shown("Attacker loses Cruiser I #1.")
        shown("Not rolled yet")
        card()
        compose.tapDescribed("Add hits on the defender: 1")
        shown("Defender: 1 hit to place")
        compose.tapDescribed("Defender Cruiser I #2")
        compose.tapAsShown("Take 1 hit")
        assertEquals(2, now.round)
        assertEquals(listOf(1, 1), Side.entries.map { now.standing(it).size })
        compose.onNodeWithText("Attacker rolls 1 die").assertIsDisplayed()
        compose.tapAsShown("Attacker rolls 1 die")
        gone("Not rolled yet")
        card()
        gone("count now")
    }

    @Test
    fun `a card for the start of the battle can be played while an ambush is due`() {
        show(raiders, party(Cruiser to 3))
        card()
        compose.onNodeWithText("Cards for the start of the battle count now.", substring = true).assertIsDisplayed()
        compose.tapDescribed("Add hits on the defender: 1")
        shown("Defender: 1 hit to place")
        compose.tapDescribed("Defender Cruiser I #1")
        compose.tapAsShown("Take 1 hit")
        assertEquals(FightStep.Roll(Side.Attacker, RollType.Ambush), now.step)
    }
}
