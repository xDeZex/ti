package orrery.app.ui.setup

import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import orrery.app.DraftedTable
import orrery.app.PHONE
import orrery.app.fromMore
import orrery.app.sees
import orrery.app.tap
import orrery.app.tapAsShown
import orrery.app.tapDescribed
import orrery.app.ui.design.OrreryTheme
import orrery.catalog.RulesetConfig
import orrery.game.SeatId
import orrery.game.clock.TimerRules
import orrery.game.event.GameEvent
import orrery.game.event.TimerSet
import orrery.game.setup.defaultSeats
import orrery.testkit.CATALOG

private const val MINUTE = 60_000L

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class SetupTimerTest {
    @get:Rule
    val compose = createComposeRule()

    private var started: List<GameEvent> = emptyList()
    private val timer get() = started.filterIsInstance<TimerSet>().singleOrNull()?.rules

    private val custom = TimerRules.Default.copy(turn = 3 * MINUTE, roundBonus = MINUTE)
    private val group = defaultSeats(3)
    private val table = DraftedTable(
        defaultSeats(4),
        SeatId(0),
        RulesetConfig(false, false, vpTarget = 10, galacticEvents = emptySet()),
    )

    private fun open(lastTimer: TimerRules? = null, saved: SetupDraft? = null, drafted: DraftedTable? = null) =
        compose.setContent {
            OrreryTheme {
                SetupScreen(
                    CATALOG,
                    group,
                    {
                        started = it
                        null
                    },
                    {},
                    saved = saved?.write(),
                    drafted = drafted,
                    lastTimer = lastTimer,
                )
            }
        }

    private fun start() = compose.tapAsShown("Start")

    private fun step(key: String, times: Int = 1) = repeat(times) { compose.tapDescribed(key) }

    @Test
    fun `one tap switches the timer on, with two times to see and three more behind a row`() {
        open()
        compose.onNodeWithText("Turn timer").assertIsOff()
        compose.onNodeWithText("A turn").assertDoesNotExist()
        compose.tap("Turn timer")
        listOf("A turn", "Bank").forEach { compose.sees(it) }
        val rest = listOf("Picks, votes, secondaries", "Everyone together", "Added each round")
        rest.forEach { compose.onNodeWithText(it).assertDoesNotExist() }
        compose.tap("More times")
        rest.forEach { compose.sees(it) }
        start()
        assertEquals(TimerRules.Default, timer)
    }

    @Test
    fun `the steps grow with the time`() {
        open()
        compose.tap("Turn timer")
        step("A turn: more", 2)
        compose.tap("More times")
        step("Picks, votes, secondaries: less")
        step("Bank: more", 2)
        step("Added each round: more")
        start()
        assertEquals(7 * MINUTE, timer?.turn)
        assertEquals(MINUTE * 7 / 4, timer?.choice)
        assertEquals(20 * MINUTE, timer?.bank)
        assertEquals(MINUTE / 2, timer?.roundBonus)
    }

    @Test
    fun `no clock for what all do together, and no bank added, are said to be none`() {
        open(saved = SetupDraft(timer = TimerRules.Default.copy(table = MINUTE / 2)))
        compose.tap("More times")
        step("Everyone together: less")
        compose.onNodeWithContentDescription("Everyone together: less").assertExists()
        start()
        assertEquals(0, timer?.table)
        assertEquals(0, timer?.roundBonus)
    }

    @Test
    fun `the players of last time bring their timer back, and undo takes it away`() {
        open(lastTimer = custom)
        compose.tap(group.joinToString { it.name })
        start()
        assertEquals(custom, timer)
        compose.tap("Undo same players")
        compose.onNodeWithText("Turn timer").assertIsOff()
    }

    @Test
    fun `the players of last time without a timer leave the one just switched on`() {
        open()
        compose.tap("Turn timer")
        compose.tap(group.joinToString { it.name })
        start()
        assertEquals(TimerRules.Default, timer)
    }

    @Test
    fun `switched off and on again, the timer is as it was`() {
        open(saved = SetupDraft(timer = custom))
        compose.tap("Turn timer")
        compose.tap("Turn timer")
        start()
        assertEquals(custom, timer)
    }

    @Test
    fun `a finished draft keeps the timer`() {
        open(saved = SetupDraft(timer = custom), drafted = table)
        start()
        assertEquals(custom, timer)
    }

    @Test
    fun `starting over switches the timer off, and undo brings it back`() {
        open(saved = SetupDraft(timer = custom))
        compose.fromMore("Start over")
        compose.onNodeWithText("Turn timer").assertIsOff()
        compose.fromMore("Undo start over")
        start()
        assertEquals(custom, timer)
    }
}
