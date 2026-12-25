package orrery.app.ui.combat

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import orrery.app.PHONE
import orrery.app.StillTheme
import orrery.app.TABLET
import orrery.app.assertScreenRules
import orrery.app.tapAsShown
import orrery.app.tapDescribed
import orrery.catalog.FactionId
import orrery.catalog.RollType
import orrery.catalog.UnitType
import orrery.catalog.UnitType.Dreadnought
import orrery.catalog.UnitType.Infantry
import orrery.catalog.UnitType.Mech
import orrery.catalog.UnitType.Pds
import orrery.catalog.UnitType.WarSun
import orrery.combat.Battlefield
import orrery.combat.Ending
import orrery.combat.Fight
import orrery.combat.FightStep
import orrery.combat.Matchup
import orrery.combat.Party
import orrery.combat.Side
import orrery.combat.fight
import orrery.testkit.CATALOG

/** A battle for a planet: bombardment, space cannon defence, then rounds of ground combat. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class GroundTest {
    @get:Rule
    val compose = createComposeRule()

    private var course by mutableStateOf<Course?>(null)

    private val now get() = compose.runOnIdle { checkNotNull(course).now }

    private fun party(vararg units: Pair<UnitType, Int>, faction: String? = null) =
        Party(faction = faction?.let(::FactionId), counts = mapOf(*units))

    private fun show(attacker: Party, defender: Party, fast: Boolean = false, wanted: (Fight) -> Boolean = { true }) {
        val matchup = Matchup(Battlefield.Ground, attacker, defender)
        val fight = (0L..5_000L).firstNotNullOf { seed -> matchup.fight(CATALOG, seed)?.takeIf(wanted) }
        course = Course(fight).copy(fast = fast)
        compose.setContent {
            StillTheme {
                FightScreen(CATALOG, checkNotNull(course), { course = it }, seed = { 99 }, onDone = {}, onBack = {})
            }
        }
    }

    private fun shown(text: String) = compose.onNodeWithText(text).assertIsDisplayed()

    private fun gone(text: String) = compose.onAllNodesWithText(text, substring = true).assertCountEquals(0)

    private fun rolls(who: String) =
        compose.onNode(hasText("$who rolls", substring = true) and hasClickAction()).performClick()

    @Test
    fun `an invasion goes from bombardment through space cannon defence to combat`() {
        show(party(WarSun to 1, Infantry to 3), party(Infantry to 5, Pds to 1)) {
            it.roll().salvos.single().hits == 1
        }
        shown("Bombardment")
        shown("Before round 1")
        shown("No bombardment")
        gone("Retreat")
        compose.tapAsShown("Attacker rolls 3 dice")
        shown("The attacker's bombardment makes 1 hit.")
        shown("Defender: 1 hit to take")
        compose.assertScreenRules()
        compose.tapDescribed("Defender Infantry I #1")
        compose.tapAsShown("Take 1 hit")

        shown("Defender loses 1 Infantry I to the bombardment.")
        shown("Space cannon")
        compose.tapAsShown("Hold fire")
        shown("Round 1")
        compose.onNodeWithText("Attacker rolls 3 dice").assertIsDisplayed()
        assertEquals(FightStep.Roll(Side.Attacker), now.step)
    }

    @Test
    fun `a bombardment that misses is one until its dice lie`() {
        show(party(Dreadnought to 1, Infantry to 1), party(Infantry to 1)) { it.roll().salvos.single().hits == 0 }
        compose.mainClock.autoAdvance = false
        rolls("Attacker")
        compose.mainClock.advanceTimeBy(100)
        shown("Before round 1")
        gone("Round 1")
        compose.mainClock.autoAdvance = true
        shown("Round 1")
    }

    @Test
    @Config(qualifiers = TABLET)
    fun `a side without a bombardment says so where the dice of both lie open`() {
        show(party(Dreadnought to 1, Infantry to 1), party(Infantry to 1))
        shown("no bombardment")
    }

    @Test
    fun `the attacker may leave the bombardment out, in Fast too`() {
        show(party(Dreadnought to 1, Infantry to 1), party(Infantry to 1), fast = true)
        compose.tapAsShown("No bombardment")
        shown("Round 1")
        assertEquals(FightStep.Roll(Side.Attacker), now.step)
        compose.tapAsShown("Fight round 1")
        assertEquals(listOf(RollType.Combat, RollType.Combat), now.salvos.map { it.roll })
    }

    @Test
    fun `a planetary shield is named as what stops the bombardment`() {
        show(party(Dreadnought to 2, Infantry to 2), party(Infantry to 2, Pds to 1))
        shown("The planetary shield stops the bombardment.")
        shown("Space cannon")
    }

    @Test
    fun `who wins has the planet`() {
        show(party(WarSun to 1, Infantry to 1), party(Infantry to 1, Pds to 1)) { it.roll().due().isNotEmpty() }
        rolls("Attacker")
        compose.onNode(hasText("Take ", substring = true) and hasClickAction()).performClick()
        // Its cannon still fires at who lands.
        compose.tapAsShown("Hold fire")
        assertEquals(Ending.NoCombat(Side.Attacker), now.ending)
        compose.onNodeWithText("The attacker takes the planet", substring = true).assertExists()
        compose.onNodeWithText("Destroyed on it: 1 PDS I", substring = true).assertExists()
    }

    @Test
    fun `where neither side can hit the planet stays the defender's`() {
        show(party(Infantry to 1), party(Infantry to 1))
        assertEquals(
            listOf("The defender keeps the planet", "Unless the table agrees otherwise"),
            now.planet(Ending.Stalemate),
        )
    }

    @Test
    fun `the L1Z1X put their own structures in the place of those they take`() {
        show(party(Infantry to 2, faction = "l1z1x"), party(Pds to 1))
        compose.tapAsShown("Hold fire")
        assertEquals(Ending.NoCombat(Side.Attacker), now.ending)
        compose.onNodeWithText("Replaced by the attacker's own: 1 PDS", substring = true).assertExists()
        gone("Destroyed on it")
    }

    @Test
    fun `the mech that hits back says so`() {
        show(party(Infantry to 3), party(Mech to 1, Infantry to 1, faction = "sardakk")) {
            it.roll().roll().step == FightStep.TakeHits(Side.Defender, 1)
        }
        rolls("Attacker")
        rolls("Defender")
        compose.tapDescribed("Defender Valkyrie Exoskeleton")
        compose.tapAsShown("Take 1 hit")
        shown("Attacker: 1 hit to take")
        compose.onNodeWithText("Defender throws back 1 hit", substring = true).assertExists()
    }

    @Test
    fun `the L1Z1X bombard again at the end of the round`() {
        show(party(Dreadnought to 1, Infantry to 4, faction = "l1z1x"), party(Infantry to 6)) {
            val round = it.roll()
            round.due().isEmpty() && round.roll().roll().due().isEmpty()
        }
        rolls("Attacker")
        rolls("Attacker")
        rolls("Defender")
        shown("Round 1")
        shown("Bombardment")
        compose.tapAsShown("No bombardment")
        shown("Round 2")
    }

    @Test
    fun `who leaves the bombardment out has no cannon to hold`() {
        show(party(WarSun to 1, Infantry to 1), party(Infantry to 1, Pds to 1))
        compose.tapAsShown("No bombardment")
        shown("Space cannon")
        compose.onNodeWithContentDescription("Attacker: no cannon").assertExists()
    }

    @Test
    fun `before the bombardment that ends a round a card still works on the round's hits`() {
        show(party(Dreadnought to 1, Infantry to 3, faction = "l1z1x"), party(Infantry to 6))
        compose.runOnIdle {
            var fight = checkNotNull(course).now
            while (fight.round > 1 || fight.salvos.none { it.roll == RollType.Combat && it.side == Side.Defender } ||
                fight.step !is FightStep.Roll
            ) {
                fight = if (fight.step is FightStep.Roll) fight.roll() else fight.take(fight.suggestion())
            }
            assertEquals(FightStep.Roll(Side.Attacker, RollType.Bombardment), fight.step)
            course = Course(fight)
        }
        compose.tapAsShown("Play a card")
        gone("Hits of the bombardment")
    }

    private fun Fight.due() = steps.filterIsInstance<FightStep.TakeHits>()
}
