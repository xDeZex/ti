package orrery.app.ui.combat

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import kotlin.test.assertEquals
import kotlin.test.assertNull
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
import orrery.app.fromMore
import orrery.app.tap
import orrery.app.tapAsShown
import orrery.app.tapDescribed
import orrery.app.tapDescribedAsShown
import orrery.catalog.CombatModifierId
import orrery.catalog.FactionId
import orrery.catalog.UnitType
import orrery.catalog.UnitType.Cruiser
import orrery.catalog.UnitType.Dreadnought
import orrery.catalog.UnitType.Fighter
import orrery.catalog.UnitType.Flagship
import orrery.combat.Ending
import orrery.combat.Fight
import orrery.combat.FightStep
import orrery.combat.Matchup
import orrery.combat.Party
import orrery.combat.Play
import orrery.combat.ShipState
import orrery.combat.Side
import orrery.combat.fight
import orrery.testkit.CATALOG

/** What a card can do to one die, to ships and to the battle itself, and the cards that were played. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class ByHandTest {
    @get:Rule
    val compose = createComposeRule()

    private var course by mutableStateOf<Course?>(null)

    private val now get() = compose.runOnIdle { checkNotNull(course).now }

    private fun party(vararg ships: Pair<UnitType, Int>, faction: String? = null, bonus: Int = 0) =
        Party(counts = mapOf(*ships), faction = faction?.let(::FactionId), bonus = bonus)

    private fun show(attacker: Party, defender: Party, wanted: (Fight) -> Boolean = { true }) {
        val matchup = Matchup(attacker = attacker, defender = defender)
        course = Course((0L..5_000L).firstNotNullOf { seed -> matchup.fight(CATALOG, seed)?.takeIf(wanted) })
        compose.setContent {
            StillTheme {
                FightScreen(CATALOG, checkNotNull(course), {
                    course = it
                }, seed = { 99 }, onDone = {}, onBack = {})
            }
        }
    }

    private fun told(text: String) = compose.onNodeWithText(text).assertIsDisplayed()

    private fun gone(text: String) = compose.onAllNodesWithText(text, substring = true).assertCountEquals(0)

    private fun ships(side: Side) = now.squads(side).flatMap { it.ships }.map { it.state }

    private fun card() = compose.tapAsShown("Play a card")

    /** In the sheet, since the ships behind it can have the same name. */
    private fun choose(vararg names: String) = names.forEach {
        compose.onNode(hasContentDescription(it, substring = true) and hasAnyAncestor(isDialog())).performScrollTo()
            .performClick()
    }

    private fun assertRules() {
        compose.assertScreenRules()
        compose.assertIconsLabelled()
        compose.assertBrassStandsStill()
    }

    private val even = party(Cruiser to 2)

    @Test
    fun `an amount goes on one die alone`() {
        show(even, party(Cruiser to 2)) { it.roll().salvos.single().dice.map { die -> die.face } == listOf(6, 3) }
        compose.tapAsShown("Attacker rolls 2 dice")
        card()
        choose("Attacker Cruiser die 1")
        // What can be done with it does not hide it.
        compose.onNodeWithContentDescription("Attacker Cruiser die 1", substring = true).assertIsDisplayed()
        assertRules()
        compose.tapDescribedAsShown("On this die: +1")
        told("+1 on one die of the attacker.")
        assertEquals(1, now.salvos.single().hits)
        compose.onNodeWithContentDescription("Cruiser: 6 +1, 3. 1 hit", substring = true).assertIsDisplayed()
        gone("Show all")
        card()
        compose.onNodeWithContentDescription("Attacker Cruiser die 1: 6 +1, hit").assertExists()
        choose("Attacker Cruiser die 1", "Attacker Cruiser die 2")
        // What is put on one die cannot be put on two.
        gone("On this die")
        compose.onNodeWithText("Roll 2 of the attacker's dice again").assertIsDisplayed()
    }

    @Test
    fun `one die more, before the roll and after it`() {
        show(even, party(Cruiser to 2))
        card()
        choose("Attacker Cruiser I #2")
        assertRules()
        compose.tapAsShown("One die more")
        told("One die more for Cruiser I #2.")
        compose.tapAsShown("Attacker rolls 3 dice")
        card()
        choose("Attacker Cruiser I #1")
        compose.tapAsShown("One die more")
        assertEquals(4, now.salvos.single().dice.size)
    }

    @Test
    fun `ships are damaged, repaired, destroyed and removed, several at once`() {
        show(party(Dreadnought to 3), party(Cruiser to 2))
        card()
        choose("Attacker Dreadnought I #1", "Attacker Dreadnought I #3")
        compose.onNodeWithText("2 ships of the attacker").assertIsDisplayed()
        listOf("Repair", "One die more").forEach { compose.onNodeWithText(it).assertIsNotEnabled() }
        compose.tapAsShown("Damage")
        told("Dreadnought I #1, Dreadnought I #3 of the attacker damaged.")
        assertEquals(listOf(ShipState.Damaged, ShipState.Whole, ShipState.Damaged), ships(Side.Attacker))
        card()
        choose("Attacker Dreadnought I #3")
        compose.tapAsShown("Repair")
        assertEquals(listOf(ShipState.Damaged, ShipState.Whole, ShipState.Whole), ships(Side.Attacker))
        card()
        choose("Attacker Dreadnought I #1")
        // Ships of one side at a time.
        choose("Defender Cruiser I #1")
        compose.onNodeWithText("1 ship of the defender").assertIsDisplayed()
        compose.tapAsShown("Destroy")
        assertEquals(listOf(ShipState.Lost, ShipState.Whole), ships(Side.Defender))
        card()
        choose("Attacker Dreadnought I #1", "Attacker Dreadnought I #2")
        compose.tapAsShown("Remove")
        told("Dreadnought I #1, Dreadnought I #2 of the attacker removed.")
        assertEquals(listOf(ShipState.Whole), ships(Side.Attacker))
    }

    @Test
    fun `ships join whoever plays the card`() {
        show(even, party(Cruiser to 2))
        card()
        compose.tapDescribed("How many plus 1")
        compose.tapDescribed("Add 2 Fighter I to the attacker")
        told("2 Fighter I more for the attacker.")
        assertEquals(4, ships(Side.Attacker).size)
        compose.onNodeWithText("Attacker rolls 4 dice").assertIsDisplayed()
    }

    @Test
    fun `a side that has to retreat, and one that cannot but says so anyway`() {
        show(even, party(Cruiser to 2))
        card()
        compose.tap("Defender has to retreat after round 1")
        assertEquals(Side.Defender, now.retreating)
        card()
        compose.tap("The defender cannot retreat")
        told("The defender cannot retreat.")
        assertNull(now.retreating)

        fun announce() = compose.onNode(hasText("Defender") and isSelectable()).performScrollTo().performClick()
        announce()
        assertNull(now.retreating)
        compose.onNodeWithText("This retreat was stopped for the round.").assertIsDisplayed()
        assertRules()
        compose.tap("Cancel")
        gone("This retreat was stopped")
        announce()
        compose.tap("Anyway")
        assertEquals(Side.Defender, now.retreating)
        gone("This retreat was stopped")
    }

    @Test
    fun `a battle that is called off can be stepped back into`() {
        show(even, party(Cruiser to 2))
        card()
        compose.tap("The battle ends as a draw")
        assertEquals(Ending.Draw, now.ending)
        told("A draw")
        gone("Play a card")
        compose.fromMore("Step back")
        compose.onNodeWithText("Play a card").assertIsDisplayed()
    }

    @Test
    fun `a bonus for ships of one kind`() {
        show(party(Cruiser to 1, Fighter to 2, bonus = -3), party(Cruiser to 2, bonus = -3))
        card()
        compose.onNode(hasText("Fighter") and isSelectable()).performScrollTo().performClick()
        compose.tapDescribed("On the attacker's fighter rolls: +2")
        told("+2 on the attacker's fighter rolls in round 1.")
        compose.onNodeWithContentDescription("To roll: 1 Cruiser 10+, 2 Fighter 10+", substring = true).assertExists()
    }

    @Test
    fun `a bonus that lasts`() {
        show(party(Cruiser to 2, bonus = -3), party(Cruiser to 2, bonus = -3)) { it.rollAll().round == 2 }
        card()
        compose.tap("In every later round too")
        compose.tapDescribed("On the attacker's rolls: +1")
        told("+1 on the attacker's rolls in every round from now on.")
        compose.tapAsShown("Attacker rolls 2 dice")
        gone("from now on")
        val later = generateSequence(now) { if (it.step is FightStep.Roll) it.roll() else it.take(it.suggestion()) }
            .first { it.round == 2 || it.ending != null }
        assertEquals(2, later.round)
        assertEquals(listOf(9), later.toRoll(Side.Attacker).map { it.needs }.distinct())
    }

    @Test
    fun `a ship that was repaired sustains no second time in the round, but can anyway`() {
        // The defender has yet to answer, so the round goes on.
        show(party(Dreadnought to 2, bonus = 10), party(Cruiser to 3)) {
            it.roll().roll().step == FightStep.TakeHits(Side.Attacker, 1)
        }
        compose.tapAsShown("Attacker rolls 2 dice")
        compose.tapAsShown("Defender rolls 3 dice")
        compose.tapAsShown("Suggest")
        compose.tapAsShown("Take 1 hit")
        card()
        choose("Attacker Dreadnought I #1")
        compose.tapAsShown("Repair")
        card()
        compose.onNode(hasText("Defender") and isSelectable() and hasAnyAncestor(isDialog())).performClick()
        compose.tapDescribed("Add hits on the attacker: 1")
        // First that it is lost, then what a rule speaks against.
        repeat(2) { compose.tapDescribed("Attacker Dreadnought I #1") }
        told("Attacker: A ship sustains only once in a round.")
        assertRules()
        compose.tapAsShown("Take 1 hit anyway")
        assertEquals(listOf(ShipState.Damaged, ShipState.Whole), ships(Side.Attacker))
    }

    @Test
    fun `one of several damaged ships is repaired, as its owner says`() {
        val armour = party(Dreadnought to 4, bonus = -10).copy(
            modifiers = setOf(CombatModifierId("da")),
            damaged = mapOf(Dreadnought to 3),
        )
        show(armour, party(Cruiser to 1, bonus = -3)) { it.roll().roll().salvos.last().hits == 0 }
        compose.tapAsShown("Attacker rolls 4 dice")
        compose.tapAsShown("Defender rolls 1 die")
        told("Attacker: 1 ship to repair")
        compose.onNodeWithText("Repair 1 ship").assertIsNotEnabled()
        // Where one is asked for, the second takes the place of the first.
        listOf(1, 2).forEach { compose.tapDescribed("Attacker Dreadnought I #$it") }
        assertRules()
        compose.tapAsShown("Repair 1 ship")
        told("Attacker repairs Dreadnought I #2.")
        assertEquals(2, now.round)
        assertEquals(ShipState.Whole, ships(Side.Attacker)[1])
        assertEquals(2, ships(Side.Attacker).count { it == ShipState.Damaged })
    }

    @Test
    fun `hits that a flagship aims at other ships than fighters`() {
        show(party(Flagship to 1, faction = "l1z1x", bonus = 10), party(Cruiser to 2, Fighter to 2, bonus = -10))
        compose.tapAsShown("Attacker rolls 2 dice")
        compose.tapAsShown("Defender rolls 4 dice")
        told("Defender: 2 hits to take, on other ships than fighters")
        listOf(1, 2).forEach { compose.tapDescribed("Defender Fighter I #$it") }
        told("Defender: These hits are for other ships than fighters first.")
        compose.onNodeWithText("Take 2 hits anyway").assertIsDisplayed()
        listOf(1, 2).forEach { compose.tapDescribed("Defender Fighter I #$it") }
        listOf(1, 2).forEach { compose.tapDescribed("Defender Cruiser I #$it") }
        compose.tapAsShown("Take 2 hits")
        assertEquals(2, ships(Side.Defender).count { it == ShipState.Lost })
    }

    @Test
    fun `a card gets its name afterwards, and that disturbs nothing on the table`() {
        show(party(Cruiser to 2, bonus = -10), party(Cruiser to 2, bonus = 10))
        card()
        compose.tapDescribedAsShown("On the attacker's rolls: +1")
        compose.tapAsShown("Attacker rolls 2 dice")
        compose.tapAsShown("Defender rolls 2 dice")
        card()
        compose.onNode(hasText("Attacker") and isSelectable() and hasAnyAncestor(isDialog())).performClick()
        compose.tapDescribed("Add hits on the defender: 1")
        compose.tapDescribed("Attacker Cruiser I #1")
        val placed = compose.onAllNodesWithText("destroyed").fetchSemanticsNodes().size

        compose.fromMore("Cards played")
        compose.onNodeWithText("+1 on the attacker's rolls in round 1").assertIsDisplayed()
        assertRules()
        compose.tapAsShown("1 hit more on the defender")
        assertRules()
        compose.onNode(hasSetTextAction()).performTextInput("fighter p")
        compose.tapAsShown("Fighter Prototype")
        assertEquals("Fighter Prototype", now.plays.last().card)
        compose.onNodeWithText("Attacker · Fighter Prototype").assertIsDisplayed()
        compose.onNodeWithText("Attacker · card not named").assertIsDisplayed()

        // Any other name will do.
        compose.tapAsShown("+1 on the attacker's rolls in round 1")
        compose.onNode(hasSetTextAction()).performTextInput(" House rule ")
        compose.tapAsShown("Done")
        assertEquals("House rule", now.plays.first().card)
        compose.tapDescribedAsShown("Close")
        assertEquals(placed, compose.onAllNodesWithText("destroyed").fetchSemanticsNodes().size)
        compose.onNodeWithText("Fighter Prototype: 1 hit more on the defender.", substring = true).assertIsDisplayed()

        compose.fromMore("Step back")
        assertNull(now.plays.first().card)
        assertEquals(2, now.plays.size)
    }

    @Test
    fun `there is no list before a card was played, and Direct Hit names itself`() {
        show(party(Dreadnought to 2, bonus = 10), party(Dreadnought to 2, bonus = -10))
        compose.tapAsShown("Attacker rolls 2 dice")
        compose.tapDescribedAsShown("More")
        gone("Cards played")
        compose.tapAsShown("Step back")
        compose.tapAsShown("Attacker rolls 2 dice")
        compose.tapAsShown("Defender rolls 2 dice")
        compose.tapAsShown("Suggest")
        compose.tapAsShown("Take 2 hits")
        card()
        compose.tapAsShown("Defender: Dreadnought I #1")
        compose.fromMore("Cards played")
        compose.onNodeWithText("Direct Hit: the defender loses Dreadnought I #1").assertIsDisplayed()
        compose.onNodeWithText("Attacker · Direct Hit").assertIsDisplayed()
    }

    @Test
    fun `which card it was is not asked about a play that took the place of the one meant`() {
        show(party(Cruiser to 2), party(Cruiser to 2))
        val played = checkNotNull(course).act(now.playing(Side.Attacker, Play.AddHits(Side.Defender, 1)))
        course = played
        compose.fromMore("Cards played")
        compose.tapAsShown("1 hit more on the defender")
        compose.onNodeWithText("Which card was it?").assertIsDisplayed()

        val before = played.stepBack()
        course = before.act(before.now.playing(Side.Defender, Play.AddHits(Side.Attacker, 1)))
        compose.onNodeWithText("Which card was it?").assertDoesNotExist()
        compose.onNodeWithText("1 hit more on the attacker").assertIsDisplayed()
    }
}
