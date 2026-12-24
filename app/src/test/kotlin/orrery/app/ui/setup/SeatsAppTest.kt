package orrery.app.ui.setup

import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import orrery.app.Device
import orrery.app.PHONE
import orrery.app.Screen
import orrery.app.Shell
import orrery.app.described
import orrery.app.openSeat
import orrery.app.seatRow
import orrery.app.tapAsShown
import orrery.catalog.FactionId
import orrery.game.PlayerColor
import orrery.game.setup.nameOf
import orrery.game.setup.renameSeat
import orrery.game.setup.setFaction
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.game

/** The seats of a running game inside the app, with its undo bar and its advice. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class SeatsAppTest {
    @get:Rule
    val compose = createComposeRule()

    private val app = Device().start(game(seats = 3) { act { setFaction(ANNA, FactionId("sol")) } })
    private val state get() = checkNotNull(app.session.state.value).game

    private fun show() {
        compose.setContent { Shell(app) }
    }

    @Test
    fun `the seats and a checklist are reached from Tools`() {
        show()
        compose.tapAsShown("Tools")
        compose.tapAsShown("Seats")
        compose.openSeat(1, "Anna")
        compose.described("Setup checklist of player 1").performClick()
        compose.onNodeWithText("Jord").assertExists()
    }

    @Test
    fun `a game in which nothing is played yet leads back to its form, and is deleted`() {
        val device = Device()
        val fresh = device.start(game(seats = 3))
        compose.setContent { Shell(fresh) }
        compose.tapAsShown("Tools")
        compose.tapAsShown("Seats")
        compose.tapAsShown("Back to setup")
        compose.waitForIdle()

        compose.onNodeWithText("3 players · 10 points").assertExists()
        compose.seatRow("Anna").assertExists()
        assertEquals(Screen.Setup, fresh.navigator.current)
        assertEquals(emptyList(), fresh.savedGames())
        assertNotNull(fresh.lastDeleted())
    }

    @Test
    fun `once anything is recorded there is no way back to setup`() {
        show()
        compose.tapAsShown("Tools")
        compose.tapAsShown("Seats")
        compose.onNodeWithText("Back to setup").assertDoesNotExist()
    }

    @Test
    fun `undo while a name is typed takes back what it says, and the name is still committed`() {
        show()
        compose.tapAsShown("Tools")
        compose.tapAsShown("Seats")
        compose.openSeat(2, "Ben")
        compose.described("Name of player 2").performTextReplacement("Zed")
        compose.onNodeWithText("Undo: Anna plays The Federation of Sol").performClick()
        compose.waitForIdle()
        assertEquals(null, state.setup.seats.first().faction)
        assertEquals("Ben", state.nameOf(BEN))
        compose.described("Name of player 2").performImeAction()
        assertEquals("Zed", state.nameOf(BEN))
    }

    @Test
    fun `undo of a rename drops what was being typed over it`() {
        app.session.perform { renameSeat(BEN, "Bea") }
        show()
        compose.tapAsShown("Tools")
        compose.tapAsShown("Seats")
        compose.openSeat(2, "Bea")
        compose.described("Name of player 2").performTextReplacement("Zed")
        compose.onNodeWithText("Undo: Ben is now Bea").performClick()
        compose.onNodeWithText("Zed").assertDoesNotExist()
        compose.described("Name of player 2").performImeAction()
        assertEquals("Ben", state.nameOf(BEN))
    }

    @Test
    fun `a name being typed stays in sight when the host is lost, and is committed once the game goes on`() {
        show()
        compose.tapAsShown("Tools")
        compose.tapAsShown("Seats")
        compose.openSeat(2, "Ben")
        compose.described("Name of player 2").performTextReplacement("Zed")
        compose.runOnIdle { app.session.freeze("The connection is lost.") }
        compose.onNodeWithText("Not saved: Zed").assertExists()
        assertEquals("Ben", state.nameOf(BEN))

        compose.runOnIdle { app.session.open(app.session.state.value!!.id) }
        compose.described("Name of player 2").assertTextContains("Zed")
        compose.described("Name of player 2").performClick()
        compose.described("Name of player 2").performImeAction()
        assertEquals("Zed", state.nameOf(BEN))
    }

    @Test
    fun `a taken colour gives advice with a way to do it all the same`() {
        show()
        compose.tapAsShown("Tools")
        compose.tapAsShown("Seats")
        compose.openSeat(2, "Ben")
        compose.described("Red").performClick()
        compose.onNodeWithText("Anna and Ben both use red.").assertExists()
        compose.tapAsShown("Anyway")
        assertEquals(PlayerColor.Red, state.setup.seats[1].color)
    }

    @Test
    fun `a taken faction gives advice`() {
        show()
        app.navigator.open(Screen.Seats)
        compose.openSeat(2, "Ben")
        compose.described("Faction of player 2: none").performClick()
        compose.onNodeWithText("The Federation of Sol").performScrollTo().performClick()
        compose.onNodeWithText("Anna and Ben both play The Federation of Sol.").assertExists()
    }
}
