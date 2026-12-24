package orrery.app.ui.combat

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import orrery.app.PHONE
import orrery.app.StillTheme
import orrery.app.assertInReach
import orrery.app.fightToTheEnd
import orrery.app.tapAsShown
import orrery.app.tapDescribed
import orrery.app.tapDescribedAsShown
import orrery.catalog.UnitType
import orrery.catalog.UnitType.Cruiser
import orrery.catalog.UnitType.Dreadnought
import orrery.catalog.UnitType.Fighter
import orrery.combat.Ending
import orrery.combat.FightStep
import orrery.combat.Matchup
import orrery.combat.Party
import orrery.combat.Play
import orrery.combat.ShipState
import orrery.combat.Side
import orrery.combat.fight
import orrery.testkit.CATALOG

/** Cards and abilities, played by hand on the battle as it lies on the table. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class CardTest {
    @get:Rule
    val compose = createComposeRule()

    private var course by mutableStateOf<Course?>(null)

    private val now get() = compose.runOnIdle { checkNotNull(course).now }

    private fun party(vararg ships: Pair<UnitType, Int>, bonus: Int) = Party(counts = mapOf(*ships), bonus = bonus)

    /** Every die of these hits. */
    private fun sure(vararg ships: Pair<UnitType, Int>) = party(*ships, bonus = 10)

    /** And none of these. */
    private fun hopeless(vararg ships: Pair<UnitType, Int>) = party(*ships, bonus = -10)

    private fun show(attacker: Party, defender: Party, seed: Long = 1) {
        course = Course(checkNotNull(Matchup(attacker = attacker, defender = defender).fight(CATALOG, seed)))
        compose.setContent {
            StillTheme {
                FightScreen(CATALOG, checkNotNull(course), {
                    course = it
                }, seed = { 99 }, onDone = {}, onBack = {})
            }
        }
    }

    private fun rollBoth() = Side.entries.forEach {
        compose.onNode(hasText("${it.label} rolls", substring = true) and hasClickAction()).performClick()
    }

    private fun takeAsSuggested() {
        compose.tapAsShown("Suggest")
        compose.onNode(hasText("Take ", substring = true) and hasClickAction()).performClick()
    }

    private fun told(text: String) = compose.onNodeWithText(text, substring = true).assertIsDisplayed()

    private fun gone(text: String) = compose.onAllNodesWithText(text, substring = true).assertCountEquals(0)

    private fun states(side: Side) = now.squads(side).flatMap { it.ships }.map { it.state }

    @Test
    fun `the action stands in the same place at every moment, and says nothing else`() {
        show(sure(Dreadnought to 2), sure(Dreadnought to 2))
        fun place() = compose.onNodeWithText("Play a card").assertInReach().fetchSemanticsNode().boundsInRoot
        val first = place()
        rollBoth()
        assertEquals(first, place())
        compose.tapAsShown("Fast")
        assertEquals(first, place())
        compose.fightToTheEnd()
        assertEquals(first, place())
    }

    @Test
    fun `Direct Hit in two taps, after both have answered and the round has closed`() {
        show(sure(Dreadnought to 2), sure(Dreadnought to 2))
        rollBoth()
        repeat(2) { takeAsSuggested() }
        compose.onNodeWithText("Round 2").assertIsDisplayed()

        compose.tapAsShown("Play a card")
        compose.tapAsShown("Defender: Dreadnought I #1")
        compose.onNodeWithText("Round 1").assertIsDisplayed()
        told("the defender loses Dreadnought I #1. Back to round 1. Defender chooses anew which ships take 1 hit.")
        told("Defender: 1 hit to take")
        assertEquals(listOf(ShipState.Lost, ShipState.Whole), states(Side.Defender))
        // The dice lie as they lay.
        gone("Show all")

        compose.tapDescribed("Defender Dreadnought I #2")
        compose.tapAsShown("Take 1 hit")
        compose.onNodeWithText("Round 2").assertIsDisplayed()
        gone("Back to round 1")
        assertEquals(listOf(ShipState.Lost, ShipState.Damaged), states(Side.Defender))
        assertEquals(listOf(ShipState.Damaged, ShipState.Damaged), states(Side.Attacker))
    }

    @Test
    fun `a ship that a card destroys between two rounds ends the battle in the round that was rolled`() {
        show(sure(Cruiser to 1), hopeless(Dreadnought to 1))
        rollBoth()
        takeAsSuggested()
        compose.tapAsShown("Play a card")
        compose.tapAsShown("Defender: Dreadnought I")
        told("Attacker wins")
        told("Over in round 1")
    }

    @Test
    fun `between two rounds the line by the cards says that Direct Hit still has a ship`() {
        show(sure(Dreadnought to 2), sure(Dreadnought to 2))
        gone("Direct Hit still possible")
        rollBoth()
        repeat(2) { takeAsSuggested() }
        told("Direct Hit still possible")
        rollBoth()
        gone("Direct Hit still possible")
    }

    @Test
    fun `nothing is said of Direct Hit where only an immune ship has sustained`() {
        val immune = sure(Dreadnought to 2).copy(upgraded = setOf(Dreadnought))
        show(immune, immune)
        rollBoth()
        repeat(2) { takeAsSuggested() }
        gone("Direct Hit still possible")
    }

    @Test
    fun `Direct Hit in two taps, before the other side has answered`() {
        show(sure(Dreadnought to 2), sure(Dreadnought to 2))
        rollBoth()
        takeAsSuggested()
        compose.tapAsShown("Play a card")
        compose.tapAsShown("Attacker: Dreadnought I #2")
        told("Attacker chooses anew which ships take 1 hit.")
        gone("Back to")
        assertEquals(listOf(ShipState.Whole, ShipState.Lost), states(Side.Attacker))
        assertEquals(Side.Defender, now.plays.single().side)
    }

    @Test
    fun `Direct Hit after the battle was won`() {
        show(sure(Dreadnought to 1), sure(Cruiser to 1))
        rollBoth()
        compose.tapDescribed("Attacker Dreadnought I")
        compose.tapAsShown("Take 1 hit")
        compose.tapAsShown("Take 1 hit")
        compose.onNodeWithText("Attacker wins").assertIsDisplayed()
        compose.tapAsShown("Play a card")
        // The one who won was the last to sustain.
        compose.tapAsShown("Attacker: Dreadnought I")
        assertEquals(Ending.BothGone, now.ending)
        compose.onNodeWithText("Nobody is left").assertIsDisplayed()
        told("Direct Hit: the attacker loses Dreadnought I")
    }

    @Test
    fun `Direct Hit on a ship it cannot destroy is advised against, and can be played`() {
        val immune = sure(Dreadnought to 1).copy(upgraded = setOf(Dreadnought))
        show(sure(Cruiser to 1), immune.copy(bonus = -10))
        rollBoth()
        takeAsSuggested()
        compose.tapAsShown("Play a card")
        compose.tapAsShown("Defender: Dreadnought II")
        told("Direct Hit cannot destroy the defender's Dreadnought II.")
        assertEquals(0, now.plays.size)
        compose.tapAsShown("Anyway")
        assertEquals(1, now.plays.size)
    }

    @Test
    fun `a second tap on the same row plays nothing`() {
        show(sure(Cruiser to 2), hopeless(Cruiser to 3))
        compose.tapAsShown("Play a card")
        compose.onNodeWithContentDescription("On the attacker's rolls: +1").performTouchInput {
            click()
            click()
        }
        assertEquals(1, now.plays.size)
        told("+1 on the attacker's rolls in round 1.")
        gone("Played by")
    }

    @Test
    fun `cancelled hits need no ships, and cancelled later they give ships back`() {
        show(sure(Cruiser to 2), hopeless(Cruiser to 3))
        rollBoth()
        takeAsSuggested()
        compose.onNodeWithText("Round 2").assertIsDisplayed()
        compose.tapAsShown("Play a card")
        compose.onNode(hasText("Defender") and isSelectable() and hasAnyAncestor(isDialog())).performClick()
        compose.tapDescribedAsShown("Cancel hits of round 1 on the defender: 1")
        told("1 hit on the defender cancelled. Back to round 1. Defender chooses anew which ships take 1 hit.")
        told("1 cancelled")
        compose.tapAsShown("Play a card")
        compose.tapDescribedAsShown("Cancel hits on the defender: 1")
        assertEquals(List(3) { ShipState.Whole }, states(Side.Defender))
        assertEquals(2, now.round)
    }

    @Test
    fun `hits added once a round is over are owed in the next, and its dice do not count them`() {
        show(sure(Cruiser to 1), hopeless(Cruiser to 4))
        rollBoth()
        takeAsSuggested()
        compose.tapAsShown("Play a card")
        compose.onNode(hasText("Attacker") and isSelectable() and hasAnyAncestor(isDialog())).performClick()
        compose.tapDescribed("Add hits on the defender: 1")
        compose.onNodeWithText("Round 2").assertIsDisplayed()
        told("1 hit more on the defender.")
        told("Defender: 1 hit to take")
        gone("Back to")
        gone("1 added")
    }

    @Test
    fun `hits for other ships first can go to a fighter anyway`() {
        show(hopeless(Cruiser to 1), hopeless(Cruiser to 1, Fighter to 2).copy(bonus = 0))
        compose.tapAsShown("Play a card")
        compose.onNodeWithText("Added hits are for other ships than fighters").performScrollTo().performClick()
        compose.tapDescribed("Add hits on the defender: 1")
        told("Defender: 1 hit to take, on other ships than fighters")
        compose.tapDescribed("Defender Fighter I #1")
        told("These hits are for other ships than fighters first.")
        compose.tapAsShown("Take 1 hit anyway")
        assertEquals(1, states(Side.Defender).count { it == ShipState.Lost })
    }

    /** The attacker's first die misses, and hits when it is rolled again. */
    private fun showAMiss() {
        val one = Party(counts = mapOf(Cruiser to 1, Dreadnought to 1))
        val against = hopeless(Dreadnought to 1)
        val seed = (0L..5_000L).first { seed ->
            val closed = Matchup(attacker = one, defender = against).fight(CATALOG, seed)!!.roll().roll()
            val again = closed.playing(Side.Attacker, Play.Reroll(Side.Attacker, setOf(0)))
            closed.round == 2 && closed.perform(again).step is FightStep.TakeHits
        }
        show(one, against, seed)
    }

    private fun chooseTheFirstDie() {
        compose.tapAsShown("Play a card")
        compose.onNodeWithContentDescription("Attacker Dreadnought die 1", substring = true).performScrollTo()
            .performClick()
    }

    @Test
    fun `a die rolled again after a round without a hit tumbles, and brings the round back`() {
        showAMiss()
        rollBoth()
        compose.onNodeWithText("Round 2").assertIsDisplayed()
        chooseTheFirstDie()
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        compose.tapAsShown("Roll 1 of the attacker's dice again")
        compose.mainClock.advanceTimeBy(400)
        compose.onNodeWithText("Show all").assertIsDisplayed()
        gone("to take")
        gone("Back to")

        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        compose.onNodeWithText("Round 1").assertIsDisplayed()
        told("Attacker rolls 1 die again. Back to round 1. Defender has 1 hit to take.")
    }

    @Test
    fun `in fast mode a die rolled again shows its result at once`() {
        showAMiss()
        compose.tapAsShown("Fast")
        compose.tapAsShown("Fight round 1")
        chooseTheFirstDie()
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        compose.tapAsShown("Roll 1 of the attacker's dice again")
        repeat(4) { compose.mainClock.advanceTimeByFrame() }
        told("Back to round 1. Defender has 1 hit to take.")
        compose.onNodeWithContentDescription("Attacker: 1 hit in round 1").assertIsDisplayed()
    }

    @Test
    fun `a card played while dice tumble shows them first`() {
        show(sure(Cruiser to 2), hopeless(Cruiser to 3))
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        compose.tapAsShown("Attacker rolls 2 dice")
        compose.mainClock.advanceTimeBy(500)
        compose.tapAsShown("Play a card")
        compose.mainClock.autoAdvance = true
        compose.onNodeWithContentDescription("Attacker Cruiser die 2", substring = true).assertExists()
        gone("Show all")
    }

    @Test
    fun `the hits of a card's dice count for nothing until played, and it says where`() {
        show(sure(Cruiser to 2), hopeless(Cruiser to 3))
        course = checkNotNull(course).act(now.playing(Side.Attacker, Play.FreeRoll(Side.Attacker, 2, hitsOn = 1)))
        told("The hits count for nothing until played: Play a card.")
    }

    private fun side(name: String) = compose.onNode(hasText(name) and isSelectable() and hasAnyAncestor(isDialog()))

    @Test
    fun `who plays the card stays as set while the same step is due, and in sight`() {
        show(sure(Cruiser to 2), hopeless(Cruiser to 3))
        compose.tapAsShown("Play a card")
        side("Attacker").assertIsSelected()
        side("Defender").performClick()
        compose.tapDescribed("Add hits on the attacker: 1")
        compose.tapAsShown("Play a card")
        side("Attacker").performClick()
        compose.onNodeWithContentDescription("Close").performClick()
        compose.tapAsShown("Play a card")
        side("Attacker").assertIsSelected()
        compose.onNodeWithText("The battle ends as a draw").performScrollTo()
        side("Attacker").assertIsDisplayed()
    }
}
