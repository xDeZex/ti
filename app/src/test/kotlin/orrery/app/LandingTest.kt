package orrery.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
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
import orrery.combat.FightStep
import orrery.combat.Matchup
import orrery.combat.Party
import orrery.combat.fight
import orrery.testkit.BEN
import orrery.testkit.CATALOG

private const val LAND = "Land on a planet"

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
        ),
        defender = Party(FactionId("sol"), mapOf(UnitType.Fighter to 1), bonus = -10),
    )

    private fun Matchup.foughtOut(): Course = generateSequence(Course(checkNotNull(fight(CATALOG, 1)))) {
        if (it.now.step is FightStep.Roll) it.roll() else it.act(it.now.taking(it.now.suggestion()))
    }.first { it.now.step == null }

    @Test
    fun `from a space battle the attacker has won the landing is one tap, with the ships that bombard`() {
        val app = device.start(gameOfFactions(), Screen.Combat)
        val id = checkNotNull(app.session.state.value).id
        app.combat.begin(id, fleets.foughtOut())
        app.navigator.open(Screen.Fight)
        compose.setContent { Shell(app) }

        compose.tapAsShown(LAND)
        compose.waitForIdle()

        assertEquals(Screen.Combat, app.navigator.current)
        assertNull(app.combat.battle(id), "the space battle is put away, as by Done")
        val sides = app.combat.matchup(id)
        assertEquals(Battlefield.Ground, sides.field)
        assertEquals(FactionId("l1z1x"), sides.attacker.faction)
        assertEquals(mapOf(UnitType.Dreadnought to 2), sides.attacker.counts)
        assertEquals(FactionId("sol"), sides.defender.faction)
        assertEquals(emptyMap(), sides.defender.counts)
        assertEquals(0, sides.attacker.bonus)
    }

    @Test
    fun `the landing is offered for a shared battle too`() {
        val app = device.startShared(fleets.foughtOut(), Screen.Fight)
        val id = checkNotNull(app.session.state.value).id
        val sharing = FakeSharing(SharingState.Following(connected = true), Claims(mine = setOf(BEN)))
        compose.setContent { Shell(app, sharing = sharing) }

        compose.tapAsShown(LAND)
        compose.waitForIdle()

        assertNull(app.combat.battle(id))
        assertEquals(Battlefield.Ground, app.combat.matchup(id).field)
    }

    private fun followsTheHost(): AppState {
        val app = device.startShared(fleets.foughtOut(), Screen.Fight)
        compose.setContent {
            Shell(app, sharing = FakeSharing(SharingState.Following(connected = true), Claims(mine = setOf(BEN))))
        }
        compose.onNodeWithText(LAND).assertIsDisplayed()
        return app
    }

    @Test
    fun `no landing is offered from a result that another battle has taken the place of`() {
        val app = followsTheHost()
        compose.runOnIdle { app.elsewhere(Course(checkNotNull(AnnaOnBen.fight(CATALOG, 2)))) }
        compose.waitForIdle()
        compose.onNodeWithText("Done").assertIsDisplayed()
        assertEquals(false, shows(LAND))
    }

    @Test
    fun `no landing is offered where the device that orders the battle cannot be reached`() {
        val app = followsTheHost()
        compose.runOnIdle { app.cutOff() }
        compose.waitForIdle()
        compose.onNodeWithText("Done").assertIsDisplayed()
        assertEquals(false, shows(LAND))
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
        compose.assertWordsWhole(LAND)
    }

    @Test
    @Config(qualifiers = PHONE, fontScale = LARGEST_TEXT)
    fun `it is whole with the largest text`() {
        showsTheResult()
        compose.assertWordsWhole(LAND)
    }

    @Test
    @Config(qualifiers = SMALL_PHONE_SIDEWAYS, fontScale = LARGEST_TEXT)
    fun `on a small phone on its side the acts beside it keep their size`() {
        showsTheResult()
        // The height holds one line of them; the rest is a scroll away, and none is squeezed.
        listOf(LAND, "Play a card").forEach {
            val act = compose.onNodeWithText(it)
            val node = act.fetchSemanticsNode()
            val least = with(node.layoutInfo.density) { 47.5.dp.toPx() }
            assertTrue(node.size.width >= least, "$it is ${node.size}")
            act.performScrollTo().assertInReach()
        }
    }

    @Test
    fun `no landing follows a battle that the defender has won`() {
        val app = device.start()
        app.combat.begin(null, fleets.swapped().foughtOut())
        app.navigator.open(Screen.Battle)
        app.navigator.open(Screen.Skirmish)
        compose.setContent { Shell(app) }
        compose.onNodeWithText("Done").assertIsDisplayed()
        assertEquals(false, shows(LAND))
    }
}
