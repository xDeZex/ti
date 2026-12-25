package orrery.app.ui.combat

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import orrery.app.PHONE
import orrery.app.StillTheme
import orrery.app.TABLET
import orrery.app.assertNoBrass
import orrery.app.described
import orrery.app.fightToTheEnd
import orrery.app.fromMore
import orrery.app.tapAsShown
import orrery.app.tapDescribed
import orrery.catalog.UnitType
import orrery.combat.Ending
import orrery.combat.Fight
import orrery.combat.FightStep
import orrery.combat.Matchup
import orrery.combat.Party
import orrery.combat.Play
import orrery.combat.Rollers
import orrery.combat.ShipState
import orrery.combat.Side
import orrery.combat.fight
import orrery.combat.standing
import orrery.testkit.CATALOG

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class FightScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val fleets = Matchup(
        attacker = Party(counts = mapOf(UnitType.Dreadnought to 2, UnitType.Cruiser to 2)),
        defender = Party(counts = mapOf(UnitType.Cruiser to 3)),
    )

    private lateinit var fight: Fight
    private var course by mutableStateOf<Course?>(null)
    private var done = false

    /** The battle of the first seed that is as [wanted]. */
    private fun show(matchup: Matchup = fleets, wanted: (Fight) -> Boolean = { true }) {
        fight = (0L..5_000L).firstNotNullOf { matchup.fight(CATALOG, it)?.takeIf(wanted) }
        course = Course(fight)
        compose.setContent {
            StillTheme {
                FightScreen(CATALOG, checkNotNull(course), {
                    course = it
                }, seed = { 99 }, onDone = { done = true }, onBack = {})
            }
        }
    }

    private val now get() = compose.runOnIdle { checkNotNull(course).now }

    private fun Fight.rolled() = roll().roll()

    /** With every hit taken as suggested. */
    private fun Fight.foughtOut(): Fight = generateSequence(this) {
        if (it.step is FightStep.Roll) it.roll() else it.take(it.suggestion())
    }.first { it.ending != null }

    private fun gone(text: String) = compose.onAllNodesWithText(text, substring = true).assertCountEquals(0)

    private fun announce(who: String) = compose.onNode(hasText(who) and isSelectable()).performScrollTo().performClick()

    /** Once everything has come to rest. */
    private fun stopClock() {
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
    }

    /** Lets [millis] go by. */
    private fun after(millis: Long) = compose.mainClock.advanceTimeBy(millis)

    private fun ship(name: String) = compose.described(name)

    private fun becomes(state: String) = SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, state)

    /** What TalkBack says a double tap does. */
    private fun nextTap(act: String) = SemanticsMatcher("a tap will $act") {
        it.config.getOrNull(SemanticsActions.OnClick)?.label == act
    }

    private fun Fight.states(type: UnitType) = attacker.first { it.card.type == type }.ships.map { it.state }

    @Test
    fun `nothing is chosen for the owner, who may lose a cruiser rather than sustain`() {
        show { it.rolled().step == FightStep.TakeHits(Side.Attacker, 2) }
        compose.tapAsShown("Attacker rolls 4 dice")
        compose.tapAsShown("Defender rolls 3 dice")

        compose.onNodeWithText("Attacker: 2 hits to take").assertIsDisplayed()
        compose.onNodeWithText("Take 2 hits").assertIsNotEnabled()
        ship("Attacker Dreadnought I #1").assert(becomes("whole"))
        compose.tapDescribed("Attacker Dreadnought I #2")
        compose.onNodeWithText("Attacker: 1 hit to take").assertIsDisplayed()
        compose.onNodeWithText("Take 2 hits").assertIsNotEnabled()
        compose.tapDescribed("Attacker Cruiser I #1")
        ship("Attacker Cruiser I #1").assert(becomes("destroyed, takes 1 hit"))
        ship("Attacker Cruiser I #2").assertIsNotEnabled()
        compose.tapAsShown("Take 2 hits")

        assertEquals(listOf(ShipState.Whole, ShipState.Damaged), now.states(UnitType.Dreadnought))
        assertEquals(listOf(ShipState.Lost, ShipState.Whole), now.states(UnitType.Cruiser))
    }

    @Test
    fun `a ship stays, sustains, is lost for both hits or for one, and stays again`() {
        show { it.rolled().step == FightStep.TakeHits(Side.Attacker, 2) }
        course = Course(fight.rolled())
        val name = "Attacker Dreadnought I #1"
        for ((state, left) in listOf(
            "sustains, takes 1 hit" to "1 hit to take",
            "sustains and is destroyed, takes 2 hits" to "all hits placed. Tap a chosen ship to free it",
            "destroyed without sustaining, takes 1 hit" to "1 hit to take",
            "whole" to "2 hits to take",
        )) {
            compose.tapDescribed(name)
            ship(name).assert(becomes(state))
            compose.onNodeWithText("Attacker: $left").assertIsDisplayed()
        }
        // With one hit left it cannot take two.
        compose.tapDescribed("Attacker Cruiser I #1")
        compose.tapDescribed(name)
        ship(name).assert(nextTap("destroy it without sustaining"))
        compose.tapDescribed(name)
        ship(name).assert(becomes("destroyed without sustaining, takes 1 hit"))
    }

    @Test
    fun `a ship that could sustain is given up for one hit`() {
        show { it.rolled().step == FightStep.TakeHits(Side.Attacker, 1) }
        course = Course(fight.rolled())
        repeat(2) { compose.tapDescribed("Attacker Dreadnought I #1") }
        compose.tapAsShown("Take 1 hit")
        assertEquals(listOf(ShipState.Lost, ShipState.Whole), now.states(UnitType.Dreadnought))
    }

    @Test
    fun `the last ship may be given up though hits are left over`() {
        val one = Party(counts = mapOf(UnitType.Dreadnought to 1))
        show(Matchup(attacker = one, defender = Party(counts = mapOf(UnitType.Cruiser to 6)))) {
            it.rolled().step == FightStep.TakeHits(Side.Attacker, 2)
        }
        course = Course(fight.rolled())
        compose.tapDescribed("Attacker Dreadnought I")
        compose.onNodeWithText("Attacker: every ship lost, 1 hit left over").assertIsDisplayed()
        compose.onNodeWithText("Take 2 hits").assertIsEnabled()
    }

    @Test
    fun `a damaged ship is lost with one hit`() {
        show { it.rolled().step == FightStep.TakeHits(Side.Attacker, 1) }
        val hurt = fight.attacker.map { squad ->
            squad.copy(ships = squad.ships.map { it.copy(state = ShipState.Damaged) })
        }
        course = Course(fight.copy(attacker = hurt).rolled())
        ship("Attacker Dreadnought I #1").assert(becomes("damaged")).performClick()
            .assert(becomes("destroyed, takes 1 hit"))
        compose.onNodeWithText("Take 1 hit").assertIsEnabled()
    }

    @Test
    fun `a suggestion is made when asked for, and waits to be taken`() {
        show { it.rolled().step == FightStep.TakeHits(Side.Attacker, 2) }
        course = Course(fight.rolled())
        compose.tapAsShown("Suggest")
        ship("Attacker Dreadnought I #1").assert(becomes("sustains, takes 1 hit"))
        assertEquals(fight.rolled(), now)
        compose.tapAsShown("Take 2 hits")
        assertEquals(listOf(ShipState.Damaged, ShipState.Damaged), now.states(UnitType.Dreadnought))
    }

    @Test
    fun `hits that take all there is are placed already`() {
        val one = Party(counts = mapOf(UnitType.Cruiser to 1))
        show(Matchup(attacker = one, defender = one)) { it.rolled().step == FightStep.TakeHits(Side.Attacker, 1) }
        course = Course(fight.rolled())
        gone("Suggest")
        ship("Attacker Cruiser I").assert(becomes("destroyed, takes 1 hit"))
        assertEquals(fight.rolled(), now)
        compose.onNodeWithText("Take 1 hit").assertIsEnabled()
    }

    @Test
    fun `a single hit goes with the finger from one ship to another`() {
        show { it.rolled().step == FightStep.TakeHits(Side.Attacker, 1) }
        compose.tapAsShown("Attacker rolls 4 dice")
        compose.tapAsShown("Defender rolls 3 dice")
        compose.tapDescribed("Attacker Cruiser I #1")
        compose.tapDescribed("Attacker Cruiser I #2")
        ship("Attacker Cruiser I #1").assert(becomes("whole"))
        ship("Attacker Cruiser I #2").assert(becomes("destroyed, takes 1 hit"))
        compose.onNodeWithText("Attacker: all hits placed").assertIsDisplayed()
    }

    @Test
    fun `while the dice tumble there is no brass, and a tap shows them all`() {
        show()
        stopClock()
        compose.tapAsShown("Attacker rolls 4 dice")
        after(400)
        compose.assertNoBrass()
        gone("Defender rolls")

        compose.tapAsShown("Show all")
        after(400)
        compose.onNodeWithText("Defender rolls 3 dice").assertIsDisplayed()
    }

    @Test
    fun `nothing gives away that nobody hits before the dice lie, and then they stay for the next round`() {
        show { it.rolled().round == 2 }
        compose.tapAsShown("Attacker rolls 4 dice")
        stopClock()
        compose.tapAsShown("Defender rolls 3 dice")
        after(400)
        assertEquals(2, checkNotNull(course).now.round)
        compose.onNodeWithText("Round 1").assertIsDisplayed()
        gone("Round 2")
        gone("from round")
        compose.assertNoBrass()

        compose.mainClock.autoAdvance = true
        compose.onNodeWithText("Round 2").assertIsDisplayed()
        compose.onAllNodesWithText("from round 1").assertCountEquals(2)
        compose.onNodeWithContentDescription("No hits", substring = true).assertExists()
        compose.tapAsShown("Attacker rolls 4 dice")
        gone("from round")
    }

    @Test
    fun `nothing gives away the end before the dice lie`() {
        show { it.announce(Side.Defender).rolled().ending == Ending.Retreated(Side.Defender) }
        announce("Defender")
        compose.tapAsShown("Attacker rolls 4 dice")
        compose.onNodeWithText("Defender retreats after this round").assertIsDisplayed()
        gone("Retreat after this round")
        stopClock()
        compose.tapAsShown("Defender rolls 3 dice")
        after(400)
        gone("Done")
        compose.onNodeWithText("Round 1").assertIsDisplayed()

        compose.mainClock.autoAdvance = true
        compose.onNodeWithText("Defender retreats").assertIsDisplayed()
        compose.tapAsShown("Done")
        assertEquals(true, done)
    }

    @Test
    fun `whoever retreats can be changed until the roll`() {
        show()
        announce("Defender")
        assertEquals(Side.Defender, now.retreating)
        announce("Attacker")
        assertEquals(Side.Attacker, now.retreating)
        announce("Nobody")
        assertEquals(null, now.retreating)
    }

    @Test
    fun `holding the button shakes the dice, and letting go rolls them`() {
        show { it.rolled().round == 2 }
        val button = compose.onNode(hasText("Attacker rolls 4 dice"))
        button.performTouchInput { down(center) }
        assertEquals(fight, now)
        button.performTouchInput { up() }
        assertEquals(fight.roll(), now)
        compose.tapAsShown("Defender rolls 3 dice")

        // The dice of round 1 are taken up again, and lie nowhere until these are thrown.
        stopClock()
        compose.onNode(hasText("Attacker rolls 4 dice")).performTouchInput { down(center) }
        after(300)
        gone("from round")
        compose.onNodeWithContentDescription("To roll", substring = true).assertExists()
        compose.onNode(hasText("Attacker rolls 4 dice")).performTouchInput { up() }
        compose.mainClock.autoAdvance = true
        assertEquals(fight.rolled().roll(), now)
    }

    @Test
    fun `a ship that takes a hit and goes is called destroyed, not a hit lost`() {
        show { it.rolled().step == FightStep.TakeHits(Side.Attacker, 2) }
        compose.tapAsShown("Attacker rolls 4 dice")
        compose.tapAsShown("Defender rolls 3 dice")
        compose.tapDescribed("Attacker Cruiser I #1")
        compose.onNodeWithText("destroyed", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("lost", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun `fast shows the hits of a round and no dice`() {
        show { it.rolled().step is FightStep.TakeHits }
        compose.tapAsShown("Fast")
        compose.onNodeWithContentDescription("Attacker: not rolled yet").assertIsDisplayed()
        compose.tapAsShown("Fight round 1")

        assertEquals(fight.rolled(), now)
        val hits = checkNotNull(now.salvo(Side.Attacker)).hits
        compose.onNodeWithContentDescription("Attacker: $hits hit", substring = true).assertIsDisplayed()
        compose.onAllNodesWithContentDescription("Cruiser: ", substring = true).assertCountEquals(0)
        // Nobody loses a ship without saying which, in Fast either.
        compose.onNode(hasText("Take ", substring = true) and hasClickAction()).assertIsNotEnabled()
    }

    @Test
    fun `to the end, and again with other dice`() {
        show { it.foughtOut().ending == Ending.Won(Side.Attacker) }
        compose.tapAsShown("Fast")
        compose.fightToTheEnd()
        compose.onNodeWithText("Attacker wins").assertIsDisplayed()
        compose.onNodeWithText("Attacker keeps", substring = true).assertIsDisplayed()

        compose.tapAsShown("Fight again")
        assertEquals(fight.copy(seed = 99), now)
        compose.fromMore("Step back")
        compose.onNodeWithText("Attacker wins").assertIsDisplayed()
    }

    @Test
    fun `a step back leads to the same roll again, and the older dice lie still`() {
        show { it.rolled().round == 2 }
        compose.tapAsShown("Attacker rolls 4 dice")
        compose.tapAsShown("Defender rolls 3 dice")
        compose.tapAsShown("Attacker rolls 4 dice")
        val rolled = now

        stopClock()
        compose.onNodeWithContentDescription("More").performClick()
        after(500)
        compose.tapAsShown("Step back")
        after(500)
        compose.onAllNodesWithText("from round 1").assertCountEquals(2)
        compose.onNodeWithText("Attacker rolls 4 dice").assertIsDisplayed()

        compose.mainClock.autoAdvance = true
        compose.tapAsShown("Attacker rolls 4 dice")
        assertEquals(rolled, now)
    }

    @Test
    fun `start over is a new battle, and can be taken back`() {
        show()
        compose.tapAsShown("Attacker rolls 4 dice")
        val before = now
        compose.fromMore("Start over")
        assertEquals(1, now.round)
        assertNotEquals(before, now)
        compose.fromMore("Step back")
        assertEquals(before, now)
    }

    @Test
    fun `a barrage is rolled before the round`() {
        val attacker = Party(counts = mapOf(UnitType.Destroyer to 1))
        show(Matchup(attacker = attacker, defender = Party(counts = mapOf(UnitType.Cruiser to 1))))
        compose.tapAsShown("Attacker rolls 2 barrage dice")
        assertEquals(1, now.salvos.size)
        compose.tapAsShown("Attacker rolls 1 die")
        compose.onNodeWithText("Defender rolls 1 die").assertExists()
    }

    @Test
    fun `a round at once stops after its barrage, where a retreat can still be announced`() {
        val fleet = Party(counts = mapOf(UnitType.Destroyer to 2, UnitType.Fighter to 1))
        show(Matchup(attacker = fleet, defender = fleet))
        course = checkNotNull(course).copy(fast = true)
        gone("Retreat")
        compose.tapAsShown("Roll the barrage")
        assertEquals(2, now.salvos.size)
        announce("Defender")
        assertEquals(Side.Defender, now.retreating)
        compose.tapAsShown("Fight round 1")
        assertEquals(4, now.salvos.size)
    }

    @Test
    fun `the way to a retreat is beside the button, and says who leaves`() {
        val fleet = Party(
            counts = mapOf(UnitType.Dreadnought to 1, UnitType.Cruiser to 2, UnitType.Fighter to 2),
            bonus = -3,
        )
        show(Matchup(attacker = fleet, defender = fleet))
        compose.onNodeWithText("Retreat after this round").assertIsNotDisplayed()
        compose.tapAsShown("Retreat")
        compose.onNodeWithText("Retreat after this round").assertIsDisplayed()
        assertEquals(null, now.retreating)
        compose.onNode(hasText("Defender") and isSelectable()).assertIsDisplayed().performClick()
        compose.onNodeWithText("Defender retreats after this round").assertIsDisplayed()
        // Not once the dice of the round have begun to fall.
        compose.onNode(hasText("Attacker rolls", substring = true)).performClick()
        compose.onNodeWithText("Retreat").assertDoesNotExist()
        compose.onNodeWithText("Defender retreats after this round").assertIsDisplayed()
    }

    @Test
    fun `a kind of which one ship has another die, or hits with less, says all its dice`() {
        show()
        val ship = fight.standing(Side.Defender).first().id
        course = checkNotNull(course).act(fight.playing(Side.Defender, Play.ExtraDie(Side.Defender, ship)))
        compose.onNodeWithText("4 dice 7+").assertExists()
        course = checkNotNull(course).act(
            now.playing(
                Side.Defender,
                Play.Bonus(Side.Defender, 1, wholeBattle = false, ships = Rollers.One(ship)),
            ),
        )
        compose.onNodeWithText("2 dice 6+, 2 dice 7+").assertExists()
    }

    @Test
    fun `the result of few dice and of many is read out, though many close`() {
        listOf(3 to 3, 9 to 14).forEach { (few, many) ->
            val matchup = Matchup(
                attacker = Party(counts = mapOf(UnitType.Cruiser to few)),
                defender = Party(counts = mapOf(UnitType.Fighter to many), bonus = 3),
            )
            fight = (0L..5_000L).firstNotNullOf { seed ->
                matchup.fight(CATALOG, seed)?.takeIf {
                    (it.rolled().step as? FightStep.TakeHits)?.side == Side.Attacker
                }
            }
            if (course == null) show(matchup) { it == fight } else course = Course(fight)
            compose.tapAsShown("Attacker rolls $few dice")
            compose.tapAsShown("Defender rolls $many dice")
            val hits = hitsText(now.salvos.last().hits)
            val read = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion), true)
                .fetchSemanticsNodes().flatMap { it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() }
            assertEquals(1, read.count { hits in it }, "$hits, read out: $read")
        }
    }

    @Test
    fun `a stop after some rounds is for the odds only`() {
        show(fleets.copy(rounds = 2, attacker = Party(counts = mapOf(UnitType.Cruiser to 1, UnitType.Pds to 1))))
        compose.onNodeWithText("The battle goes on after round 2: to stop there is for the odds only.").assertExists()
    }

    @Test
    @Config(qualifiers = TABLET)
    fun `a tablet has the dice of both sides open`() {
        show()
        compose.onNodeWithContentDescription(
            "To roll: 2 Dreadnought 5+, 2 Cruiser 7+",
            substring = true,
        ).assertIsDisplayed()
        compose.onNodeWithContentDescription("To roll: 3 Cruiser 7+", substring = true).assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = TABLET)
    fun `on a tablet on its side the ships are in sight while hits are placed`() {
        val many = mapOf(UnitType.Cruiser to 3, UnitType.Fighter to 3)
        show(Matchup(attacker = Party(counts = many), defender = Party(counts = many))) {
            (it.rolled().step as? FightStep.TakeHits)?.side == Side.Attacker
        }
        compose.tapAsShown("Attacker rolls 6 dice")
        compose.tapAsShown("Defender rolls 6 dice")

        ship("Attacker Cruiser I #1").assertIsDisplayed()
        ship("Attacker Fighter I #1").assertIsDisplayed()
    }
}
