package orrery.app.ui.players

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.Lifecycle
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import orrery.app.Device
import orrery.app.PHONE
import orrery.app.Screen
import orrery.app.Shell
import orrery.app.TABLET
import orrery.app.tap
import orrery.app.tapDescribed
import orrery.catalog.FactionId
import orrery.game.SeatId
import orrery.game.setup.createGame
import orrery.game.setup.defaultSeats
import orrery.game.sheet.setNote
import orrery.game.sheet.sheet
import orrery.testkit.ANNA
import orrery.testkit.BASE_GAME
import orrery.testkit.Script

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class SheetExtrasTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val device = Device()
    private var app by mutableStateOf(device.start(hacanGame(), Screen.Players))

    private fun hacanGame(): Script {
        val seats = defaultSeats(3).map {
            if (it.id == ANNA) it.copy(name = "Anna", faction = FactionId("hacan")) else it
        }
        return Script(createGame(seats, BASE_GAME.copy(pok = true), ANNA))
    }

    private fun see(description: String) = compose.onNodeWithContentDescription(description).assertExists()

    private fun open() {
        compose.setContent { Shell(app) }
        compose.tap("Anna")
    }

    @Test
    fun `commodities over the faction's limit are advised, not blocked`() {
        open()
        repeat(7) { compose.tapDescribed("Commodities plus 1") }

        compose.onNodeWithText("This faction holds at most 6 commodities.").assertExists()
    }

    @Test
    fun `a leader takes its next step with one tap, and is purged from the menu`() {
        open()
        compose.tapDescribed("Exhaust Carth of Golden Sands")
        see("Ready Carth of Golden Sands")

        compose.tapDescribed("Unlock Harrugh Gefhara")
        compose.tapDescribed("More: Harrugh Gefhara")
        compose.onNodeWithText("Purge").performClick()
        see("Bring back Harrugh Gefhara")
    }

    @Test
    fun `a relic is added from a sheet that stays open, and removed by its menu`() {
        open()
        compose.tapDescribed("Add relic to Anna")
        compose.tap("Shard of the Throne")
        compose.onNode(hasText("Shard of the Throne") and hasAnyAncestor(isDialog())).assertDoesNotExist()
        compose.onNodeWithContentDescription("Close").performClick()
        compose.tapDescribed("More: Shard of the Throne")
        compose.onNodeWithText("Remove").performClick()

        compose.onNodeWithContentDescription("Anna has Shard of the Throne").assertDoesNotExist()
    }

    private val field = hasSetTextAction()

    private fun type(note: String) = compose.onNode(field).performScrollTo().performTextInput(note)

    private fun note(seat: SeatId) = app.session.state.value!!.game.sheet(seat).note

    private fun acts() = app.session.state.value!!.log.liveActs.size

    /** [leave] saves the typed note to Anna, as one act; leaving again adds none. */
    private fun assertLeavingSaves(leave: () -> Unit) {
        open()
        val before = acts()
        type("owes Ben 2")
        leave()
        compose.waitForIdle()
        assertEquals("owes Ben 2", note(ANNA))
        assertEquals(before + 1, acts())
    }

    @Test
    fun `a typed note is saved on the way back to all players`() = assertLeavingSaves {
        compose.onNodeWithContentDescription("Back").performClick()
    }

    @Test
    fun `a typed note is saved on a switch to another tab`() = assertLeavingSaves {
        compose.onNodeWithText("Score").performClick()
    }

    @Test
    fun `a typed note is saved when the app goes to the background`() {
        assertLeavingSaves { compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED) }
        val acts = acts()
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        compose.onNodeWithContentDescription("Back").performClick()
        compose.waitForIdle()
        assertEquals(acts, acts())
    }

    @Test
    @Config(qualifiers = TABLET)
    fun `a typed note goes to the seat it was typed for when the sheet shows another`() {
        compose.setContent { Shell(app) }
        val before = acts()
        compose.onNode(field).performScrollTo().performTextInput("owes Ben 2")
        compose.onNodeWithText("Player 3").performClick()
        compose.waitForIdle()
        assertEquals("owes Ben 2", note(ANNA))
        assertEquals("", note(SeatId(2)))
        assertEquals(before + 1, acts())
    }

    @Test
    fun `a note left as it was makes no act`() {
        open()
        val before = acts()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.waitForIdle()
        assertEquals(before, acts())
    }

    /** Another device saves a note while this one shows the sheet. */
    private fun savedElsewhere(note: String) {
        compose.runOnIdle { app.session.perform { setNote(ANNA, note) } }
        compose.waitForIdle()
    }

    @Test
    fun `what is typed is kept under a note saved meanwhile, and saved with it`() {
        open()
        type("likes Mecatol")
        savedElsewhere("owes Ben 2")
        assertEquals("owes Ben 2", note(ANNA))
        compose.onNode(field).assertTextContains("owes Ben 2\nlikes Mecatol")

        compose.tap("Save note")
        assertEquals("owes Ben 2\nlikes Mecatol", note(ANNA))
    }

    @Test
    fun `what is typed stays in sight when the host is lost, and can be saved once the game goes on`() {
        open()
        type("likes Mecatol")
        compose.runOnIdle { app.session.freeze("The connection is lost.") }
        compose.onNodeWithText("Not saved: likes Mecatol").assertExists()
        compose.onNode(field).assertDoesNotExist()
        assertEquals("", note(ANNA))

        compose.runOnIdle { app.session.open(app.session.state.value!!.id) }
        compose.onNode(field).assertTextContains("likes Mecatol")
        compose.tap("Save note")
        assertEquals("likes Mecatol", note(ANNA))
    }

    @Test
    fun `a field nothing was typed into shows a note saved meanwhile`() {
        open()
        savedElsewhere("owes Ben 2")
        compose.onNode(field).assertTextContains("owes Ben 2")
        compose.onNodeWithText("Save note").assertDoesNotExist()
    }

    @Test
    fun `a field left and opened again shows that its note was undone`() {
        open()
        type("owes Ben 2")
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("Undo: Anna's note changed").performClick()
        compose.tap("Anna")

        compose.onNodeWithText("owes Ben 2").assertDoesNotExist()
        compose.onNodeWithText("Save note").assertDoesNotExist()
    }

    @Test
    fun `a note is one act, and the field follows undo`() {
        open()
        compose.onNode(field).performScrollTo().performTextInput("owes Ben 2")
        compose.tap("Save note")
        compose.onNodeWithText("owes Ben 2").assertExists()

        compose.onNodeWithText("Undo: Anna's note changed").performClick()
        compose.onNodeWithText("owes Ben 2").assertDoesNotExist()
    }
}
