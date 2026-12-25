package orrery.app.ui.setup

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import orrery.app.DraftedTable
import orrery.app.PHONE
import orrery.app.StillTheme
import orrery.app.described
import orrery.app.fromMore
import orrery.app.openSeat
import orrery.app.shoot
import orrery.catalog.FactionId
import orrery.catalog.Ruleset
import orrery.catalog.RulesetConfig
import orrery.game.Seat
import orrery.game.SeatId
import orrery.game.clock.TimerRules
import orrery.game.event.GameCreated
import orrery.game.event.GameEvent
import orrery.game.setup.defaultSeats
import orrery.testkit.CATALOG

/** Setup as a finished draft opens it. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DraftedSetupTest {
    @get:Rule
    val compose = createComposeRule()

    private var started: List<GameEvent> = emptyList()
    private var kept: String? = null
    private var failure: String? = null
    private val created get() = started.filterIsInstance<GameCreated>().single()

    private val table = DraftedTable(
        defaultSeats(4).zip(listOf("Ada", "Ben", "Cleo", "Dan")) { seat, name -> seat.copy(name = name) }
            .map { if (it.id == SeatId(1)) it.copy(faction = FactionId("sol")) else it },
        SeatId(2),
        RulesetConfig(true, false, vpTarget = 10, galacticEvents = emptySet()),
    )

    private var shown by mutableStateOf(true)

    /** Off and on again, [shown] is New game left and opened again: with what was kept last, and no draft. */
    private fun open(saved: String? = null, drafted: DraftedTable? = table, lastGroup: List<Seat> = emptyList()) {
        kept = saved
        compose.setContent {
            StillTheme {
                if (shown) {
                    val opened = remember { kept }
                    SetupScreen(CATALOG, lastGroup, {
                        started = it
                        failure
                    }, {}, saved = opened, onDraft = { kept = it }, drafted = drafted)
                }
            }
        }
    }

    private fun leaveAndComeBack() {
        compose.waitForIdle()
        shown = false
        compose.waitForIdle()
        shown = true
    }

    private val earlier = SetupDraft(count = 8, seats = defaultSeats(8).map { it.copy(name = "Old ${it.id.index}") })
    private val back = "Back to the form before the draft"

    private fun form() = checkNotNull(SetupDraft.read(kept, CATALOG))

    private fun start() {
        compose.onNodeWithText("Start").performClick()
    }

    @Test
    fun `the form shows the drafted table and nothing is created before Start`() {
        open()
        compose.openSeat(1, "Ada")
        compose.described("Name of player 1").assertTextContains("Ada")
        compose.openSeat(4, "Dan")
        compose.described("Name of player 4").assertTextContains("Dan")
        compose.openSeat(2, "Ben")
        compose.described("Faction of player 2: The Federation of Sol").assertExists()
        compose.openSeat(3, "Cleo")
        compose.described("Speaker: player 3").assertIsSelected()
        assertEquals(emptyList(), started)
        start()
        assertEquals(table.seats, created.seats)
        assertEquals(table.speaker, created.speaker)
        assertEquals(table.config, created.ruleset)
    }

    @Test
    fun `the drafted form on phone`() {
        open()
        compose.shoot("setup-drafted-phone")
    }

    @Test
    fun `what the draft filled in can be changed`() {
        open()
        compose.openSeat(1, "Ada")
        compose.described("Name of player 1").performTextReplacement("Zed")
        start()
        assertEquals("Zed", created.seats.first().name)
    }

    @Test
    fun `the finished draft comes before what was entered in setup earlier`() {
        open(saved = SetupDraft().copy(count = 8).write())
        compose.openSeat(1, "Ada")
        compose.described("Name of player 1").assertTextContains("Ada")
        start()
        assertEquals(table.seats, created.seats)
    }

    @Test
    fun `points, events and time entered in setup survive a draft, as far as its boxes allow`() {
        val boxes = RulesetConfig(true, true, vpTarget = 14, galacticEvents = emptySet())
        val event = Ruleset(boxes, CATALOG).galacticEvents().first().id
        val entered = SetupDraft(config = boxes.copy(galacticEvents = setOf(event)), timer = TimerRules.Default)
        val both = table.copy(config = table.config.copy(thundersEdge = true))
        val taken = entered.drafted(both, CATALOG)
        assertEquals(entered.config, taken.config)
        assertEquals(TimerRules.Default, taken.timer)
        val without = entered.drafted(table, CATALOG)
        assertEquals(14, without.config.vpTarget)
        assertEquals(emptySet(), without.config.galacticEvents)
    }

    @Test
    fun `a draft taken before does not fill the form in again`() {
        val changed = SetupDraft().drafted(table, CATALOG).renamed(SeatId(0), "Zed")
        assertEquals(changed, changed.drafted(table, CATALOG))
        val another = table.copy(speaker = SeatId(3))
        assertEquals(SeatId(3), changed.drafted(another, CATALOG).speaker)
    }

    @Test
    fun `the earlier form is kept aside and can be had back, and that can be taken back`() {
        open(saved = earlier.write())
        compose.waitForIdle()
        assertEquals(earlier, form().replaced)
        compose.fromMore(back)
        compose.openSeat(1, "Old 0")
        compose.described("Name of player 1").assertTextContains("Old 0")
        compose.waitForIdle()
        assertEquals(earlier, form())
        compose.fromMore("Undo going back")
        compose.described("Name of player 1").assertTextContains("Ada")
        compose.waitForIdle()
        assertEquals(earlier, form().replaced)
    }

    @Test
    fun `starting over keeps the earlier form`() {
        open(saved = earlier.write())
        compose.fromMore("Start over")
        compose.onNodeWithContentDescription("More").performClick()
        compose.onNodeWithText("Start over").assertDoesNotExist()
        compose.waitForIdle()
        assertEquals(SetupDraft(replaced = earlier), form().copy(startedOver = null))
        compose.onNodeWithText(back).performClick()
        compose.openSeat(1, "Old 0")
        compose.described("Name of player 1").assertTextContains("Old 0")
    }

    @Test
    fun `starting over holds what was pushed aside once, and undo brings both back`() {
        val form = SetupDraft(count = 5, replaced = earlier, afterGroup = true)
        assertNull(form.startOver().startedOver?.replaced)
        assertEquals(form, form.startOver().undoStartOver())
    }

    @Test
    fun `starting over can be undone after New game was left and opened again`() {
        open(saved = earlier.write(), drafted = null)
        compose.fromMore("Start over")
        leaveAndComeBack()
        compose.fromMore("Undo start over")
        compose.waitForIdle()
        assertEquals(earlier, form())
    }

    @Test
    fun `a started game does not leave the form put aside before it for the next one`() {
        open(saved = earlier.write(), drafted = null, lastGroup = table.seats)
        compose.fromMore("Start over")
        compose.onNodeWithText(table.seats.joinToString { it.name }).performClick()
        compose.waitForIdle()
        kept = null // as the app does when a game starts
        start()
        compose.waitForIdle()
        assertNull(kept)
    }

    @Test
    fun `an empty earlier form is not kept`() {
        open(saved = SetupDraft().write())
        compose.onNodeWithContentDescription("More").performClick()
        compose.onNodeWithText(back).assertDoesNotExist()
    }

    @Test
    fun `the same drafted form opened again keeps what it pushed aside`() {
        val saved = SetupDraft().drafted(table, CATALOG).copy(replaced = earlier)
        open(saved = saved.write())
        compose.waitForIdle()
        assertEquals(saved, form())
    }

    @Test
    fun `a drafted form that was changed is kept aside whole`() {
        val before = table.copy(speaker = SeatId(0)) // another draft than the one that comes now
        val changed = SetupDraft().drafted(before, CATALOG).copy(count = 5, replaced = earlier)
        open(saved = changed.write())
        compose.waitForIdle()
        assertEquals(changed, form().replaced)
    }

    @Test
    fun `an empty form passes on what it holds aside`() {
        open(saved = SetupDraft(replaced = earlier).write())
        compose.waitForIdle()
        assertEquals(earlier, form().replaced)
    }

    @Test
    fun `a game that does not start leaves the forms as they are`() {
        failure = "No."
        open(saved = earlier.write())
        start()
        compose.waitForIdle()
        assertEquals(SetupDraft().drafted(table, CATALOG).copy(replaced = earlier), form())
    }

    @Test
    fun `the form kept aside is made fit for the catalog`() {
        val unknown = earlier.copy(seats = earlier.seats.map { it.copy(faction = FactionId("nobody")) })
        assertEquals(earlier, SetupDraft.read(SetupDraft(replaced = unknown).write(), CATALOG)?.replaced)
    }
}
