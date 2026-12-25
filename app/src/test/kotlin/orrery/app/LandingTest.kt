package orrery.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import orrery.app.ui.combat.Course
import orrery.app.ui.combat.taking
import orrery.catalog.FactionId
import orrery.catalog.UnitType
import orrery.combat.Battlefield
import orrery.combat.Cargo
import orrery.combat.FightStep
import orrery.combat.Matchup
import orrery.combat.Party
import orrery.combat.fight
import orrery.testkit.BEN
import orrery.testkit.CATALOG

private const val INVADE = "Invade a planet"

/** From a space battle that was won to the invasion. */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class LandingTest {
    @get:Rule
    val compose = createComposeRule()

    private val device = Device()

    private fun shows(text: String) = compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    private val fleets = Matchup(
        attacker = Party(
            FactionId("l1z1x"),
            mapOf(UnitType.Dreadnought to 2, UnitType.Cruiser to 1),
            bonus = 10,
            cargo = Cargo(infantry = 2),
        ),
        defender = Party(FactionId("sol"), mapOf(UnitType.Fighter to 1), bonus = -10),
    )

    private fun Matchup.foughtOut(): Course = generateSequence(Course(checkNotNull(fight(CATALOG, 1)))) {
        if (it.now.step is FightStep.Roll) it.roll() else it.act(it.now.taking(it.now.suggestion()))
    }.first { it.now.step == null }

    @Test
    fun `from a space battle the attacker has won the invasion is one tap, with the ships that bombard and the troops they carried`() {
        val app = device.start(gameOfFactions(), Screen.Combat)
        val id = checkNotNull(app.session.state.value).id
        app.combat.begin(id, fleets.foughtOut())
        app.navigator.open(Screen.Fight)
        compose.setContent { Shell(app) }

        compose.tapAsShown(INVADE)
        compose.waitForIdle()

        assertEquals(Screen.Combat, app.navigator.current)
        assertNull(app.combat.battle(id), "the space battle is put away, as by Done")
        val sides = app.combat.matchup(id)
        assertEquals(Battlefield.Ground, sides.field)
        assertEquals(FactionId("l1z1x"), sides.attacker.faction)
        assertEquals(mapOf(UnitType.Dreadnought to 2, UnitType.Infantry to 2), sides.attacker.counts)
        assertEquals(FactionId("sol"), sides.defender.faction)
        assertEquals(emptyMap(), sides.defender.counts)
        assertEquals(0, sides.attacker.bonus)

        compose.tapAsShown("Bring back the last battle")
        compose.waitForIdle()
        assertEquals(Battlefield.Space, app.combat.battle(id)?.now?.field)
    }

    @Test
    fun `after the battle for a planet the next one has the troops that stayed aboard`() {
        val app = device.start()
        app.combat.begin(null, fleets.foughtOut())
        app.navigator.open(Screen.Battle)
        app.navigator.open(Screen.Skirmish)
        compose.setContent { Shell(app) }
        compose.tapAsShown(INVADE)
        compose.waitForIdle()

        val first = app.combat.matchup(null)
        val landed = first.attacker.with(UnitType.Infantry, 1)
        val defender = first.defender.with(UnitType.Infantry, 1)
        app.combat.begin(null, first.copy(attacker = landed, defender = defender).foughtOut())
        app.navigator.open(Screen.Skirmish)
        compose.waitForIdle()
        compose.tapAsShown("Next planet")
        compose.waitForIdle()

        assertEquals(Screen.Battle, app.navigator.current)
        assertNull(app.combat.battle(null))
        val next = app.combat.matchup(null)
        assertEquals(1, next.attacker.count(UnitType.Infantry))
        assertEquals(0, next.attacker.count(UnitType.Dreadnought), "they have bombarded")
        assertEquals(0, next.defender.count(UnitType.Infantry))
    }

    @Test
    fun `from home the invasion leads to the ground sides`() {
        val app = device.start()
        app.combat.begin(null, fleets.foughtOut())
        app.navigator.open(Screen.Battle)
        app.navigator.open(Screen.Skirmish)
        compose.setContent { Shell(app) }

        compose.tapAsShown(INVADE)
        compose.waitForIdle()

        assertEquals(Screen.Battle, app.navigator.current)
        assertNull(app.combat.battle(null))
        assertEquals(Battlefield.Ground, app.combat.matchup(null).field)
        assertEquals(mapOf(UnitType.Dreadnought to 2, UnitType.Infantry to 2), app.combat.matchup(null).attacker.counts)
    }

    @Test
    fun `the sides of a planet open at the top, wherever those of the space battle were left`() {
        val app = device.start(gameOfFactions(), Screen.Combat)
        val id = checkNotNull(app.session.state.value).id
        app.combat.choose(id, fleets)
        compose.setContent { Shell(app) }
        compose.onNodeWithText("Damaged ships and cargo").performScrollTo()
        compose.onNodeWithContentDescription("Attacker faction").assertIsNotDisplayed()

        app.combat.begin(id, fleets.foughtOut())
        app.navigator.open(Screen.Fight)
        compose.waitForIdle()
        compose.tapAsShown(INVADE)
        compose.waitForIdle()

        compose.onNodeWithContentDescription("Attacker faction").assertIsDisplayed()
    }

    @Test
    fun `the invasion is offered for a shared battle too`() {
        val app = device.startShared(fleets.foughtOut(), Screen.Fight)
        val id = checkNotNull(app.session.state.value).id
        val sharing = FakeSharing(SharingState.Following(connected = true), Claims(mine = setOf(BEN)))
        compose.setContent { Shell(app, sharing = sharing) }

        compose.tapAsShown(INVADE)
        compose.waitForIdle()

        assertNull(app.combat.battle(id))
        assertEquals(Battlefield.Ground, app.combat.matchup(id).field)
    }

    private fun followsTheHost(): AppState {
        val app = device.startShared(fleets.foughtOut(), Screen.Fight)
        compose.setContent {
            Shell(app, sharing = FakeSharing(SharingState.Following(connected = true), Claims(mine = setOf(BEN))))
        }
        compose.onNodeWithText(INVADE).assertIsDisplayed()
        return app
    }

    @Test
    fun `no landing is offered from a result that another battle has taken the place of`() {
        val app = followsTheHost()
        compose.runOnIdle { app.elsewhere(Course(checkNotNull(AnnaOnBen.fight(CATALOG, 2)))) }
        compose.waitForIdle()
        compose.onNodeWithText("Done").assertIsDisplayed()
        assertEquals(false, shows(INVADE))
    }

    @Test
    fun `no landing is offered where the device that orders the battle cannot be reached`() {
        val app = followsTheHost()
        compose.runOnIdle { app.cutOff() }
        compose.waitForIdle()
        compose.onNodeWithText("Done").assertIsDisplayed()
        assertEquals(false, shows(INVADE))
    }

    private fun showsTheResult() {
        // In a game, where the way round the app takes from the width.
        val app = device.start(gameOfFactions(), Screen.Combat)
        app.combat.begin(checkNotNull(app.session.state.value).id, fleets.foughtOut())
        app.navigator.open(Screen.Fight)
        compose.setContent { Shell(app) }
    }

    @Test
    @Config(qualifiers = SMALL_PHONE, fontScale = 1.3f)
    fun `the way to the landing is written whole on a small phone`() {
        showsTheResult()
        compose.assertWordsWhole(INVADE)
    }

    @Test
    @Config(qualifiers = PHONE, fontScale = LARGEST_TEXT)
    fun `it is whole with the largest text`() {
        showsTheResult()
        compose.assertWordsWhole(INVADE)
    }

    @Test
    @Config(qualifiers = SMALL_PHONE_SIDEWAYS, fontScale = LARGEST_TEXT)
    fun `on a small phone on its side the acts beside it keep their size`() {
        showsTheResult()
        // The height holds one line of them; the rest is a scroll away, and none is squeezed.
        listOf(INVADE, "Play a card").forEach {
            val act = compose.onNodeWithText(it)
            val node = act.fetchSemanticsNode()
            val least = with(node.layoutInfo.density) { 47.5.dp.toPx() }
            assertTrue(node.size.width >= least, "$it is ${node.size}")
            act.performScrollTo().assertInReach()
        }
    }

    @Test
    fun `no invasion follows a battle that the defender has won`() {
        val app = device.start()
        app.combat.begin(null, fleets.swapped().foughtOut())
        app.navigator.open(Screen.Battle)
        app.navigator.open(Screen.Skirmish)
        compose.setContent { Shell(app) }
        compose.onNodeWithText("Done").assertIsDisplayed()
        assertEquals(false, shows(INVADE))
    }
}
