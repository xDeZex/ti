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
import orrery.app.shoot
import orrery.app.ui.design.OrreryTheme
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
    private val created get() = started.filterIsInstance<GameCreated>().single()

    private val table = DraftedTable(
        defaultSeats(4).zip(listOf("Ada", "Ben", "Cleo", "Dan")) { seat, name -> seat.copy(name = name) }
            .map { if (it.id == SeatId(1)) it.copy(faction = FactionId("sol")) else it },
        SeatId(2),
        RulesetConfig(true, false, vpTarget = 10, galacticEvents = emptySet()),
    )

    private fun described(text: String) = compose.onNodeWithContentDescription(text).performScrollTo()

    private fun open(saved: String? = null) = compose.setContent {
        OrreryTheme {
            SetupScreen(CATALOG, emptyList(), {
                started = it
                null
            }, {}, saved = saved, drafted = table)
        }
    }

    private fun start() {
        compose.onNodeWithText("Start").performScrollTo().performClick()
    }

    @Test
    fun `the form shows the drafted table and nothing is created before Start`() {
        open()
        described("Name of player 1").assertTextContains("Ada")
        described("Name of player 4").assertTextContains("Dan")
        described("Faction of player 2: The Federation of Sol").assertExists()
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
        described("Name of player 1").performTextReplacement("Zed")
        start()
        assertEquals("Zed", created.seats.first().name)
    }

    @Test
    fun `the finished draft comes before what was entered in setup earlier`() {
        open(saved = Draft().copy(count = 8).write())
        described("Name of player 1").assertTextContains("Ada")
        start()
        assertEquals(table.seats, created.seats)
    }
}
