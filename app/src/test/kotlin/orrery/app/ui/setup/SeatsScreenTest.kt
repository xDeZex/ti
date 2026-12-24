package orrery.app.ui.setup

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import kotlin.test.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import orrery.app.PHONE
import orrery.app.described
import orrery.app.openSeat
import orrery.app.seatRow
import orrery.app.tap
import orrery.app.ui.design.OrreryTheme
import orrery.app.ui.design.Window
import orrery.catalog.FactionId
import orrery.game.PlayerColor
import orrery.game.event.EliminatedSet
import orrery.game.event.GameEvent
import orrery.game.event.RulesetEdited
import orrery.game.event.SeatEdited
import orrery.game.setup.editRuleset
import orrery.game.setup.seat
import orrery.game.setup.setFaction
import orrery.testkit.ANNA
import orrery.testkit.BASE_GAME
import orrery.testkit.BEN
import orrery.testkit.EDGE_GAME
import orrery.testkit.game

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class SeatsScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val play = game(seats = 3)
    private var state by mutableStateOf(play.state)
    private val sent = mutableListOf<GameEvent>()

    @Before
    fun open() = compose.setContent {
        OrreryTheme {
            Window {
                SeatsScreen(state, onAct = { command ->
                    sent += play.state.command()
                    play.act(command)
                    state = play.state
                })
            }
        }
    }

    @Test
    fun `a seat is marked eliminated and taken back with a second tap`() {
        compose.openSeat(2, "Ben")
        compose.onNodeWithText("Eliminated").performScrollTo().assertIsOff().performClick()
        compose.onNodeWithText("Eliminated").performScrollTo().assertIsOn().performClick()
        assertEquals(listOf<GameEvent>(EliminatedSet(BEN, true), EliminatedSet(BEN, false)), sent)
    }

    @Test
    fun `a rename is committed once, when the typing is done`() {
        compose.openSeat(1, "Anna")
        compose.described("Name of player 1").performTextReplacement("Ad")
        compose.described("Name of player 1").performTextReplacement(" Ada ")
        assertEquals(emptyList<GameEvent>(), sent)
        compose.described("Name of player 1").performImeAction()
        assertEquals(listOf<GameEvent>(SeatEdited(ANNA, "Ada", PlayerColor.Red, null)), sent)
    }

    @Test
    fun `a name still being typed is committed by the next tap`() {
        compose.openSeat(1, "Anna")
        compose.described("Name of player 1").performTextReplacement("Ada")
        compose.described("14 points").performClick()
        assertEquals<List<GameEvent>>(
            listOf(SeatEdited(ANNA, "Ada", PlayerColor.Red, null), RulesetEdited(BASE_GAME.copy(vpTarget = 14))),
            sent,
        )
    }

    @Test
    fun `a blank name changes nothing`() {
        compose.openSeat(2, "Ben")
        compose.described("Name of player 2").performTextReplacement(" ")
        compose.described("Name of player 2").performImeAction()
        assertEquals(emptyList<GameEvent>(), sent)
        compose.seatRow("Ben").assertExists()
    }

    @Test
    fun `a colour is taken over at once`() {
        compose.openSeat(2, "Ben")
        compose.described("Pink").performClick()
        assertEquals(listOf<GameEvent>(SeatEdited(BEN, "Ben", PlayerColor.Pink, null)), sent)
        compose.described("Pink").assertIsSelected()
    }

    @Test
    fun `a faction is picked and its checklist opened`() {
        compose.openSeat(1, "Anna")
        compose.described("Faction of player 1: none").performClick()
        compose.onNodeWithText("Search").performTextReplacement("Federation of Sol")
        compose.onNodeWithText("The Federation of Sol").performClick()
        assertEquals(listOf<GameEvent>(SeatEdited(ANNA, "Anna", PlayerColor.Red, FactionId("sol"))), sent)

        compose.described("Setup checklist of player 1").performClick()
        compose.onNodeWithText("2 × Carrier").assertExists()
        compose.onNodeWithText("Antimass Deflectors").assertExists()
        compose.onNodeWithText("Jord").assertExists()
        compose.onNodeWithText("Close").performClick()
        compose.onNodeWithText("Jord").assertDoesNotExist()
    }

    @Test
    fun `a taken faction can be chosen, for the game to advise on`() {
        compose.openSeat(1, "Anna")
        compose.described("Faction of player 1: none").performClick()
        compose.tap("The Federation of Sol")
        compose.openSeat(2, "Ben")
        compose.described("Faction of player 2: none").performClick()
        compose.tap("The Federation of Sol")
        assertEquals(SeatEdited(BEN, "Ben", PlayerColor.Blue, FactionId("sol")), sent.last())
    }

    @Test
    fun `boxes and target are edited`() {
        compose.tap("Prophecy of Kings")
        compose.described("14 points").performClick()
        assertEquals(
            listOf<GameEvent>(
                RulesetEdited(BASE_GAME.copy(pok = true)),
                RulesetEdited(BASE_GAME.copy(pok = true, vpTarget = 14)),
            ),
            sent,
        )
    }

    @Test
    fun `galactic events are offered without Thunder's Edge too`() {
        compose.tap("Galactic events: none")
        val event = play.state.setup.ruleset.galacticEvents().first()
        compose.tap(event.name)
        assertEquals(RulesetEdited(BASE_GAME.copy(galacticEvents = setOf(event.id))), sent.last())
    }

    @Test
    fun `a faction with another side can be turned over`() {
        play.act { editRuleset(EDGE_GAME) }
        play.act { setFaction(ANNA, FactionId("firmament")) }
        state = play.state
        compose.openSeat(1, "Anna")
        compose.described("Faction of player 1: The Firmament").performClick()
        compose.tap("The Obsidian")
        assertEquals(FactionId("obsidian"), play.state.seat(ANNA)?.faction)
    }
}
