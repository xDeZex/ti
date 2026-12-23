package orrery.app.ui.setup

import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import orrery.app.DraftedTable
import orrery.app.PHONE
import orrery.app.StillTheme
import orrery.app.openSeat
import orrery.app.shoot
import orrery.catalog.FactionId
import orrery.catalog.RulesetConfig
import orrery.game.SeatId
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

    private fun described(text: String) = compose.onNodeWithContentDescription(text).performScrollTo()

    private fun open(saved: String? = null) = compose.setContent {
        StillTheme {
            SetupScreen(CATALOG, emptyList(), {
                started = it
                failure
            }, {}, saved = saved, onDraft = { kept = it }, drafted = table)
        }
    }

    /** An act of the top bar, which a phone holds in a menu. */
    private fun act(text: String) {
        compose.onNodeWithContentDescription("More").performClick()
        compose.onNodeWithText(text).performClick()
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
        described("Name of player 1").assertTextContains("Ada")
        compose.openSeat(4, "Dan")
        described("Name of player 4").assertTextContains("Dan")
        compose.openSeat(2, "Ben")
        described("Faction of player 2: The Federation of Sol").assertExists()
        compose.openSeat(3, "Cleo")
        described("Speaker: player 3").assertIsSelected()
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
        described("Name of player 1").performTextReplacement("Zed")
        start()
        assertEquals("Zed", created.seats.first().name)
    }

    @Test
    fun `the finished draft comes before what was entered in setup earlier`() {
        open(saved = SetupDraft().copy(count = 8).write())
        compose.openSeat(1, "Ada")
        described("Name of player 1").assertTextContains("Ada")
        start()
        assertEquals(table.seats, created.seats)
    }

    @Test
    fun `the earlier form is kept aside and can be had back, and that can be taken back`() {
        open(saved = earlier.write())
        compose.waitForIdle()
        assertEquals(earlier, form().replaced)
        act(back)
        compose.openSeat(1, "Old 0")
        described("Name of player 1").assertTextContains("Old 0")
        compose.waitForIdle()
        assertEquals(earlier, form())
        act("Undo going back")
        described("Name of player 1").assertTextContains("Ada")
        compose.waitForIdle()
        assertEquals(earlier, form().replaced)
    }

    @Test
    fun `starting over keeps the earlier form`() {
        open(saved = earlier.write())
        act("Start over")
        compose.onNodeWithContentDescription("More").performClick()
        compose.onNodeWithText("Start over").assertDoesNotExist()
        compose.waitForIdle()
        assertEquals(SetupDraft(replaced = earlier), form())
        compose.onNodeWithText(back).performClick()
        compose.openSeat(1, "Old 0")
        described("Name of player 1").assertTextContains("Old 0")
    }

    @Test
    fun `an empty earlier form is not kept`() {
        open(saved = SetupDraft().write())
        compose.onNodeWithContentDescription("More").performClick()
        compose.onNodeWithText(back).assertDoesNotExist()
    }

    @Test
    fun `the same drafted form opened again keeps what it pushed aside`() {
        val saved = SetupDraft().drafted(table).copy(replaced = earlier)
        open(saved = saved.write())
        compose.waitForIdle()
        assertEquals(saved, form())
    }

    @Test
    fun `a drafted form that was changed is kept aside whole`() {
        val changed = SetupDraft().drafted(table).copy(count = 5, replaced = earlier)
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
        assertEquals(SetupDraft().drafted(table).copy(replaced = earlier), form())
    }

    @Test
    fun `the form kept aside is made fit for the catalog`() {
        val unknown = earlier.copy(seats = earlier.seats.map { it.copy(faction = FactionId("nobody")) })
        assertEquals(earlier, SetupDraft.read(SetupDraft(replaced = unknown).write(), CATALOG)?.replaced)
    }
}
