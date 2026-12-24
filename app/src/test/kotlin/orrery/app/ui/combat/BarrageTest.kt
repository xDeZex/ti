package orrery.app.ui.combat

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isSelectable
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
import orrery.app.assertBrassStandsStill
import orrery.app.assertIconsLabelled
import orrery.app.assertScreenRules
import orrery.app.described
import orrery.app.tapAsShown
import orrery.app.tapDescribed
import orrery.app.tapDescribedAsShown
import orrery.catalog.CombatModifierId
import orrery.catalog.FactionId
import orrery.catalog.UnitType
import orrery.catalog.UnitType.Cruiser
import orrery.catalog.UnitType.Destroyer
import orrery.catalog.UnitType.Dreadnought
import orrery.catalog.UnitType.Fighter
import orrery.catalog.UnitType.Flagship
import orrery.combat.Fight
import orrery.combat.FightStep
import orrery.combat.Matchup
import orrery.combat.Party
import orrery.combat.Play
import orrery.combat.ShipState
import orrery.combat.Side
import orrery.combat.fight
import orrery.testkit.CATALOG

/** The barrage before the first round, and what the powers of factions and ships do to a battle by themselves. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class BarrageTest {
    @get:Rule
    val compose = createComposeRule()

    private var course by mutableStateOf<Course?>(null)

    private val now get() = compose.runOnIdle { checkNotNull(course).now }

    private fun party(vararg ships: Pair<UnitType, Int>, faction: String? = null, bonus: Int = 0) =
        Party(counts = mapOf(*ships), faction = faction?.let(::FactionId), bonus = bonus)

    private fun show(attacker: Party, defender: Party, fast: Boolean = false, wanted: (Fight) -> Boolean = { true }) {
        val matchup = Matchup(attacker = attacker, defender = defender)
        val fight = (0L..5_000L).firstNotNullOf { seed -> matchup.fight(CATALOG, seed)?.takeIf(wanted) }
        course = Course(fight).copy(fast = fast)
        compose.setContent {
            StillTheme {
                FightScreen(CATALOG, checkNotNull(course), {
                    course = it
                }, seed = { 99 }, onDone = {}, onBack = {})
            }
        }
    }

    private fun told(text: String) = compose.onNodeWithText(text).assertIsDisplayed()

    private fun assertRules() {
        compose.assertScreenRules()
        compose.assertIconsLabelled()
        compose.assertBrassStandsStill()
    }

    private fun gone(text: String) = compose.onAllNodesWithText(text, substring = true).assertCountEquals(0)

    private fun becomes(state: String) = SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, state)

    private fun states(side: Side, type: UnitType) =
        now.squads(side).first { it.card.type == type }.ships.map { it.state }

    /** Three of four barrage dice hit, and there is one fighter. */
    private fun showThreeHits(fast: Boolean = false) =
        show(party(Destroyer to 2), party(Cruiser to 4, Fighter to 1), fast) { it.roll().salvos.single().hits == 3 }

    private val leftOver = "Defender loses 1 fighter to the barrage. The 2 hits left over are lost."

    @Test
    fun `a barrage is a roll of its own, and says what it came to once the dice lie`() {
        showThreeHits()
        compose.onNodeWithText("Anti-fighter barrage").assertIsDisplayed()
        compose.onNodeWithText("no barrage").assertIsDisplayed()
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        compose.tapAsShown("Attacker rolls 4 barrage dice")
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithText("Show all").assertIsDisplayed()
        gone("loses")
        compose.onNodeWithContentDescription("Fighter I: 1 whole").assertExists()

        compose.mainClock.autoAdvance = true
        told(leftOver)
        compose.onNodeWithContentDescription("Fighter I: 0 whole, 1 lost").assertExists()
        compose.onNodeWithText("from the barrage").assertIsDisplayed()
        compose.tapAsShown("Attacker rolls 2 dice")
        gone("barrage")
    }

    @Test
    fun `in fast mode the round says what its barrage came to`() {
        showThreeHits(fast = true)
        compose.onNodeWithContentDescription("Defender: no barrage").assertExists()
        compose.tapAsShown("Roll the barrage")
        told(leftOver)
        compose.onNodeWithContentDescription("Attacker: 3 hits in the barrage").assertExists()
        compose.onNodeWithContentDescription("Defender: no barrage").assertExists()
    }

    @Test
    fun `in fast mode a card can still save what the barrage hit`() {
        showThreeHits(fast = true)
        compose.tapAsShown("Roll the barrage")
        assertEquals(listOf(ShipState.Lost), states(Side.Defender, Fighter))
        course = checkNotNull(course).act(now.playing(Side.Defender, Play.CancelHits(Side.Defender, 3)))
        assertEquals(listOf(ShipState.Whole), states(Side.Defender, Fighter))
    }

    @Test
    fun `a barrage without a fighter to hit, and one that misses`() {
        show(party(Destroyer to 1), party(Destroyer to 1)) {
            it.roll().salvos.last().hits == 1 && it.roll().roll().salvos.last().hits == 0
        }
        compose.tapAsShown("Attacker rolls 2 barrage dice")
        compose.tapAsShown("Defender rolls 2 barrage dice")
        told(
            "The defender's barrage does not hit. " +
                "The attacker's barrage finds no fighter. Its hit is lost.",
        )
    }

    @Test
    fun `Raid Formation, the side that rolled says which ships are damaged`() {
        val argent = party(Destroyer to 2, faction = "argent").copy(upgraded = setOf(Destroyer))
        show(argent, party(Dreadnought to 3, Fighter to 1)) { it.roll().salvos.single().hits == 3 }
        compose.tapAsShown("Attacker rolls 6 barrage dice")
        told("Defender loses 1 fighter to the barrage.")
        told("Attacker: 2 ships of the defender to damage")
        compose.onNodeWithText("Damage 2 ships").assertIsNotEnabled()
        assertRules()
        compose.tapDescribed("Defender Dreadnought I #1")
        told("Attacker: 1 more ship of the defender to damage")
        compose.tapDescribed("Defender Dreadnought I #3")
        compose.described("Defender Dreadnought I #3").assert(becomes("to be damaged"))
        compose.described("Defender Dreadnought I #2").assertIsNotEnabled()
        told("Attacker: all chosen")
        compose.tapAsShown("Damage 2 ships")
        told("The barrage damages Dreadnought I #1, Dreadnought I #3 of the defender.")
        assertEquals(listOf(ShipState.Damaged, ShipState.Whole, ShipState.Damaged), states(Side.Defender, Dreadnought))
    }

    @Test
    fun `a repair is told, by itself and by choice`() {
        val armour = party(Dreadnought to 3, bonus = -10).copy(
            modifiers = setOf(CombatModifierId("da")),
            damaged = mapOf(Dreadnought to 1),
        )
        show(armour, party(Cruiser to 1, bonus = -3)) { it.rollAll().step is FightStep.Roll }
        compose.tapAsShown("Attacker rolls 3 dice")
        compose.tapAsShown("Defender rolls 1 die")
        told("Attacker repairs Dreadnought I #1.")
        assertEquals(2, now.round)
    }

    @Test
    fun `a ship that takes all others with it`() {
        show(party(Flagship to 1, Cruiser to 1, faction = "yin", bonus = -10), party(Cruiser to 3, bonus = 10))
        compose.tapAsShown("Attacker rolls 3 dice")
        compose.tapAsShown("Defender rolls 3 dice")
        compose.tapAsShown("Take 3 hits")
        told("Nobody is left")
        told("The ship that was lost takes every other ship with it.")
    }

    @Test
    fun `a die that makes more than one hit says how many`() {
        show(party(Flagship to 1, faction = "jolnar"), party(Cruiser to 6)) {
            it.roll().salvos.single().dice.map { die -> die.worth } == listOf(3, 0)
        }
        compose.tapAsShown("Attacker rolls 2 dice")
        compose.onNodeWithContentDescription("counts 3 hits", substring = true).assertIsDisplayed()
        compose.onNodeWithContentDescription("3 hits", substring = true).assertExists()
    }

    @Test
    fun `sustaining against the Mentak flagship comes last, with why not, and can be done anyway`() {
        val mentak = party(Flagship to 1, faction = "mentak", bonus = 10)
        show(mentak, party(Dreadnought to 3, bonus = -10))
        compose.tapAsShown("Attacker rolls 2 dice")
        compose.tapAsShown("Defender rolls 3 dice")
        val first = "Defender Dreadnought I #1"
        compose.tapDescribed(first)
        compose.described(first).assert(becomes("destroyed without sustaining, takes 1 hit"))
        compose.tapDescribed(first)
        compose.described(first).assert(becomes("sustains, takes 1 hit"))
        compose.tapDescribed("Defender Dreadnought I #2")
        told("Defender: An enemy ship keeps these ships from sustaining.")
        assertRules()
        compose.tapAsShown("Take 2 hits anyway")
        assertEquals(listOf(ShipState.Damaged, ShipState.Lost, ShipState.Whole), states(Side.Defender, Dreadnought))
    }

    @Test
    fun `a card names the barrage while that is in question, and after it`() {
        showThreeHits()
        compose.tapAsShown("Play a card")
        compose.onNodeWithText("Barrage rolls").assertIsDisplayed()
        gone("In every later round too")
        compose.tapDescribedAsShown("On the attacker's barrage rolls: +1")
        told("+1 on the attacker's barrage rolls.")
        compose.tapAsShown("Attacker rolls 4 barrage dice")
        compose.tapAsShown("Play a card")
        compose.onNodeWithText("Rolls in round 1").assertIsDisplayed()
        compose.onNode(hasText("Defender") and isSelectable() and hasAnyAncestor(isDialog())).performClick()
        compose.onNodeWithText("Cancel hits of the barrage on the defender").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Attacker: dice of the barrage to change").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `a card says which closed round it goes back to`() {
        show(party(Cruiser to 1, bonus = -3), party(Cruiser to 1, bonus = -3)) { it.rollAll().step is FightStep.Roll }
        compose.tapAsShown("Attacker rolls 1 die")
        compose.tapAsShown("Defender rolls 1 die")
        compose.tapAsShown("Play a card")
        compose.onNodeWithText("Rolls in round 2").assertIsDisplayed()
        compose.onNodeWithText("Hits").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Attacker: dice of round 1 to change").performScrollTo().assertIsDisplayed()
    }
}
