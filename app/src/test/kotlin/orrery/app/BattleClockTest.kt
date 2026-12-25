package orrery.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import orrery.app.ui.combat.Course
import orrery.app.ui.combat.rolling
import orrery.app.ui.combat.taking
import orrery.catalog.UnitType
import orrery.combat.FightStep
import orrery.combat.Matchup
import orrery.combat.Party
import orrery.combat.fight
import orrery.game.clock.TimerRules
import orrery.game.clock.pauseClock
import orrery.game.clock.pausedForBattle
import orrery.game.round.Phase
import orrery.game.round.endTurn
import orrery.testkit.CATALOG
import orrery.testkit.game

private val FLEETS = Matchup(
    attacker = Party(counts = mapOf(UnitType.Dreadnought to 2)),
    defender = Party(counts = mapOf(UnitType.Cruiser to 3)),
)

private fun begun() = Course(checkNotNull(FLEETS.fight(CATALOG, 1)))

private fun Course.foughtOut() = generateSequence(this) { course ->
    when (val step = course.now.step) {
        null -> null
        is FightStep.Roll -> course.act(course.now.rolling(step))
        else -> course.act(course.now.taking(course.now.suggestion()))
    }
}.last()

private val AppState.open get() = checkNotNull(session.state.value)
private val AppState.paused get() = open.game.clock.paused
private val AppState.forBattle get() = open.game.pausedForBattle

private fun AppState.begin() = assertTrue(combat.begin(open.id, begun()))

private fun AppState.fightOut() = assertTrue(combat.play(open.id, assertNotNull(combat.battle(open.id)).foughtOut()))

/** The turn clock and the battle, on one device. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class BattleClockTest {
    @get:Rule
    val compose = createComposeRule()

    private val device = Device()

    private fun timed() = device.start(game(seats = 3), timer = TimerRules.Default)

    @Test
    fun `the clock stands while a battle is fought, and the strip says why`() {
        val app = timed()
        compose.setContent { Shell(app) }
        compose.runOnIdle { app.begin() }
        compose.onNodeWithText("Battle pause").assertIsDisplayed()
        compose.runOnIdle { app.fightOut() }
        compose.onNodeWithText("Battle pause").assertDoesNotExist()
        compose.runOnIdle { assertFalse(app.paused) }
    }

    @Test
    fun `a battle put away lets the clock run on`() {
        val app = timed()
        app.begin()
        assertTrue(app.forBattle)
        app.combat.done(app.open.id)
        assertFalse(app.paused)
    }

    @Test
    fun `a step back from the end stops it again`() {
        val app = timed()
        app.begin()
        app.fightOut()
        app.combat.play(app.open.id, assertNotNull(app.combat.battle(app.open.id)).stepBack())
        assertTrue(app.forBattle)
    }

    @Test
    fun `a battle kept over a restart still stops it, and ends the pause when it ends`() {
        timed().begin()
        val app = device.start()
        assertTrue(app.forBattle)
        app.fightOut()
        assertFalse(app.paused)
    }

    @Test
    fun `a pause somebody made stays after the battle`() {
        val app = timed()
        app.session.perform { pauseClock() }
        app.begin()
        app.fightOut()
        assertTrue(app.paused)
    }

    @Test
    fun `undo after a battle takes back what was done before it`() {
        val app = device.start(game(seats = 3, startIn = Phase.Action), timer = TimerRules.Default)
        app.session.perform { endTurn() }
        val before = app.open.undo
        val acts = app.open.log.liveActs.size
        app.begin()
        app.fightOut()
        assertEquals(before, app.open.undo)
        app.session.undo()
        assertEquals(acts - 1, app.open.log.liveActs.size)
        assertFalse(app.paused)
    }

    @Test
    fun `a game without a timer is left alone`() {
        val app = device.start(game(seats = 3))
        val records = app.open.log.records.size
        app.begin()
        app.fightOut()
        assertEquals(records, app.open.log.records.size)
    }
}
