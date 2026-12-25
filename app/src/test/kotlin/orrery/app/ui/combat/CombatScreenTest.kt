package orrery.app.ui.combat

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import kotlin.coroutines.CoroutineContext
import kotlin.math.roundToInt
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineDispatcher
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import orrery.app.Device
import orrery.app.PHONE
import orrery.app.PHONE_SIDEWAYS_INSET
import orrery.app.Screen
import orrery.app.Shell
import orrery.app.TABLET
import orrery.app.assertScreenRules
import orrery.app.assertWhole
import orrery.app.fromMore
import orrery.app.tapAsShown
import orrery.app.tapDescribed
import orrery.app.tapDescribedAsShown
import orrery.catalog.Catalog
import orrery.catalog.FactionId
import orrery.catalog.UnitType
import orrery.combat.Battlefield
import orrery.combat.Cargo
import orrery.combat.Course
import orrery.combat.Matchup
import orrery.combat.Party
import orrery.combat.Side
import orrery.combat.fight
import orrery.game.setup.createGame
import orrery.game.setup.defaultSeats
import orrery.testkit.BASE_GAME
import orrery.testkit.Script
import orrery.testkit.game

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class CombatScreenTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `from home, one fighter against one`() {
        compose.setContent { Shell(Device().start()) }
        compose.onNodeWithText("Combat").performClick()
        compose.onNodeWithText("Add units to both sides").assertIsDisplayed()

        compose.tapDescribed("More: Attacker Fighter")
        compose.tapDescribed("More: Defender Fighter")
        compose.onNodeWithText("Odds").performClick()
        expect("Attacker wins 44 %", "Defender wins 44 %", "Both gone 11 %")
    }

    @Test
    fun `under a count stand the dice of each unit, not of all of them`() {
        compose.setContent { Shell(Device().start()) }
        compose.onNodeWithText("Combat").performClick()
        compose.onNodeWithContentDescription("Ground").performClick()

        // A war sun bombards with three dice, however many there are.
        repeat(2) { compose.tapDescribed("More: Attacker War sun") }
        compose.onNodeWithText("3×3+ each").assertExists()
        compose.onNodeWithContentDescription("3 dice each, 3+").assertExists()
    }

    @Test
    fun `from the tools of a game, and the fleets are still there afterwards`() {
        val app = Device().start(game(seats = 3) {}, Screen.Tools)
        compose.setContent { Shell(app) }
        compose.onNodeWithText("Combat").performClick()
        compose.onNodeWithText("Odds").performClick()
        compose.tapDescribed("More: Attacker Fighter")
        compose.tapDescribed("More: Defender Fighter")
        expect("Attacker wins 44 %")

        compose.onNodeWithText("Tools").performClick()
        compose.onNodeWithText("Combat").performClick()
        // It was left, so it opens on the battle again.
        compose.onNodeWithText("Odds").performClick()
        expect("Attacker wins 44 %")
    }

    @Test
    fun `the screen shows the engine's numbers`() {
        val catalog = Catalog.load()
        val fleets = Matchup(
            attacker = Party(counts = mapOf(UnitType.Dreadnought to 2, UnitType.Fighter to 3)),
            defender = Party(counts = mapOf(UnitType.Cruiser to 3, UnitType.Destroyer to 1)),
        )
        var matchup by mutableStateOf(fleets)
        compose.setContent {
            CombatScreen(catalog, matchup, onChange = { matchup = it }, onBack = {}, face = CombatFace.Odds)
        }

        listOf(fleets, fleets.swapped(), fleets.copy(rounds = 1)).forEach { case ->
            compose.runOnUiThread { matchup = case }
            val odds = checkNotNull(case.odds(catalog))
            expect("Attacker wins ${percent(odds.win)}", "Defender wins ${percent(odds.lose)}")
        }
    }

    @Test
    fun `sides swap, and the field, faction, upgrades and rounds are chosen`() {
        var matchup by mutableStateOf(Matchup())
        val catalog = Catalog.load()
        compose.setContent {
            CombatScreen(catalog, matchup, onChange = { matchup = it }, onBack = {}, face = CombatFace.Odds)
        }

        compose.tapDescribed("More: Attacker Cruiser")
        compose.fromMore("Swap sides")
        assertEquals(1, matchup.defender.count(UnitType.Cruiser))

        compose.tapDescribed("Attacker faction")
        compose.onNodeWithText("Yin", substring = true).performScrollTo().performClick()
        assertEquals("yin", matchup.attacker.faction?.value)
        compose.onNode(hasText("Cruiser II") and hasAnyAncestor(hasTestTag("Attacker modifiers")))
            .performScrollTo()
            .performClick()
        assertEquals(setOf(UnitType.Cruiser), matchup.attacker.upgraded)
        compose.tapDescribed("More: Rounds")
        assertEquals(1, matchup.rounds)
        compose.tapDescribed("Fewer: Rounds")
        assertEquals(null, matchup.rounds)

        compose.onNodeWithContentDescription("Ground").performClick()
        compose.tapDescribed("More: Attacker Infantry")
        assertEquals(Battlefield.Ground, matchup.field)
        assertEquals(1, matchup.attacker.count(UnitType.Infantry))
    }

    @Test
    fun `there are no more units to add than any table has`() {
        val most = Party(counts = mapOf(UnitType.Cruiser to 9, UnitType.Fighter to 29))
        var matchup by mutableStateOf(Matchup(attacker = most))
        compose.setContent { CombatScreen(Catalog.load(), matchup, onChange = { matchup = it }, onBack = {}) }
        for ((ship, count) in listOf("Cruiser" to 10, "Fighter" to 30)) {
            compose.tapDescribed("More: Attacker $ship")
            compose.onNodeWithContentDescription("More: Attacker $ship").assertIsNotEnabled()
            assertEquals(count, matchup.attacker.count(if (ship == "Cruiser") UnitType.Cruiser else UnitType.Fighter))
        }
    }

    private fun fleets() = Matchup(
        attacker = Party(counts = mapOf(UnitType.Dreadnought to 2, UnitType.Fighter to 1)),
        defender = Party(counts = mapOf(UnitType.Cruiser to 2)),
    )

    @Test
    fun `a battle can begin without a word about damage and cargo`() {
        var fights = 0
        compose.setContent {
            CombatScreen(Catalog.load(), fleets(), onChange = {
                error("nothing was changed")
            }, onFight = { fights++ }, onBack = {})
        }
        compose.onNodeWithText("Optional. Ships begin whole.").assertExists()
        compose.onNodeWithText("Attacker's cargo is known").assertDoesNotExist()
        compose.onNodeWithText("Start the battle").performClick()
        assertEquals(1, fights)
    }

    @Test
    fun `with a damaged ship there are no odds, but a battle`() {
        var matchup by mutableStateOf(fleets())
        var face by mutableStateOf(CombatFace.Odds)
        compose.setContent {
            CombatScreen(Catalog.load(), matchup, { matchup = it }, onBack = {}, face = face, onFace = { face = it })
        }
        compose.awaitOdds()

        compose.onNodeWithText("Damaged ships and cargo").performScrollTo().performClick()
        compose.tapDescribed("Attacker Dreadnought I damaged plus 1")
        assertEquals(mapOf(UnitType.Dreadnought to 1), matchup.attacker.damaged)
        assertEquals(null, matchup.attacker.cargo)
        compose.onNodeWithText("No odds with damaged units", substring = true).assertIsDisplayed()
        compose.onNodeWithContentDescription("Attacker wins", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Attacker: 1 Dreadnought I damaged").assertExists()
        compose.onNodeWithText("Battle").performClick()
        compose.onNodeWithText("Start the battle").assertIsDisplayed()
        compose.onNodeWithText("Odds").performClick()

        // Without the ship there is nothing damaged either.
        repeat(2) { compose.tapDescribed("Fewer: Attacker Dreadnought") }
        compose.waitUntilAtLeastOneExists(hasContentDescription("Defender wins", substring = true), 10_000)
    }

    @Test
    fun `structures of who lands cannot come in damaged`() {
        val titans = Party(FactionId("titans"), mapOf(UnitType.Infantry to 1, UnitType.Pds to 1))
            .copy(damaged = mapOf(UnitType.Pds to 1))
        var matchup by mutableStateOf(
            Matchup(Battlefield.Ground, Party(counts = mapOf(UnitType.Infantry to 1)), titans),
        )
        compose.setContent {
            CombatScreen(Catalog.load(), matchup, { matchup = it }, onBack = {}, face = CombatFace.Odds)
        }
        compose.onNodeWithText("Defender: 1 Hel-Titan I damaged").assertExists()
        compose.fromMore("Swap sides")
        compose.onNodeWithText("Damaged units").assertDoesNotExist()
        compose.waitUntilAtLeastOneExists(hasContentDescription("Defender wins", substring = true), 10_000)
    }

    @Test
    fun `cargo is only what somebody says, mechs need a faction, and an upgraded dock must matter`() {
        var matchup by mutableStateOf(fleets())
        compose.setContent { CombatScreen(Catalog.load(), matchup, onChange = { matchup = it }, onBack = {}) }
        fun tap(text: String) = compose.onNodeWithText(text).performScrollTo().performClick()
        tap("Damaged ships and cargo")
        compose.onNodeWithText("Infantry on board").assertDoesNotExist()
        tap("Attacker's cargo is known")
        assertEquals(Cargo(), matchup.attacker.cargo)
        assertEquals(null, matchup.defender.cargo)
        compose.onNodeWithText("Attacker: no cargo").assertExists()
        compose.onNodeWithText("Mechs on board").assertDoesNotExist()
        compose.tapDescribed("Attacker infantry on board plus 1")
        tap("Attacker's space dock is here")
        assertEquals(Cargo(infantry = 1, spaceDock = true), matchup.attacker.cargo)
        compose.onNodeWithText("Attacker's dock is Space Dock II").assertDoesNotExist()

        compose.runOnUiThread {
            matchup =
                matchup.with(Side.Attacker, matchup.attacker.copy(faction = FactionId("cabal")))
        }
        compose.tapDescribed("Attacker mechs on board plus 1")
        compose.onNodeWithText("Attacker: 1 infantry, 1 mech, space dock").assertExists()
        tap("Attacker's dock is Space Dock II")
        assertEquals(Cargo(infantry = 1, mechs = 1, spaceDock = true), matchup.attacker.cargo)
        assertEquals(setOf(UnitType.SpaceDock), matchup.attacker.upgraded)

        tap("Attacker's cargo is known")
        assertEquals(null, matchup.attacker.cargo)
    }

    @Test
    fun `damage and cargo go from the sides through the battle to its end`() {
        compose.setContent { Shell(Device().start()) }
        fun tap(text: String) = compose.onNode(hasText(text) and hasClickAction()).performScrollTo().performClick()
        compose.onNodeWithText("Combat").performClick()
        listOf("Attacker Dreadnought", "Attacker Carrier", "Defender Cruiser").forEach {
            compose.tapDescribed("More: $it")
        }
        tap("Damaged ships and cargo")
        compose.tapDescribed("Attacker Dreadnought I damaged plus 1")
        tap("Attacker's cargo is known")
        repeat(3) { compose.tapDescribed("Attacker infantry on board plus 1") }
        compose.tapAsShown("Start the battle")
        compose.onNodeWithContentDescription("Dreadnought I: 0 whole, 1 damaged").assertExists()

        // The carrier is lost, and with it the room for two of three.
        compose.tapAsShown("Play a card")
        compose.tapDescribed("Attacker Carrier I")
        compose.tapAsShown("Destroy")
        compose.tapAsShown("Play a card")
        tap("The battle ends as a draw")
        compose.onNodeWithText("A draw").assertIsDisplayed()
        compose.onNodeWithText(
            "Attacker keeps 1 Dreadnought I (1 damaged), 1 Infantry I",
            substring = true,
        ).assertExists()
        compose.onNodeWithText("Attacker has no room for 2 Infantry I", substring = true).assertExists()

        // The next fight starts clean, and the last one can be had back with its sides.
        compose.tapAsShown("Done")
        compose.onNodeWithText("Attacker: 1 Dreadnought I damaged, 3 infantry").assertDoesNotExist()
        compose.onNodeWithText("Add units to both sides").assertIsDisplayed()
        compose.tapAsShown("Bring back the last battle")
        compose.onNodeWithText("A draw").assertIsDisplayed()
        compose.tapDescribedAsShown("Back")
        compose.onNodeWithText("Attacker: 1 Dreadnought I damaged, 3 infantry").assertExists()
    }

    @Test
    fun `on the ground nobody asks about ships`() {
        compose.setContent {
            CombatScreen(Catalog.load(), fleets().copy(field = Battlefield.Ground), onChange = {}, onBack = {})
        }
        compose.onNodeWithText("Damaged ships and cargo").assertDoesNotExist()
    }

    /** Keeps what is asked of it until [run]. */
    private class Held : CoroutineDispatcher() {
        private val due = mutableListOf<Runnable>()

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            due += block
        }

        fun run() {
            val now = due.toList()
            due.clear()
            now.forEach { it.run() }
        }
    }

    @Test
    fun `while the odds are worked out nobody is asked for units, and old numbers say that they are old`() {
        val held = Held()
        var matchup by mutableStateOf(fleets())
        compose.setContent {
            CombatScreen(Catalog.load(), matchup, onChange = {
                matchup = it
            }, onBack = {}, face = CombatFace.Odds, worker = held)
        }
        compose.onNodeWithText("Working out the odds").assertIsDisplayed()
        compose.onNodeWithText("Add units to both sides").assertDoesNotExist()

        compose.runOnIdle { held.run() }
        compose.awaitOdds()
        compose.onNodeWithText("Working out the odds").assertDoesNotExist()

        compose.tapDescribed("More: Defender Cruiser")
        compose.onNodeWithText("Working out the odds").assertIsDisplayed()
        compose.onAllNodesWithContentDescription("before the change", substring = true).onFirst().assertExists()
        compose.onNodeWithText("Exact", substring = true).assertDoesNotExist()

        compose.runOnIdle { held.run() }
        compose.waitUntilAtLeastOneExists(hasText("Exact", substring = true), 10_000)
        compose.onNodeWithContentDescription("before the change", substring = true).assertDoesNotExist()
    }

    @Test
    fun `a ground battle is begun like one in space`() {
        var matchup by mutableStateOf(fleets())
        var begun = 0
        compose.setContent {
            CombatScreen(Catalog.load(), matchup, onChange = { matchup = it }, onBack = {}, onFight = { begun++ })
        }
        compose.onNodeWithContentDescription("Ground").performClick()
        compose.tapDescribed("More: Attacker Infantry")
        compose.tapDescribed("More: Defender Infantry")
        compose.onNodeWithText("Start the battle").performClick()
        assertEquals(1, begun)
        assertEquals(Battlefield.Ground, matchup.field)
    }

    @Test
    fun `it says what a ground battle lacks`() {
        val party = Party(counts = mapOf(UnitType.Cruiser to 1))
        val ships = Matchup(field = Battlefield.Ground, attacker = party, defender = party)
        compose.setContent { CombatScreen(Catalog.load(), ships, onChange = {}, onBack = {}) }
        compose.onNodeWithText("A ground battle needs ground forces, or something to fire at them.").assertIsDisplayed()
        compose.onNodeWithText("Start the battle").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS_INSET)
    fun `on a phone on its side the result stands beside the fleets and stays there`() {
        compose.setContent {
            CombatScreen(Catalog.load(), fleets(), onChange = {}, onBack = {}, face = CombatFace.Odds)
        }
        compose.awaitOdds()
        compose.onNodeWithText("Not counted", substring = true).performScrollTo()

        compose.onNodeWithContentDescription("More: Defender Cruiser").performScrollTo()
        val units = compose.onNodeWithContentDescription("More: Defender Cruiser").getUnclippedBoundsInRoot()
        val result = compose.onNodeWithContentDescription("Attacker wins", substring = true).getUnclippedBoundsInRoot()
        assertTrue(result.left >= units.right, "the result at ${result.left} is over the fleets")
    }

    @Test
    fun `clear empties both fleets, keeps the battlefield, and can be undone until the next change`() {
        val fleets = Matchup(
            field = Battlefield.Ground,
            attacker = Party(counts = mapOf(UnitType.Infantry to 2)),
            defender = Party(counts = mapOf(UnitType.Infantry to 3), bonus = 1),
        )
        var matchup by mutableStateOf(fleets)
        compose.setContent { CombatScreen(Catalog.load(), matchup, onChange = { matchup = it }, onBack = {}) }

        compose.fromMore("Clear")
        assertEquals(Matchup(field = Battlefield.Ground), matchup)
        compose.fromMore("Undo clear")
        assertEquals(fleets, matchup)

        compose.fromMore("Clear")
        // The odds go when that is worked out, and what lies under them moves.
        compose.waitUntilAtLeastOneExists(hasText("Add units to both sides"), 10_000)
        compose.tapDescribed("More: Attacker Infantry")
        compose.tapDescribedAsShown("More")
        compose.onNodeWithText("Undo clear").assertDoesNotExist()
        compose.onNodeWithText("Clear").assertIsDisplayed()
    }

    @Test
    fun `clear is not offered when there is nothing to clear`() {
        compose.setContent { CombatScreen(Catalog.load(), Matchup(), onChange = {}, onBack = {}) }

        compose.tapDescribedAsShown("More")
        compose.onNodeWithText("Swap sides").assertIsDisplayed()
        compose.onNodeWithText("Clear").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "w411dp-h2400dp-port-420dpi")
    fun `the sides stand above the units`() {
        compose.setContent { CombatScreen(Catalog.load(), Matchup(), onChange = {}, onBack = {}) }

        fun top(description: String) = compose.onNodeWithContentDescription(description).getUnclippedBoundsInRoot().top
        val units = top("More: Attacker Fighter")
        Side.entries.forEach { assertTrue(top("${it.label} faction") < units, "${it.label} stands below the units") }
    }

    private var shown by mutableStateOf<@Composable () -> Unit>({})

    /** Quick taps on one spot, as somebody makes who counts ships. */
    private fun ComposeContentTestRule.tapTwiceWhere(description: String) {
        val spot = onNodeWithContentDescription(description).fetchSemanticsNode().boundsInRoot.center
        repeat(2) { onRoot().performTouchInput { click(spot) } }
    }

    @Test
    fun `a stepper stays under the finger when a battle or the odds come, and a quick tap begins none`() {
        compose.setContent { shown() }
        for (face in CombatFace.entries) {
            var matchup by mutableStateOf(Matchup(attacker = Party(counts = mapOf(UnitType.Dreadnought to 1))))
            var begun = 0
            shown = {
                CombatScreen(Catalog.load(), matchup, { matchup = it }, onBack = {}, face = face, onFight = { begun++ })
            }
            compose.onNodeWithContentDescription("More: Defender Dreadnought").performScrollTo()
            compose.tapTwiceWhere("More: Defender Dreadnought")
            compose.waitForIdle()
            assertEquals(2, matchup.defender.count(UnitType.Dreadnought), "$face")
            assertEquals(0, begun)
        }
    }

    @Test
    fun `the first change beside a battle that was left moves no stepper either`() {
        val fleets = fleets()
        var matchup by mutableStateOf(fleets)
        val battle = Course(checkNotNull(fleets.fight(Catalog.load(), seed = 1)))
        shown = { CombatScreen(Catalog.load(), matchup, { matchup = it }, onBack = {}, battle = battle) }
        compose.setContent { shown() }
        compose.onNodeWithContentDescription("More: Defender Cruiser").performScrollTo()
        compose.tapTwiceWhere("More: Defender Cruiser")
        compose.waitForIdle()
        assertEquals(4, matchup.defender.count(UnitType.Cruiser))
        compose.onNodeWithText("Takes the place of the battle above").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w411dp-h2400dp-port-420dpi")
    fun `however many play, one row a side says who fights`() {
        val seats = defaultSeats(8)
        val app = Device().start(Script(createGame(seats, BASE_GAME)), Screen.Combat)
        compose.setContent { Shell(app) }
        fun top(what: String) = compose.onNodeWithContentDescription(what).getUnclippedBoundsInRoot().top
        assertTrue(top("More: Attacker Dreadnought") - top("Attacker faction") < 400.dp)
    }

    @Test
    fun `the result stays in view at the bottom`() {
        val fleets = Matchup(
            attacker = Party(counts = mapOf(UnitType.Fighter to 1)),
            defender = Party(counts = mapOf(UnitType.Fighter to 1)),
        )
        compose.setContent { CombatScreen(Catalog.load(), fleets, onChange = {}, onBack = {}, face = CombatFace.Odds) }
        expect("Attacker wins 44 %")

        compose.onNodeWithText("Not counted", substring = true).performScrollTo()
        compose.onNodeWithContentDescription("Attacker wins 44 %").assertWhole()
    }

    @Test
    fun `from Now in a game, and back lands on Now`() {
        val app = Device().start(game(seats = 3) {})
        compose.setContent { Shell(app) }

        compose.tapDescribedAsShown("More")
        compose.onNodeWithText("Combat").performClick()
        compose.tapDescribedAsShown("More")
        compose.onNodeWithText("Swap sides").assertIsDisplayed()
        compose.onNodeWithText("Swap sides").performClick()
        compose.tapDescribedAsShown("Back")

        compose.runOnIdle { assertEquals(Screen.Now, app.navigator.current) }
    }

    @Test
    fun `one brass at most and everything in a group, outside a game on a phone`() = audit()

    @Test
    @Config(qualifiers = TABLET)
    fun `one brass at most and everything in a group, outside a game on a tablet`() = audit()

    @Test
    fun `one brass at most and everything in a group, in a game on a phone`() = auditInGame()

    /** With something to clear, and the menu that a phone holds the acts in opened as well. */
    private fun audit() {
        val fleets = Matchup(attacker = Party(counts = mapOf(UnitType.Fighter to 1)))
        var face by mutableStateOf(CombatFace.Battle)
        compose.setContent {
            CombatScreen(Catalog.load(), fleets, {}, onBack = {}, face = face, onFace = { face = it })
        }
        compose.assertScreenRules()
        compose.onNodeWithText("Odds").performClick()
        compose.assertScreenRules()

        if (compose.onAllNodesWithContentDescription("More").fetchSemanticsNodes().isNotEmpty()) {
            compose.tapDescribedAsShown("More")
            compose.assertScreenRules()
        }
    }

    private fun auditInGame() {
        compose.setContent { Shell(Device().start(game(seats = 3) {}, Screen.Combat)) }
        compose.assertScreenRules()

        compose.tapDescribedAsShown("More")
        compose.assertScreenRules()
    }

    private fun percent(chance: Double) = "${(chance * 100).roundToInt()} %"

    private fun expect(vararg descriptions: String) = descriptions.forEach {
        compose.waitUntilAtLeastOneExists(hasContentDescription(it), 10_000)
    }
}
